package io.github.keynercm.firmador.adapter.infra;

import static io.github.keynercm.firmador.adapter.infra.Texts.tr;

import io.github.keynercm.firmador.domain.SigningHistory;
import io.github.keynercm.firmador.domain.SigningRecord;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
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
 * <p>Cada cambio reescribe el archivo de forma atómica. Un archivo dañado o demasiado grande se
 * trata como vacío y un registro inválido se omite, para que el historial nunca impida firmar.
 */
public final class JsonSigningHistory implements SigningHistory {

  /** Nombre del formato. */
  public static final String FORMAT = "firmador-historial";

  /** Versión del formato. */
  public static final int VERSION = 1;

  /** Tamaño máximo que se lee del archivo. */
  public static final long MAX_BYTES = 4L * 1024 * 1024;

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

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
    if (!Files.isRegularFile(file) || Files.size(file) > MAX_BYTES) {
      return List.of();
    }
    JsonNode root;
    try {
      root = MAPPER.readTree(Files.readAllBytes(file));
    } catch (JacksonException e) {
      return List.of();
    }
    if (!FORMAT.equals(root.path("formato").stringValue(null))
        || root.path("version").asInt(0) != VERSION) {
      return List.of();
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
    return List.copyOf(records);
  }

  @Override
  public synchronized void add(SigningRecord record) throws IOException {
    Objects.requireNonNull(record, "record");
    List<SigningRecord> records = new ArrayList<>();
    records.add(record);
    records.addAll(entries());
    write(records.subList(0, Math.min(records.size(), MAX_ENTRIES)));
  }

  @Override
  public synchronized void remove(SigningRecord record) throws IOException {
    List<SigningRecord> records = new ArrayList<>(entries());
    if (records.remove(record)) {
      write(records);
    }
  }

  @Override
  public synchronized void clear() throws IOException {
    Files.deleteIfExists(file);
  }

  private void write(List<SigningRecord> records) throws IOException {
    ObjectNode root = MAPPER.createObjectNode();
    root.put("formato", FORMAT);
    root.put("version", VERSION);
    ArrayNode list = root.putArray("firmas");
    for (SigningRecord record : records) {
      ObjectNode node = list.addObject();
      node.put("firmadoEl", record.signedAt().toString());
      node.put("documento", record.documentName());
      node.put("original", record.originalPath());
      node.put("firmado", record.signedPath());
      node.put("sha256", record.sha256());
      node.put("firmante", record.signer());
    }
    byte[] content = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(root);
    Path folder = file.getParent();
    if (folder == null) {
      throw new IOException("Ruta del historial inválida: " + file);
    }
    Files.createDirectories(folder);
    Path temporary = Files.createTempFile(folder, ".historial-", ".tmp");
    try {
      Files.write(temporary, content);
      Files.move(
          temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temporary);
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
