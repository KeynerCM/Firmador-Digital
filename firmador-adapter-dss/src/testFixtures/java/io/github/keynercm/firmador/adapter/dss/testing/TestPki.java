package io.github.keynercm.firmador.adapter.dss.testing;

import eu.europa.esig.dss.model.InMemoryDocument;
import eu.europa.esig.dss.model.x509.CertificateToken;
import eu.europa.esig.dss.model.x509.revocation.ocsp.OCSP;
import eu.europa.esig.dss.spi.DSSUtils;
import eu.europa.esig.dss.spi.x509.revocation.RevocationSource;
import eu.europa.esig.dss.spi.x509.revocation.RevocationToken;
import eu.europa.esig.dss.spi.x509.revocation.crl.ExternalResourcesCRLSource;
import eu.europa.esig.dss.spi.x509.revocation.ocsp.OCSPToken;
import eu.europa.esig.dss.spi.x509.tsp.KeyEntityTSPSource;
import io.github.keynercm.firmador.adapter.dss.DssTrustServices;
import io.github.keynercm.firmador.domain.DigestAlgorithm;
import io.github.keynercm.firmador.domain.EncodedCertificate;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningKey;
import java.io.IOException;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.cert.CertificateEncodingException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.CRLReason;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.CertIOException;
import org.bouncycastle.cert.X509CRLHolder;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.X509v2CRLBuilder;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cert.ocsp.BasicOCSPResp;
import org.bouncycastle.cert.ocsp.BasicOCSPRespBuilder;
import org.bouncycastle.cert.ocsp.CertificateID;
import org.bouncycastle.cert.ocsp.CertificateStatus;
import org.bouncycastle.cert.ocsp.OCSPException;
import org.bouncycastle.cert.ocsp.jcajce.JcaBasicOCSPRespBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.DigestCalculatorProvider;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

/**
 * PKI de prueba en memoria que imita la jerarquía de la firma digital de Costa Rica: una raíz, un
 * firmante de persona física con no repudio y una TSA. Las CRL las emite la raíz.
 *
 * <p>Permite probar la firma PAdES-BASELINE-LTA completa sin red ni tarjeta. Nada de esto tiene
 * validez fuera de las pruebas.
 */
public final class TestPki {

  private static final String SIGNATURE_ALGORITHM = "SHA256withRSA";
  private static final AtomicLong SERIALS = new AtomicLong(1000);

  private final KeyPair rootKeys;
  private final X509Certificate root;
  private final KeyPair signerKeys;
  private final X509Certificate signer;
  private final KeyPair tsaKeys;
  private final X509Certificate tsa;
  private final boolean signerRevoked;

  private TestPki(Options options) throws GeneralSecurityException {
    Instant now = Instant.now();
    this.rootKeys = newKeyPair();
    this.root =
        certificate(
            name("CA RAIZ DE PRUEBA"),
            rootKeys.getPublic(),
            name("CA RAIZ DE PRUEBA"),
            rootKeys.getPrivate(),
            now.minus(Duration.ofDays(365)),
            now.plus(Duration.ofDays(3650)),
            Profile.ROOT);
    this.signerKeys = newKeyPair();
    this.signer =
        certificate(
            name("PERSONA DE PRUEBA (FIRMA)"),
            signerKeys.getPublic(),
            name("CA RAIZ DE PRUEBA"),
            rootKeys.getPrivate(),
            options.signerExpired ? now.minus(Duration.ofDays(400)) : now.minus(Duration.ofDays(1)),
            options.signerExpired ? now.minus(Duration.ofDays(1)) : now.plus(Duration.ofDays(365)),
            options.authentication ? Profile.AUTHENTICATION : Profile.SIGNER);
    this.tsaKeys = newKeyPair();
    this.tsa =
        certificate(
            name("TSA DE PRUEBA"),
            tsaKeys.getPublic(),
            name("CA RAIZ DE PRUEBA"),
            rootKeys.getPrivate(),
            now.minus(Duration.ofDays(1)),
            now.plus(Duration.ofDays(365)),
            Profile.TSA);
    this.signerRevoked = options.signerRevoked;
  }

