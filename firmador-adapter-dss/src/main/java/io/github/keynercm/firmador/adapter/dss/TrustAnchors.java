package io.github.keynercm.firmador.adapter.dss;

import static io.github.keynercm.firmador.adapter.dss.Texts.tr;

import eu.europa.esig.dss.model.x509.CertificateToken;
import eu.europa.esig.dss.spi.DSSUtils;
import io.github.keynercm.firmador.domain.SigningException;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Raíz de confianza de la firma digital de Costa Rica, incluida en la aplicación y fijada por su
 * huella.
 *
 * <p>La raíz "CA RAIZ NACIONAL - COSTA RICA v2" (MICITT) emite, a través de autoridades
 * intermedias, tanto los certificados de persona física como el de la TSA SINPE. Se carga desde los
 * recursos del módulo y se rechaza si su huella SHA-256 no coincide con la esperada.
 *
 * <p>La huella se verificó contra dos fuentes oficiales: el repositorio de firmadigital.go.cr y la
 * huella SHA-1 {@code 68A24D2B2CB5C4CE9FE300E3B6FCD1DFEEB9C311} publicada por el BCCR en su norma
 * técnica del servicio Firmador.
 */
final class TrustAnchors {

  static final String NATIONAL_ROOT_SHA256 =
      "fd9ea730948ec25875fd3c4a778815f57f2261f739be898dd720fa2e07ef7c42";

  private static final String NATIONAL_ROOT_RESOURCE = "ca-raiz-nacional-costa-rica-v2.cer";

  private TrustAnchors() {}

  /**
   * Carga la raíz nacional y verifica su huella.
   *
   * @return el certificado raíz
   * @throws SigningException si el recurso falta o fue alterado
   */
  static CertificateToken nationalRoot() {
    byte[] encoded = readResource(NATIONAL_ROOT_RESOURCE);
    String fingerprint = sha256Hex(encoded);
    if (!NATIONAL_ROOT_SHA256.equals(fingerprint)) {
      throw new SigningException(
          tr(
              "La raíz de confianza incluida en la aplicación no coincide con la oficial."
                  + " Reinstale la aplicación desde una fuente confiable."));
    }
    return DSSUtils.loadCertificate(encoded);
  }

  private static byte[] readResource(String name) {
    try (InputStream in = TrustAnchors.class.getResourceAsStream(name)) {
      if (in == null) {
        throw new SigningException(tr("Falta la raíz de confianza en la aplicación: %s", name));
      }
      return in.readAllBytes();
    } catch (IOException e) {
      throw new SigningException(tr("No se pudo leer la raíz de confianza: %s", name), e);
    }
  }

  static String sha256Hex(byte[] data) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 no está disponible en esta plataforma", e);
    }
  }
}
