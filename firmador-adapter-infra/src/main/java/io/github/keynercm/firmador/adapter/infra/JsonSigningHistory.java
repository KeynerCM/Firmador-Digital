package io.github.keynercm.firmador.adapter.infra;

import static io.github.keynercm.firmador.adapter.infra.Texts.tr;

import io.github.keynercm.firmador.domain.SigningHistory;
import io.github.keynercm.firmador.domain.SigningRecord;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import tools.jackson.core.JacksonException;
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

  private static final JsonMapper MAPPER = JsonMapper.builder().build();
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
    this.file = Objects.requireNonNull(file, "file").toAbsolutePath();
  }

  @Override
  public synchronized List<SigningRecord> entries() throws IOException {
    return read().records();
  }

  @Override
  public synchronized void add(SigningRecord record) throws IOException {
    Objects.requireNonNull(record, "record");
    locked(() -> {
      List<SigningRecord> records = new ArrayList<>();
      records.add(record);
      records.addAll(readForUpdate());
      write(records.subList(0, Math.min(records.size(), MAX_ENTRIES)));
    });
  }

  @Override
  public synchronized void remove(SigningRecord record) throws IOException {
    locked(() -> {
      List<SigningRecord> records = new ArrayList<>(readForUpdate());
      if (records.remove(record)) {
        write(records);
      }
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
    if (!FORMAT.equals(root.path("formato").stringValue(null))
        || root.path("version").asInt(0) != VERSION) {
      return Contents.DAMAGED;
    }
    List<SigningRecord> records = new ArrayList<>();
    for (JsonNode node : root.path("firmas")) {
      if (records.size() >= MAX_ENTRIES) {
        break;
      }
      try {
        records.add(record(node));
      } catch (IllegalArgumentException | DateTimeParseException e) {
        // Registro dañado: se omite y se conservan los demás.
      }
    }
    return new Contents(false, List.copyOf(records));
  }

  /** Lee para modificar: si el archivo no se puede leer, antes lo guarda aparte. */
  private List<SigningRecord> readForUpdate() throws IOException {
    Contents contents = read();
    if (contents.damaged()) {
      Path backup =
          file.resolveSibling(file.getFileName() + DAMAGED_SUFFIX + STAMP.format(Instant.now()));
      Files.move(file, backup);
    }
    return contents.records();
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
      Files.move(
          temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temporary);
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
      Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwx------"));
    }
    return folder;
  }

  /** Acción sobre el archivo que puede fallar con una excepción de E/S. */
  @FunctionalInterface
  private interface Update {
    void run() throws IOException;
  }

  /** Ejecuta un cambio con un candado entre procesos, por si hay dos ventanas abiertas. */
  private void locked(Update update) throws IOException {
    Path lockFile = folder().resolve(".historial.lock");
    try (FileChannel channel =
        FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
      FileLock lock = channel.lock();
      try {
        update.run();
      } finally {
        lock.release();
      }
    }
  }

  private static SigningRecord record(JsonNode node) {
    return new SigningRecord(
        Instant.parse(string(node, "firmadoEl")),
        string(node, "documento"),
        string(node, "original"),
        string(node, "firmado"),
        string(node, "sha256"),
        string(node, "firmante"));
  }

  private static String string(JsonNode node, String field) {
    JsonNode value = node.get(field);
    if (value == null || !value.isString()) {
      throw new IllegalArgumentException(tr("El campo \"%s\" debe ser un texto", field));
    }
    return value.stringValue();
  }
}