  /**
   * PKI con un firmante vigente y sin revocar.
   *
   * @return la PKI
   */
  public static TestPki create() {
    return build(new Options(false, false, false));
  }

  /**
   * PKI cuyo firmante aparece revocado en la CRL de la raíz.
   *
   * @return la PKI
   */
  public static TestPki withRevokedSigner() {
    return build(new Options(true, false, false));
  }

  /**
   * PKI cuyo certificado de firmante ya venció.
   *
   * @return la PKI
   */
  public static TestPki withExpiredSigner() {
    return build(new Options(false, true, false));
  }

  /**
   * PKI cuyo firmante tiene un certificado de autenticación (sin no repudio), como el segundo
   * certificado de la tarjeta.
   *
   * @return la PKI
   */
  public static TestPki withAuthenticationSigner() {
    return build(new Options(false, false, true));
  }

  private static TestPki build(Options options) {
    try {
      return new TestPki(options);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("No se pudo crear la PKI de prueba", e);
    }
  }

  /**
   * Servicios de confianza completos: raíz de prueba, TSA en memoria y CRL de la raíz.
   *
   * @return los servicios
   */
  public DssTrustServices trustServices() {
    return baseServices()
        .crlSource(new ExternalResourcesCRLSource(new InMemoryDocument(crl())))
        .build();
  }

  /**
   * Servicios completos salvo la TSA, que es la de otra PKI: sus sellos no encadenan a la raíz de
   * confianza, como pasaría con una TSA desconocida elegida en los ajustes.
   *
   * @param other PKI de la TSA
   * @return los servicios
   */
  public DssTrustServices trustServicesWithTimestampsFrom(TestPki other) {
    return DssTrustServices.builder()
        .trustAnchor(DSSUtils.loadCertificate(encoded(root)))
        .timestampSource(other.timestampSource())
        .crlSource(new ExternalResourcesCRLSource(new InMemoryDocument(crl())))
        .build();
  }

  /**
   * Servicios completos, pero con la TSA revocada en la CRL de la raíz desde antes de ahora: un
   * sello hecho con ella no puede contar como hora certificada.
   *
   * @return los servicios
   */
  public DssTrustServices trustServicesWithRevokedTimestampAuthority() {
    return baseServices()
        .crlSource(new ExternalResourcesCRLSource(new InMemoryDocument(crl(true))))
        .build();
  }

  /**
   * Servicios completos con OCSP como única fuente de revocación, sin CRL.
   *
   * @param ocsp fuente OCSP, por ejemplo {@link #ocspSource(Instant, Instant)}
   * @return los servicios
   */
  public DssTrustServices trustServicesWithOcsp(RevocationSource<OCSP> ocsp) {
    return baseServices().ocspSource(ocsp).build();
  }

  /**
   * Servicios sin ninguna fuente de revocación, para probar la falla segura.
   *
   * @return los servicios
   */
  public DssTrustServices trustServicesWithoutRevocation() {
    return baseServices().build();
  }

  /**
   * Llave de firma del firmante de prueba, como la describiría el adaptador de la tarjeta.
   *
   * @return la llave
   */
  public SigningKey signingKey() {
    try {
      return new SigningKey(
          "prueba-firmante",
          "PERSONA DE PRUEBA (FIRMA)",
          signer.getNotBefore().toInstant(),
          signer.getNotAfter().toInstant(),
          true,
          List.of(
              EncodedCertificate.ofDer(signer.getEncoded()),
              EncodedCertificate.ofDer(root.getEncoded())));
    } catch (CertificateException e) {
      throw new IllegalStateException(e);
    }
  }

