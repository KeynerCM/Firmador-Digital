package io.github.keynercm.firmador.domain;

import java.util.Objects;
import java.util.Optional;

/**
 * Solicitud para firmar un documento PDF.
 *
 * @param document documento a firmar
 * @param key llave con la que se firma
 * @param reason motivo de la firma, si se indica
 * @param location lugar de la firma, si se indica
 * @param stamp sello visible, si se pide uno; sin sello la firma es invisible
 */
public record SignatureRequest(
    PdfDocument document,
    SigningKey key,
    Optional<String> reason,
    Optional<String> location,
    Optional<VisibleStamp> stamp) {

  /** Longitud máxima del motivo y del lugar, para que quepan en el diccionario de firma. */
  public static final int MAX_TEXT_LENGTH = 120;

  /** Valida los datos de la solicitud. */
  public SignatureRequest {
    Objects.requireNonNull(document, "document");
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(location, "location");
    Objects.requireNonNull(stamp, "stamp");
    reason.ifPresent(text -> requireValidText("motivo", text));
    location.ifPresent(text -> requireValidText("lugar", text));
  }

  /**
   * Crea una solicitud de firma invisible.
   *
   * @param document documento a firmar
   * @param key llave con la que se firma
   * @param reason motivo, si se indica
   * @param location lugar, si se indica
   */
  public SignatureRequest(
      PdfDocument document, SigningKey key, Optional<String> reason, Optional<String> location) {
    this(document, key, reason, location, Optional.empty());
  }

  /**
   * Crea una solicitud sin motivo ni lugar.
   *
   * @param document documento a firmar
   * @param key llave con la que se firma
   * @return la solicitud
   */
  public static SignatureRequest of(PdfDocument document, SigningKey key) {
    return new SignatureRequest(document, key, Optional.empty(), Optional.empty());
  }

  private static void requireValidText(String field, String text) {
    if (text.isBlank() || text.length() > MAX_TEXT_LENGTH) {
      throw new IllegalArgumentException(
          "El " + field + " debe tener entre 1 y " + MAX_TEXT_LENGTH + " caracteres");
    }
    if (text.chars().anyMatch(Character::isISOControl)) {
      throw new IllegalArgumentException("El " + field + " no puede tener caracteres de control");
    }
  }
}
