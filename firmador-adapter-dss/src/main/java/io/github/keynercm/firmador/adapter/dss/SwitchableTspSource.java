package io.github.keynercm.firmador.adapter.dss;

import static io.github.keynercm.firmador.adapter.dss.Texts.tr;

import eu.europa.esig.dss.enumerations.DigestAlgorithm;
import eu.europa.esig.dss.model.TimestampBinary;
import eu.europa.esig.dss.service.tsp.OnlineTSPSource;
import eu.europa.esig.dss.spi.x509.tsp.TSPSource;
import java.io.Serial;
import java.net.URI;
import java.util.Objects;

/**
 * Autoridad de sellado de tiempo en línea que se puede cambiar mientras el programa corre, desde la
 * pantalla de ajustes.
 *
 * <p>Cambiar la TSA no relaja ninguna regla: el sello que devuelva se valida contra las anclas de
 * confianza igual que el de la TSA SINPE, y si no encadena a la raíz nacional la firma no alcanza
 * el nivel exigido y se rechaza (ADR 0003).
 */
final class SwitchableTspSource implements TSPSource {

  @Serial private static final long serialVersionUID = 1L;

  /** Largo máximo aceptado para la dirección de la TSA. */
  static final int MAX_URI_LENGTH = 2048;

  private final int timeoutMillis;
  private final NetworkProxy proxy;
  private volatile Current current;

  /** Dirección vigente y la fuente que la usa, siempre juntas. */
  private record Current(URI address, OnlineTSPSource source) implements java.io.Serializable {}

  SwitchableTspSource(URI address, int timeoutMillis) {
    this(address, timeoutMillis, new NetworkProxy());
  }

  SwitchableTspSource(URI address, int timeoutMillis, NetworkProxy proxy) {
    this.timeoutMillis = timeoutMillis;
    this.proxy = Objects.requireNonNull(proxy, "proxy");
    this.current = sourceFor(address);
  }

  /**
   * Usa otra TSA desde el próximo sello. Un sello en curso termina con la anterior.
   *
   * @param address dirección HTTP o HTTPS de la TSA
   * @throws IllegalArgumentException si la dirección no es válida
   */
  void switchTo(URI address) {
    current = sourceFor(address);
  }

  /** {@return dirección de la TSA vigente} */
  URI address() {
    return current.address();
  }

  @Override
  public TimestampBinary getTimeStampResponse(DigestAlgorithm digestAlgorithm, byte[] digest) {
    return current.source().getTimeStampResponse(digestAlgorithm, digest);
  }

  private Current sourceFor(URI address) {
    URI checked = checkAddress(address);
    return new Current(
        checked,
        new OnlineTSPSource(checked.toString(), SafeNetwork.timestampLoader(timeoutMillis, proxy)));
  }

  /**
   * Comprueba que la dirección sirva para pedir sellos de tiempo.
   *
   * @param address dirección
   * @return la misma dirección
   * @throws IllegalArgumentException si no es HTTP o HTTPS absoluta con servidor, o trae usuario,
   *     fragmento o es demasiado larga
   */
  static URI checkAddress(URI address) {
    Objects.requireNonNull(address, "address");
    // Se compara tal cual, sin pasar a minúsculas: las direcciones se escriben en minúscula.
    String scheme = String.valueOf(address.getScheme());
    if (!scheme.equals("http") && !scheme.equals("https")) {
      throw new IllegalArgumentException(
          tr("La dirección de la TSA debe empezar con http:// o https://"));
    }
    if (address.getHost() == null || address.getHost().isBlank()) {
      throw new IllegalArgumentException(tr("La dirección de la TSA no indica el servidor"));
    }
    if (address.getRawUserInfo() != null || address.getRawFragment() != null) {
      throw new IllegalArgumentException(
          tr("La dirección de la TSA no puede llevar usuario, contraseña ni fragmento (#)"));
    }
    if (address.toString().length() > MAX_URI_LENGTH) {
      throw new IllegalArgumentException(tr("La dirección de la TSA es demasiado larga"));
    }
    return address;
  }
}
