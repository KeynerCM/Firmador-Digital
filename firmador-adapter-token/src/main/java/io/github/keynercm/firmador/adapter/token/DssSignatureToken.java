package io.github.keynercm.firmador.adapter.token;

import static io.github.keynercm.firmador.adapter.token.Texts.tr;

import eu.europa.esig.dss.model.DSSException;
import eu.europa.esig.dss.model.SignatureValue;
import eu.europa.esig.dss.model.ToBeSigned;
import eu.europa.esig.dss.model.x509.CertificateToken;
import eu.europa.esig.dss.token.DSSPrivateKeyEntry;
import eu.europa.esig.dss.token.MSCAPISignatureToken;
import eu.europa.esig.dss.token.SignatureTokenConnection;
import io.github.keynercm.firmador.domain.DigestAlgorithm;
import io.github.keynercm.firmador.domain.EncodedCertificate;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.TokenException;
import java.nio.file.Path;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Implementa {@link SignatureToken} sobre las conexiones de token de EU DSS.
 *
 * <p>Se crea con {@link #windowsStore()} (almacén de certificados de Windows; el PIN lo pide el
 * middleware de la tarjeta) o con {@link #pkcs11(Path, PinSource)} (librería PKCS#11 del
 * fabricante; el PIN lo entrega un {@link PinSource}).
 */
public final class DssSignatureToken implements SignatureToken {

  private static final int NON_REPUDIATION = 1;

  private final SignatureTokenConnection connection;

  /** Llaves de la última lectura; se reemplaza entera, nunca a medias. */
  private volatile Map<String, DSSPrivateKeyEntry> entries = Map.of();

  private final AtomicBoolean closed = new AtomicBoolean();

  DssSignatureToken(SignatureTokenConnection connection) {
    this.connection = Objects.requireNonNull(connection, "connection");
  }

  /**
   * Abre el almacén de certificados de Windows (MSCAPI). Las tarjetas aparecen ahí gracias al
   * minidriver del fabricante, que es quien pide el PIN en una ventana del sistema.
   *
   * @return el token
   */
  public static DssSignatureToken windowsStore() {
    return new DssSignatureToken(new MSCAPISignatureToken());
  }

  /**
   * Abre la tarjeta con la librería PKCS#11 del fabricante, en el primer slot disponible.
   *
   * @param library ruta absoluta de la librería, por ejemplo {@code idoPKCS.dll}
   * @param pinSource fuente del PIN
   * @return el token
   * @throws SigningException si la ruta de la librería no es aceptable
   */
  public static DssSignatureToken pkcs11(Path library, PinSource pinSource) {
    return pkcs11(library, pinSource, OptionalInt.empty());
  }

  /**
   * Abre la tarjeta con la librería PKCS#11 del fabricante en un slot concreto, por ejemplo cuando
   * hay varios lectores conectados.
   *
   * @param library ruta absoluta de la librería, por ejemplo {@code idoPKCS.dll}
   * @param pinSource fuente del PIN
   * @param slotId identificador PKCS#11 del slot; vacío para usar el primero disponible
   * @return el token
   * @throws SigningException si la ruta de la librería no es aceptable
   */
  public static DssSignatureToken pkcs11(Path library, PinSource pinSource, OptionalInt slotId) {
    Objects.requireNonNull(pinSource, "pinSource");
    Objects.requireNonNull(slotId, "slotId");
    String validated = Pkcs11Library.validate(library).toString();
    // El PIN se borra de la memoria apenas la tarjeta inicia sesión (amenaza T4).
    WipingPkcs11Token token =
        slotId.isPresent()
            ? WipingPkcs11Token.open(validated, pinSource, slotId.getAsInt())
            : WipingPkcs11Token.open(validated, pinSource);
    return new DssSignatureToken(token);
  }

