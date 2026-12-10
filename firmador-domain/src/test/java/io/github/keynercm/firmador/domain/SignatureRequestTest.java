package io.github.keynercm.firmador.domain;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SignatureRequestTest {

  private static final PdfDocument DOCUMENT =
      PdfDocument.of("a.pdf", "%PDF-1.7".getBytes(US_ASCII));
  private static final SigningKey KEY =
      new SigningKey(
          "id",
          "X",
          Instant.EPOCH,
          Instant.EPOCH.plusSeconds(1),
          true,
          List.of(EncodedCertificate.ofDer(new byte[] {1})));

  @Test
  void createsRequestWithoutReasonOrLocation() {
    SignatureRequest request = SignatureRequest.of(DOCUMENT, KEY);

    assertThat(request.reason()).isEmpty();
    assertThat(request.location()).isEmpty();
  }

  @Test
  void stampIsOptional() {
    assertThat(SignatureRequest.of(DOCUMENT, KEY).stamp()).isEmpty();
    VisibleStamp stamp =
        new VisibleStamp(
            StampModelTest.template(), new StampPlacement(1, 10, 10, 120), Optional.empty());
    assertThat(
            new SignatureRequest(
                    DOCUMENT, KEY, Optional.empty(), Optional.empty(), Optional.of(stamp))
                .stamp())
        .contains(stamp);
  }

  @Test
  void acceptsReasonAndLocationWithAccents() {
    SignatureRequest request =
        new SignatureRequest(DOCUMENT, KEY, Optional.of("Aprobación"), Optional.of("Limón"));

    assertThat(request.reason()).contains("Aprobación");
    assertThat(request.location()).contains("Limón");
  }

  @Test
  void rejectsBlankTooLongOrControlCharacters() {
    assertThatThrownBy(
            () -> new SignatureRequest(DOCUMENT, KEY, Optional.of(" "), Optional.empty()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            new SignatureRequest(DOCUMENT, KEY, Optional.empty(), Optional.of("x".repeat(121))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new SignatureRequest(DOCUMENT, KEY, Optional.of("a\nb"), Optional.empty()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