  /**
   * Token de software con la llave privada del firmante; reemplaza a la tarjeta.
   *
   * @return el token
   */
  public SignatureToken token() {
    return new SoftwareToken(signingKey(), signerKeys.getPrivate());
  }

  private DssTrustServices.Builder baseServices() {
    return DssTrustServices.builder()
        .trustAnchor(DSSUtils.loadCertificate(encoded(root)))
        .timestampSource(timestampSource());
  }

  private KeyEntityTSPSource timestampSource() {
    KeyEntityTSPSource timestampSource =
        new KeyEntityTSPSource(tsaKeys.getPrivate(), tsa, List.of(tsa, root));
    timestampSource.setTsaPolicy("1.2.3.4");
    return timestampSource;
  }

  /**
   * Fuente OCSP de la raíz que responde «vigente» para cualquier certificado, con las fechas
   * indicadas: sirve para probar respuestas viejas, futuras o sin {@code nextUpdate}.
   *
   * @param thisUpdate desde cuándo vale la respuesta
   * @param nextUpdate hasta cuándo vale, o {@code null} para no indicarlo
   * @return la fuente
   */
  public RevocationSource<OCSP> ocspSource(Instant thisUpdate, Instant nextUpdate) {
    return new FixedOcspSource(rootKeys.getPrivate(), root, thisUpdate, nextUpdate);
  }

  /** Respuestas OCSP firmadas por la raíz, con fechas fijas. */
  private static final class FixedOcspSource implements RevocationSource<OCSP> {
    private static final long serialVersionUID = 1L;

    private final PrivateKey rootKey;
    private final X509Certificate root;
    private final Instant thisUpdate;
    private final Instant nextUpdate;

    FixedOcspSource(
        PrivateKey rootKey, X509Certificate root, Instant thisUpdate, Instant nextUpdate) {
      this.rootKey = rootKey;
      this.root = root;
      this.thisUpdate = thisUpdate;
      this.nextUpdate = nextUpdate;
    }

    @Override
    public RevocationToken<OCSP> getRevocationToken(
        CertificateToken certificate, CertificateToken issuer) {
      try {
        DigestCalculatorProvider digests = new JcaDigestCalculatorProviderBuilder().build();
        CertificateID id =
            new CertificateID(
                digests.get(CertificateID.HASH_SHA1),
                new JcaX509CertificateHolder(root),
                certificate.getSerialNumber());
        BasicOCSPRespBuilder builder =
            new JcaBasicOCSPRespBuilder(root.getPublicKey(), digests.get(CertificateID.HASH_SHA1));
        builder.addResponse(
            id,
            CertificateStatus.GOOD,
            Date.from(thisUpdate),
            nextUpdate == null ? null : Date.from(nextUpdate));
        BasicOCSPResp response =
            builder.build(
                contentSigner(rootKey),
                new X509CertificateHolder[] {new JcaX509CertificateHolder(root)},
                Date.from(thisUpdate));
        return new OCSPToken(response, response.getResponses()[0], certificate, issuer);
      } catch (OperatorCreationException | OCSPException | CertificateEncodingException e) {
        throw new IllegalStateException("No se pudo emitir la respuesta OCSP de prueba", e);
      }
    }
  }

  private byte[] crl() {
    return crl(false);
  }

  private byte[] crl(boolean tsaRevoked) {
    Instant now = Instant.now();
    X509v2CRLBuilder builder =
        new X509v2CRLBuilder(name("CA RAIZ DE PRUEBA"), Date.from(now.minusSeconds(60)));
    builder.setNextUpdate(Date.from(now.plus(Duration.ofDays(1))));
    if (signerRevoked) {
      builder.addCRLEntry(
          signer.getSerialNumber(), Date.from(now.minusSeconds(120)), CRLReason.keyCompromise);
    }
    if (tsaRevoked) {
      builder.addCRLEntry(
          tsa.getSerialNumber(), Date.from(now.minusSeconds(3600)), CRLReason.keyCompromise);
    }
    try {
      X509CRLHolder holder = builder.build(contentSigner(rootKeys.getPrivate()));
      return holder.getEncoded();
    } catch (IOException e) {
      throw new IllegalStateException("No se pudo emitir la CRL de prueba", e);
    }
  }