  @Override
  public List<SigningKey> signingKeys() {
    List<DSSPrivateKeyEntry> keys;
    try {
      keys = connection.getKeys();
    } catch (DSSException e) {
      throw new TokenException(
          Pkcs11Errors.describe(e)
              .orElseGet(() ->
                  tr(
                      "No se pudo leer la tarjeta. Verifique que el lector esté conectado y la"
                          + " tarjeta insertada.")),
          e);
    }
    List<SigningKey> result = new ArrayList<>(keys.size());
    Map<String, DSSPrivateKeyEntry> read = new HashMap<>();
    for (DSSPrivateKeyEntry entry : keys) {
      SigningKey key = toSigningKey(entry);
      read.put(key.id(), entry);
      result.add(key);
    }
    entries = Map.copyOf(read);
    return List.copyOf(result);
  }

  @Override
  public byte[] sign(SigningKey key, byte[] dataToSign, DigestAlgorithm digestAlgorithm) {
    DSSPrivateKeyEntry entry = entries.get(key.id());
    if (entry == null) {
      throw new SigningException(
          tr("La llave seleccionada ya no está disponible. Vuelva a leer la tarjeta."));
    }
    try {
      SignatureValue value =
          connection.sign(new ToBeSigned(dataToSign), toDssDigest(digestAlgorithm), entry);
      return value.getValue();
    } catch (DSSException e) {
      throw new TokenException(
          Pkcs11Errors.describe(e)
              .orElseGet(() ->
                  tr(
                      "La tarjeta no pudo firmar. Verifique el PIN y que la tarjeta siga conectada.")),
          e);
    }
  }

  /**
   * El almacén de Windows se puede conservar abierto: el minidriver de la tarjeta decide cuándo
   * pedir el PIN, y abrirlo de nuevo no cambia eso. Lo que se ahorra es volver a recorrer el
   * almacén, que con la tarjeta tarda varios segundos.
   */
  @Override
  public boolean reusable() {
    return connection instanceof MSCAPISignatureToken;
  }

  @Override
  public void close() {
    // Cerrar dos veces (por ejemplo, al salir después de un error) no vuelve a tocar la librería.
    if (!closed.compareAndSet(false, true)) {
      return;
    }
    entries = Map.of();
    connection.close();
  }

  private static SigningKey toSigningKey(DSSPrivateKeyEntry entry) {
    CertificateToken certificate = entry.getCertificate();
    X509Certificate x509 = certificate.getCertificate();
    List<EncodedCertificate> chain = new ArrayList<>();
    chain.add(EncodedCertificate.ofDer(certificate.getEncoded()));
    CertificateToken[] tokenChain = entry.getCertificateChain();
    if (tokenChain != null) {
      Arrays.stream(tokenChain)
          .filter(token -> !token.equals(certificate))
          .map(token -> EncodedCertificate.ofDer(token.getEncoded()))
          .forEach(chain::add);
    }
    return new SigningKey(
        certificate.getDSSIdAsString(),
        DistinguishedNames.commonName(x509.getSubjectX500Principal())
            .orElseGet(() -> x509.getSubjectX500Principal().getName()),
        x509.getNotBefore().toInstant(),
        x509.getNotAfter().toInstant(),
        hasNonRepudiation(x509),
        chain,
        DistinguishedNames.serialNumber(x509.getSubjectX500Principal()));
  }

  private static boolean hasNonRepudiation(X509Certificate certificate) {
    boolean[] keyUsage = certificate.getKeyUsage();
    return keyUsage != null && keyUsage.length > NON_REPUDIATION && keyUsage[NON_REPUDIATION];
  }

  private static eu.europa.esig.dss.enumerations.DigestAlgorithm toDssDigest(
      DigestAlgorithm algorithm) {
    return switch (algorithm) {
      case SHA256 -> eu.europa.esig.dss.enumerations.DigestAlgorithm.SHA256;
      case SHA384 -> eu.europa.esig.dss.enumerations.DigestAlgorithm.SHA384;
      case SHA512 -> eu.europa.esig.dss.enumerations.DigestAlgorithm.SHA512;
    };
  }
}
