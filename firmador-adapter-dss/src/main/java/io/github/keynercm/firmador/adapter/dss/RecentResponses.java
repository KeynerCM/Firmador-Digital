package io.github.keynercm.firmador.adapter.dss;

import eu.europa.esig.dss.spi.client.http.DataLoader;
import eu.europa.esig.dss.spi.exception.DSSExternalResourceException;
import java.io.Serializable;
import java.time.Duration;
import java.util.Base64;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Recuerda por unos minutos las respuestas de revocación (CRL y OCSP) y los certificados de los
 * emisores (AIA).
 *
 * <p>Firmar en PAdES-BASELINE-LTA consulta la cadena del firmante y la de la TSA al ampliar a LT,
 * otra vez al agregar el sello de archivo y otra al validar el resultado: sin esta memoria, las
 * mismas CRL se bajaban dos o tres veces por firma. Lo que se recuerda sigue pasando por las mismas
 * comprobaciones (una respuesta OCSP vieja se descarta igual, ver {@link CurrentOcspSource}), y
 * cinco minutos es mucho menos que lo que ya se tolera en una respuesta sin próxima actualización.
 *
 * <p>No guarda errores ni respuestas vacías, devuelve siempre copias y tiene un tope de entradas y
 * de bytes. El sello de tiempo no pasa por aquí: cada uno tiene que ser nuevo.
 */
final class RecentResponses implements DataLoader {

  private static final long serialVersionUID = 1L;

  /** Cuánto se recuerda cada respuesta. */
  static final Duration LIFETIME = Duration.ofMinutes(5);

  /** Respuestas recordadas como máximo. */
  static final int MAX_ENTRIES = 64;

  /** Bytes recordados como máximo, entre todas las respuestas. */
  static final long MAX_BYTES = 64L * 1024 * 1024;

  /** Reloj en nanosegundos; serializable para que lo sea el cargador, como pide DSS. */
  @FunctionalInterface
  interface Ticker extends Serializable {
    /** {@return el instante actual en nanosegundos, solo para medir intervalos} */
    long nanos();
  }

  private final DataLoader delegate;
  private final Ticker ticker;
  private final LinkedHashMap<String, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);
  private long bytes;

  RecentResponses(DataLoader delegate) {
    this(delegate, System::nanoTime);
  }

  RecentResponses(DataLoader delegate, Ticker ticker) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
    this.ticker = Objects.requireNonNull(ticker, "ticker");
  }

  @Override
  public byte[] get(String url) {
    return remembered("GET " + url, () -> delegate.get(url));
  }

  /** Como el cargador de DSS: la primera dirección que responda con datos. */
  @Override
  public DataAndUrl get(List<String> urls) {
    DSSExternalResourceException last = null;
    for (String url : urls) {
      try {
        byte[] data = get(url);
        if (data != null && data.length > 0) {
          return new DataAndUrl(url, data);
        }
      } catch (RuntimeException e) {
        last = new DSSExternalResourceException("No se pudo obtener " + url, e);
      }
    }
    throw last != null
        ? last
        : new DSSExternalResourceException("Ninguna dirección respondió: " + urls);
  }

  @Override
  public byte[] post(String url, byte[] content) {
    byte[] request = content.clone();
    return remembered(
        "POST " + url + " " + Base64.getEncoder().encodeToString(request),
        () -> delegate.post(url, request));
  }

  @Override
  public void setContentType(String contentType) {
    delegate.setContentType(contentType);
  }

  /** Cuántas respuestas hay recordadas, para las pruebas. */
  synchronized int size() {
    return entries.size();
  }

  @FunctionalInterface
  private interface Download {
    byte[] run();
  }

  private byte[] remembered(String key, Download download) {
    synchronized (this) {
      Entry entry = entries.get(key);
      if (entry != null) {
        if (ticker.nanos() - entry.at() < LIFETIME.toNanos()) {
          return entry.data().clone();
        }
        forget(key);
      }
    }
    // La descarga va fuera del candado: otra consulta no tiene que esperarla.
    byte[] data = download.run();
    if (data != null && data.length > 0 && data.length <= MAX_BYTES) {
      synchronized (this) {
        forget(key);
        entries.put(key, new Entry(data.clone(), ticker.nanos()));
        bytes += data.length;
        trim();
      }
    }
    return data;
  }

  private void forget(String key) {
    Entry removed = entries.remove(key);
    if (removed != null) {
      bytes -= removed.data().length;
    }
  }

  /** Quita las menos usadas hasta volver a los topes. */
  private void trim() {
    Iterator<Map.Entry<String, Entry>> oldest = entries.entrySet().iterator();
    while ((entries.size() > MAX_ENTRIES || bytes > MAX_BYTES) && oldest.hasNext()) {
      bytes -= oldest.next().getValue().data().length;
      oldest.remove();
    }
  }

  /** Una respuesta y cuándo llegó; el arreglo nunca sale sin copiarse. */
  private static final class Entry implements Serializable {
    private static final long serialVersionUID = 1L;

    private final byte[] data;
    private final long at;

    Entry(byte[] data, long at) {
      this.data = data;
      this.at = at;
    }

    byte[] data() {
      return data;
    }

    long at() {
      return at;
    }
  }
}
