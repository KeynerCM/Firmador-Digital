package io.github.keynercm.firmador.ui.viewmodel;

import io.github.keynercm.firmador.application.ListSigningKeysUseCase;
import io.github.keynercm.firmador.application.SignDocumentUseCase;
import io.github.keynercm.firmador.application.ValidateDocumentUseCase;
import io.github.keynercm.firmador.domain.DigestAlgorithm;
import io.github.keynercm.firmador.domain.EncodedCertificate;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.PageImage;
import io.github.keynercm.firmador.domain.PageSize;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.domain.PdfSigner;
import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.StampBox;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.domain.ValidationReport;
import io.github.keynercm.firmador.ui.DocumentFiles;
import io.github.keynercm.firmador.ui.TemplateCatalog;
import io.github.keynercm.firmador.ui.UiServices;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Dobles de prueba de todos los servicios de la interfaz. */
final class FakeUi {

  static final Instant NOW = Instant.parse("2026-12-10T15:00:00Z");
  static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("America/Costa_Rica"));
  static final Path INPUT = Path.of("docs", "constancia.pdf");
  static final PageSize LETTER = new PageSize(612, 792);

  final List<SigningKey> keysOnCard = new ArrayList<>(List.of(key("firma-1", "ANA PÉREZ (FIRMA)")));
  final Map<Path, PdfDocument> written = new HashMap<>();
  final List<SignatureRequest> signRequests = new ArrayList<>();
  final List<StampValues> renderedValues = new ArrayList<>();
  List<PageSize> pages = List.of(LETTER, LETTER);
  RuntimeException signerFailure;
  ValidationReport validationReport = new ValidationReport(List.of());

  static SigningKey key(String id, String name) {
    return new SigningKey(
        id,
        name,
        NOW.minusSeconds(3600),
        NOW.plusSeconds(3600),
        true,
        List.of(EncodedCertificate.ofDer(new byte[] {1})),
        Optional.of("CPF-01-0234-0567"));
  }

  static StampTemplate template(String name, double width, double height) {
    return new StampTemplate(
        name,
        width,
        height,
        List.of(
            new StampElement.Text(new StampBox(0, 0, width, 10), "{nombre}", 8, false, "#000000")));
  }

  static PdfDocument pdf(String name) {
    return PdfDocument.of(name, ("%PDF-1.7 " + name).getBytes(StandardCharsets.US_ASCII));
  }

  static SignatureCheck check(String id, boolean valid) {
    return new SignatureCheck(
        id,
        "ANA PÉREZ (FIRMA)",
        valid ? Indication.TOTAL_PASSED : Indication.INDETERMINATE,
        Optional.empty(),
        Optional.of(SignatureLevel.B_LTA),
        Optional.of(NOW));
  }

  UiServices services() {
    PdfSigner signer =
        (request, appearance, token, level) -> {
          if (signerFailure != null) {
            throw signerFailure;
          }
          signRequests.add(request);
          return pdf("firmado");
        };
    ValidationReport afterSigning = new ValidationReport(List.of(check("nueva", true)));
    io.github.keynercm.firmador.domain.SignatureValidator validator =
        document ->
            document.name().equals("firmado")
                ? afterSigning
                : document.name().equals("validar.pdf")
                    ? validationReport
                    : new ValidationReport(List.of());
    PdfPreview preview =
        new PdfPreview() {
          @Override
          public List<PageSize> pageSizes(PdfDocument document) {
            return pages;
          }

          @Override
          public PageImage renderPage(PdfDocument document, int page, double scale) {
            return new PageImage(new byte[] {1}, 1, 1);
          }
        };
    DocumentFiles files =
        new DocumentFiles() {
          @Override
          public PdfDocument read(Path path) {
            return pdf(String.valueOf(path.getFileName()));
          }

          @Override
          public Path signedPathFor(Path original) {
            return original.resolveSibling("constancia-firmado.pdf");
          }

          @Override
          public void writeNew(Path path, PdfDocument document) {
            written.put(path, document);
          }
        };
    TemplateCatalog templates =
        new TemplateCatalog() {
          @Override
          public StampTemplate defaultTemplate() {
            return template("Predeterminado", 220, 70);
          }

          @Override
          public StampTemplate load(Path path) {
            return template("Cargada", 100, 50);
          }
        };
    return new UiServices(
        new SignDocumentUseCase(
            signer,
            validator,
            (stamp, values) -> {
              renderedValues.add(values);
              return new RenderedStamp(new byte[] {1}, stamp.placement(), 10);
            },
            CLOCK),
        new ListSigningKeysUseCase(CLOCK),
        new ValidateDocumentUseCase(validator),
        preview,
        (stamp, values) -> {
          renderedValues.add(values);
          return new RenderedStamp(
              new byte[] {1}, stamp.placement(), stamp.placement().heightFor(stamp.template()));
        },
        () -> new CardToken(keysOnCard),
        files,
        templates,
        CLOCK);
  }

  /** Tarjeta en memoria. */
  private record CardToken(List<SigningKey> keys) implements SignatureToken {
    @Override
    public List<SigningKey> signingKeys() {
      if (keys.isEmpty()) {
        throw new SigningException("No hay tarjeta");
      }
      return List.copyOf(keys);
    }

    @Override
    public byte[] sign(SigningKey key, byte[] dataToSign, DigestAlgorithm digestAlgorithm) {
      return new byte[] {1};
    }

    @Override
    public void close() {
      // Nada que liberar.
    }
  }
}