  private enum Profile {
    ROOT,
    SIGNER,
    AUTHENTICATION,
    TSA
  }

  private record Options(boolean signerRevoked, boolean signerExpired, boolean authentication) {}

  private static X500Name name(String commonName) {
    return new X500Name("CN=" + commonName + ", O=FIRMADOR DIGITAL PRUEBAS, C=CR");
  }

  private static KeyPair newKeyPair() throws GeneralSecurityException {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    return generator.generateKeyPair();
  }

  private static X509Certificate certificate(
      X500Name subject,
      PublicKey publicKey,
      X500Name issuer,
      PrivateKey issuerKey,
      Instant notBefore,
      Instant notAfter,
      Profile profile)
      throws GeneralSecurityException {
    X509v3CertificateBuilder builder =
        new JcaX509v3CertificateBuilder(
            issuer,
            BigInteger.valueOf(SERIALS.incrementAndGet()),
            Date.from(notBefore),
            Date.from(notAfter),
            subject,
            publicKey);
    try {
      JcaX509ExtensionUtils extensions = new JcaX509ExtensionUtils();
      builder.addExtension(
          Extension.subjectKeyIdentifier, false, extensions.createSubjectKeyIdentifier(publicKey));
      switch (profile) {
        case ROOT -> {
          builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(true));
          builder.addExtension(
              Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
        }
        case SIGNER -> {
          builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
          builder.addExtension(
              Extension.keyUsage,
              true,
              new KeyUsage(KeyUsage.digitalSignature | KeyUsage.nonRepudiation));
        }
        case AUTHENTICATION -> {
          builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
          builder.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature));
        }
        case TSA -> {
          builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
          builder.addExtension(
              Extension.keyUsage,
              true,
              new KeyUsage(KeyUsage.digitalSignature | KeyUsage.nonRepudiation));
          builder.addExtension(
              Extension.extendedKeyUsage,
              true,
              new ExtendedKeyUsage(KeyPurposeId.id_kp_timeStamping));
        }
      }
    } catch (CertIOException e) {
      throw new IllegalStateException("No se pudieron agregar las extensiones", e);
    }
    return new JcaX509CertificateConverter()
        .getCertificate(builder.build(contentSigner(issuerKey)));
  }

  private static ContentSigner contentSigner(PrivateKey key) {
    try {
      return new JcaContentSignerBuilder(SIGNATURE_ALGORITHM).build(key);
    } catch (OperatorCreationException e) {
      throw new IllegalStateException(e);
    }
  }

  private static byte[] encoded(X509Certificate certificate) {
    try {
      return certificate.getEncoded();
    } catch (CertificateException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Implementación del puerto {@link SignatureToken} con una llave en memoria. */
  private static final class SoftwareToken implements SignatureToken {
    private final SigningKey key;
    private final PrivateKey privateKey;

    SoftwareToken(SigningKey key, PrivateKey privateKey) {
      this.key = key;
      this.privateKey = privateKey;
    }

    @Override
    public List<SigningKey> signingKeys() {
      return List.of(key);
    }

    @Override
    public byte[] sign(SigningKey signingKey, byte[] dataToSign, DigestAlgorithm digestAlgorithm) {
      try {
        Signature signature =
            Signature.getInstance(digestAlgorithm.javaName().replace("-", "") + "withRSA");
        signature.initSign(privateKey);
        signature.update(dataToSign);
        return signature.sign();
      } catch (GeneralSecurityException e) {
        throw new IllegalStateException(e);
      }
    }

    @Override
    public void close() {
      // Nada que liberar.
    }
  }
}
