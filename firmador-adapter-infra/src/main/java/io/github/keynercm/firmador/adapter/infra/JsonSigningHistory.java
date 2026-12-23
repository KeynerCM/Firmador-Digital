package io.github.keynercm.firmador.adapter.infra;

import static io.github.keynercm.firmador.adapter.infra.Texts.tr;

import io.github.keynercm.firmador.domain.SigningHistory;
import io.github.keynercm.firmador.domain.SigningRecord;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Stream;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Historial de firmas en un archivo JSON ({@code firmador-historial} v1), del más reciente al más
 * antiguo.
 *
 * <p>Cada cambio reescribe el archivo de forma atómica, con un candado entre procesos, y nunca pasa
 * de {@link #MAX_BYTES}: si las entradas no caben, se quitan las más antiguas. Un registro inválido
 * se omite. Un archivo que no se puede leer (dañado, de otro formato o demasiado grande) se muestra
 * como vacío y, antes de anotar la siguiente firma, se guarda aparte con el sufijo {@code
 * .danado-<fecha>} en lugar de reemplazarlo: el historial nunca impide firmar ni borra en silencio
 * lo anotado.
 */
public final class JsonSigningHistory implements SigningHistory {

  /** Nombre del formato. */
  public static final String FORMAT = "firmador-historial";

  /** Versión del formato. */
  public static final int VERSION = 1;

  /** Tamaño máximo del archivo, al leerlo y al escribirlo. */
  public static final long MAX_BYTES = 4L * 1024 * 1024;

  /** Sufijo de la copia de un archivo que no se pudo leer. */
  static final String DAMAGED_SUFFIX = ".danado-";

  /** Copias de archivos dañados que se conservan; las más antiguas se borran. */
  static final int MAX_BACKUPS = 5;

  /** Registros inválidos tolerados antes de dejar de leer la lista. */
  static final int MAX_INVALID = 100;

  private static final JsonMapper MAPPER =
      JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();

  /**
   * Candado por archivo dentro de este proceso: el candado de archivo del sistema no excluye a dos
   * instancias de la misma JVM (lanzaría {@code OverlappingFileLockException}).
   */
  private static final ConcurrentMap<Path, ReentrantLock> PROCESS_LOCKS = new ConcurrentHashMap<>();

  private static final DateTimeFormatter STAMP =
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT).withZone(ZoneOffset.UTC);

  /** Bytes del archivo fuera de la lista de firmas, con margen. */
  private static final int ENVELOPE_BYTES = 128;

  private final Path file;

  /**
   * Crea el historial.
   *
   * @param file archivo; se crea con la primera firma
   */
  public JsonSigningHistory(Path file) {
    this.file = Objects.requireNonNull(file, "file").toAbsolutePath().normalize();
  }

  @Override
  public synchronized List<SigningRecord> entries() throws IOException {
    if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
      return List.of();
    }
    return locked(() -> read().records());
  }

  @Override
  public synchronized void add(SigningRecord record) throws IOException {
    Objects.requireNonNull(record, "record");
    locked(() -> {
      List<SigningRecord> records = new ArrayList<>();
      records.add(record);
      records.addAll(readForUpdate());
      write(records.subList(0, Math.min(records.size(), MAX_ENTRIES)));
      return null;
    });
  }

  @Override
  public synchronized void remove(SigningRecord record) throws IOException {
    locked(() -> {
      // Si el archivo está dañado no hay nada que quitar: se deja como está para no perderlo.
      Contents contents = read();
      List<SigningRecord> records = new ArrayList<>(contents.records());
      if (!contents.damaged() && records.remove(record)) {
        write(records);
      }
      return null;
    });
  }

  @Override
  public synchronized void clear() throws IOException {
    locked(() -> Files.deleteIfExists(file));
  }

  /** Contenido del archivo: ausente, legible con sus registros válidos, o ilegible. */
  private record Contents(boolean damaged, List<SigningRecord> records) {
    static final Contents EMPTY = new Contents(false, List.of());
    static final Contents DAMAGED = new Contents(true, List.of());
  }

  private Contents read() throws IOException {
    if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
      return Contents.EMPTY;
    }
    if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
      return Contents.DAMAGED;
    }
    byte[] content;
    try (InputStream in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
      // Se lee como máximo un byte más del límite: no hace falta consultar antes el tamaño.
      content = in.readNBytes((int) MAX_BYTES + 1);
    }
    if (content.length > MAX_BYTES) {
      return Contents.DAMAGED;
    }
    JsonNode root;
    try {
      root = MAPPER.readTree(content);
    } catch (JacksonException e) {
      return Contents.DAMAGED;
    }
    JsonNode version = root.path("version");
    if (!FORMAT.equals(root.path("formato").stringValue(null))
        || !version.isInt()
        || version.intValue() != VERSION) {
      return Contents.DAMAGED;
    }
    List<SigningRecord> records = new ArrayList<>();
    int invalid = 0;
    for (JsonNode node : root.path("firmas")) {
      if (records.size() >= MAX_ENTRIES || invalid > MAX_INVALID) {
        break;
      }
      SigningRecord parsed = record(node);
      if (parsed == null) {
        // Registro dañado: se omite y se conservan los demás.
        invalid++;
      } else {
        records.add(parsed);
      }
    }
    return new Contents(false, List.copyOf(records));
  }

  /** Lee para modificar: si el archivo no se puede leer, antes lo guarda aparte. */
  private List<SigningRecord> readForUpdate() throws IOException {
    Contents contents = read();
    if (contents.damaged()) {
      keepAside();
    }
    return contents.records();
  }

  /** Guarda aparte el archivo dañado con un nombre libre y borra las copias más antiguas. */
  private void keepAside() throws IOException {
    String prefix = file.getFileName() + DAMAGED_SUFFIX;
    String name = prefix + STAMP.format(Instant.now());
    Path backup = file.resolveSibling(name);
    for (int n = 2; Files.exists(backup, LinkOption.NOFOLLOW_LINKS); n++) {
      backup = file.resolveSibling(name + "-" + n);
    }
    Files.move(file, backup);
    List<Path> backups;
    try (Stream<Path> siblings = Files.list(folder())) {
      backups =
          siblings
              .filter(path -> String.valueOf(path.getFileName()).startsWith(prefix))
              .sorted(
                  Comparator.comparing((Path path) -> lastModified(path))
                      .thenComparing(Path::getFileName))
              .toList();
    }
    for (int i = 0; i < backups.size() - MAX_BACKUPS; i++) {
      Files.deleteIfExists(backups.get(i));
    }
  }

  private static FileTime lastModified(Path path) {
    try {
      return Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS);
    } catch (IOException e) {
      return FileTime.fromMillis(0);
    }
  }

  private void write(List<SigningRecord> records) throws IOException {
    ObjectNode root = MAPPER.createObjectNode();
    root.put("formato", FORMAT);
    root.put("version", VERSION);
    ArrayNode list = root.putArray("firmas");
    long size = ENVELOPE_BYTES;
    for (SigningRecord record : records) {
      ObjectNode node = MAPPER.createObjectNode();
      node.put("firmadoEl", record.signedAt().toString());
      node.put("documento", record.documentName());
      node.put("original", record.originalPath());
      node.put("firmado", record.signedPath());
      node.put("sha256", record.sha256());
      node.put("firmante", record.signer());
      // Del más reciente al más antiguo: lo que no cabe en el límite son las más antiguas.
      size += MAPPER.writeValueAsBytes(node).length + 1;
      if (size > MAX_BYTES) {
        break;
      }
      list.add(node);
    }
    byte[] content = MAPPER.writeValueAsBytes(root);
    Path folder = folder();
    Path temporary = Files.createTempFile(folder, ".historial-", ".tmp");
    try {
      Files.write(temporary, content);
      // Sin movimiento atómico (algunas carpetas de red) se reemplaza sin esa garantía.
      replaceRetrying(temporary, file);
    } finally {
      Files.deleteIfExists(temporary);
    }
  }

  /**
   * Veces que se intenta reemplazar el archivo cuando Windows lo niega porque otro programa, por
   * ejemplo el antivirus, lo tiene abierto un momento después de escribirlo.
   */
  static final int REPLACE_ATTEMPTS = 10;

  /** Mueve reemplazando; si Windows niega el acceso, espera un poco más cada vez y reintenta. */
  private static void replaceRetrying(Path temporary, Path target) throws IOException {
    retryingWhileBusy(() -> {
      try {
        Files.move(
            temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException e) {
        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
      }
    });
  }

  /** Una operación de archivos que puede fallar porque otro programa tiene el archivo abierto. */
  @FunctionalInterface
  interface FileOperation {
    /**
     * La ejecuta.
     *
     * @throws IOException si falla
     */
    void run() throws IOException;
  }

  /**
   * Ejecuta la operación y la repite, esperando un poco más cada vez, mientras falle por acceso
   * denegado o por archivo en uso (un {@link FileSystemException} sin subclase), hasta {@link
   * #REPLACE_ATTEMPTS} veces. Cualquier otro error sale de inmediato.
   */
  static void retryingWhileBusy(FileOperation operation) throws IOException {
    for (int attempt = 1; ; attempt++) {
      try {
        operation.run();
        return;
      } catch (FileSystemException e) {
        boolean busy =
            e instanceof AccessDeniedException || e.getClass() == FileSystemException.class;
        if (!busy || attempt >= REPLACE_ATTEMPTS) {
          throw e;
        }
        try {
          Thread.sleep(50L * attempt);
        } catch (InterruptedException interrupted) {
          Thread.currentThread().interrupt();
          InterruptedIOException stop = new InterruptedIOException(e.getMessage());
          stop.initCause(e);
          throw stop;
        }
      }
    }
  }

  /** Carpeta del historial; en Linux y macOS, solo para su dueño. */
  private Path folder() throws IOException {
    Path folder = file.getParent();
    if (folder == null) {
      throw new IOException(tr("Ruta del historial inválida: %s", file));
    }
    Files.createDirectories(folder);
    if (Files.getFileStore(folder).supportsFileAttributeView(PosixFileAttributeView.class)) {
      try {
        Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwx------"));
      } catch (FileSystemException e) {
        // Una carpeta de otro dueño no se puede cambiar; el historial igual funciona.
      }
    }
    return folder;
  }

  /** Acción sobre el archivo que puede fallar con una excepción de E/S. */
  @FunctionalInterface
  private interface Action<T> {
    T run() throws IOException;
  }

  /**
   * Ejecuta una acción con el candado del proceso y uno entre procesos, por si hay dos ventanas
   * abiertas. El archivo del candado no sigue enlaces simbólicos.
   */
  private <T> T locked(Action<T> action) throws IOException {
    ReentrantLock processLock = PROCESS_LOCKS.computeIfAbsent(file, key -> new ReentrantLock());
    processLock.lock();
    try {
      Path lockFile = folder().resolve(".historial.lock");
      try (FileChannel channel =
          FileChannel.open(
              lockFile,
              StandardOpenOption.CREATE,
              StandardOpenOption.WRITE,
              LinkOption.NOFOLLOW_LINKS)) {
        FileLock lock = channel.lock();
        try {
          return action.run();
        } finally {
          lock.release();
        }
      }
    } finally {
      processLock.unlock();
    }
  }

  /** El registro, o {@code null} si está dañado. */
  private static SigningRecord record(JsonNode node) {
    String signedAt = string(node, "firmadoEl");
    String document = string(node, "documento");
    String original = string(node, "original");
    String signed = string(node, "firmado");
    String sha256 = string(node, "sha256");
    String signer = string(node, "firmante");
    if (signedAt == null
        || document == null
        || original == null
        || signed == null
        || sha256 == null
        || signer == null) {
      return null;
    }
    try {
      return new SigningRecord(Instant.parse(signedAt), document, original, signed, sha256, signer);
    } catch (IllegalArgumentException | DateTimeParseException e) {
      return null;
    }
  }

  private static String string(JsonNode node, String field) {
    JsonNode value = node.get(field);
    return value != null && value.isString() ? value.stringValue() : null;
  }
}
