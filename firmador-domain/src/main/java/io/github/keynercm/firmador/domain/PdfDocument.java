package io.github.keynercm.firmador.domain;

import static io.github.keynercm.firmador.domain.Texts.tr;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Documento PDF en memoria, identificado por un nombre para mostrar.
 *
 * <p>Inmutable: el contenido se copia al crear el objeto y al leerlo.
 */
public final class PdfDocument {

  /** Tamaño máximo admitido (100 MiB), para acotar el uso de memoria con archivos hostiles. */
  public static final int MAX_SIZE_BYTES = 100 * 1024 * 1024;

  private static final byte[] PDF_HEADER = {'%', 'P', 'D', 'F', '-'};

  private final String name;
  private final byte[] content;

  private PdfDocument(String name, byte[] content) {
    this.name = name;
    this.content = content;
  }

  /**
   * Crea un documento después de comprobar que el contenido parece un PDF.
   *
   * @param name nombre para mostrar, por ejemplo el nombre del archivo
   * @param content bytes del documento; se copian
   * @return el documento
   * @throws IllegalArgumentException si está vacío, es demasiado grande o no empieza como un PDF
   */
  public static PdfDocument of(String name, byte[] content) {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(content, "content");
    if (name.isBlank()) {
      throw new IllegalArgumentException(tr("El nombre del documento no puede estar vacío"));
    }
    if (content.length > MAX_SIZE_BYTES) {
      throw new IllegalArgumentException(tr("El documento supera el tamaño máximo de 100 MiB"));
    }
    if (!startsWithPdfHeader(content)) {
      throw new IllegalArgumentException(tr("El archivo no es un documento PDF"));
    }
    return new PdfDocument(name, content.clone());
  }

  private static boolean startsWithPdfHeader(byte[] content) {
    return content.length >= PDF_HEADER.length
        && Arrays.equals(content, 0, PDF_HEADER.length, PDF_HEADER, 0, PDF_HEADER.length);
  }

  /**
   * Nombre para mostrar del documento.
   *
   * @return el nombre
   */
  public String name() {
    return name;
  }

  /**
   * Copia del contenido del documento.
   *
   * @return bytes del PDF
   */
  public byte[] content() {
    return content.clone();
  }

  /**
   * Resumen SHA-256 del contenido, para identificar el documento en un informe.
   *
   * @return resumen en hexadecimal, en minúsculas
   */
  public String sha256() {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("La plataforma Java no ofrece SHA-256", e);
    }
  }

  /**
   * Tamaño del documento.
   *
   * @return cantidad de bytes
   */
  public int size() {
    return content.length;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof PdfDocument that
        && name.equals(that.name)
        && Arrays.equals(content, that.content);
  }

  @Override
  public int hashCode() {
    return 31 * name.hashCode() + Arrays.hashCode(content);
  }

  @Override
  public String toString() {
    return "PdfDocument[" + name + ", " + content.length + " bytes]";
  }
}
