package io.github.keynercm.firmador.application;

import static java.nio.charset.StandardCharsets.US_ASCII;

import io.github.keynercm.firmador.domain.DigestAlgorithm;
import io.github.keynercm.firmador.domain.EncodedCertificate;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/** Datos y dobles de prueba compartidos. */
final class Fixtures {

  static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
  static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  static final PdfDocument UNSIGNED = PdfDocument.of("in.pdf", "%PDF-1.7 a".getBytes(US_ASCII));
  static final PdfDocument SIGNED = PdfDocument.of("out.pdf", "%PDF-1.7 b".getBytes(US_ASCII));

  private Fixtures() {}

  static SigningKey key(String id, boolean nonRepudiation, Instant notAfter) {
    return new SigningKey(
        id,
        "PERSONA (" + id + ")",
        NOW.minusSeconds(86_400),
        notAfter,
        nonRepudiation,
        List.of(EncodedCertificate.ofDer(new byte[] {1})));
  }

  static SigningKey signingKey() {
    return key("firma", true, NOW.plusSeconds(86_400));
  }

  static SignatureCheck check(String id, Indication indication, SignatureLevel level) {
    return new SignatureCheck(
        id,
        "PERSONA",
        indication,
        indication == Indication.TOTAL_PASSED ? Optional.empty() : Optional.of("NO_POE"),
        Optional.ofNullable(level),
        Optional.of(NOW));
  }

  /** Token en memoria que devuelve llaves fijas. */
  static final class FakeToken implements SignatureToken {
    private final List<SigningKey> keys;

    FakeToken(List<SigningKey> keys) {
      this.keys = List.copyOf(keys);
    }

    @Override
    public List<SigningKey> signingKeys() {
      return keys;
    }

    @Override
    public byte[] sign(SigningKey key, byte[] dataToSign, DigestAlgorithm digestAlgorithm) {
      return new byte[] {42};
    }

    @Override
    public void close() {
      // Nada que liberar en memoria.
    }
  }
}
