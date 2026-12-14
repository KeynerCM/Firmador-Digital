package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

import java.time.Instant;
import java.util.Objects;

/**
 * Una firma hecha con el programa, para el historial local (RF-11). Guarda dónde quedó el documento
 * y su resumen SHA-256, nunca el contenido.
 *
 * @param signedAt momento en que se guardó el firmado
 * @param documentName nombre del documento original
 * @param originalPath ruta del documento original
 * @param signedPath ruta del documento firmado
 * @param sha256 resumen SHA-256 del documento firmado, en hexadecimal en minúsculas
 * @param signer nombre de quien firmó, como lo muestra el certificado
 */
public record SigningRecord(
    Instant signedAt,
    String documentName,
    String originalPath,
    String signedPath,
    String sha256,
    String signer) {

  /** Largo máximo de una ruta. */
  public static final int MAX_PATH_LENGTH = 4096;

  /** Largo máximo de un nombre. */
  public static final int MAX_NAME_LENGTH = 512;

  /**
   * Valida el registro.
   *
   * @throws IllegalArgumentException si falta un dato, el resumen no es SHA-256 en hexadecimal, un
   *     texto es demasiado largo o trae caracteres de control
   */
  public SigningRecord {
    Objects.requireNonNull(signedAt, "signedAt");
    check(documentName, "documentName", MAX_NAME_LENGTH);
    check(originalPath, "originalPath", MAX_PATH_LENGTH);
    check(signedPath, "signedPath", MAX_PATH_LENGTH);
    check(signer, "signer", MAX_NAME_LENGTH);
    Objects.requireNonNull(sha256, "sha256");
    if (sha256.length() != 64) {
      throw new IllegalArgumentException(tr("El resumen debe ser SHA-256 en hexadecimal"));
    }
    for (int index = 0; index < sha256.length(); index++) {
      char character = sha256.charAt(index);
      if ((character < '0' || character > '9') && (character < 'a' || character > 'f')) {
        throw new IllegalArgumentException(tr("El resumen debe ser SHA-256 en hexadecimal"));
      }
    }
  }

  private static void check(String value, String field, int maxLength) {
    Objects.requireNonNull(value, field);
    if (value.isBlank() || value.length() > maxLength) {
      throw new IllegalArgumentException(tr("%s vacío o demasiado largo", field));
    }
    for (int index = 0; index < value.length(); index++) {
      if (Character.isISOControl(value.charAt(index))) {
        throw new IllegalArgumentException(tr("%s con caracteres de control", field));
      }
    }
  }
}
