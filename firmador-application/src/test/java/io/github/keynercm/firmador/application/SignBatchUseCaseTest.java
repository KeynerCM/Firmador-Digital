package io.github.keynercm.firmador.application;

import static io.github.keynercm.firmador.application.Fixtures.CLOCK;
import static io.github.keynercm.firmador.application.Fixtures.signingKey;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.PageImage;
import io.github.keynercm.firmador.domain.PageSize;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.domain.PdfSigner;
import io.github.keynercm.firmador.domain.RelativeStampPosition;
import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SignatureValidator;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.StampBox;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.domain.StampRenderer;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.TokenException;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SignBatchUseCaseTest {

  private static final byte[] MARK = "%firmado".getBytes(StandardCharsets.US_ASCII);
  private static final PageSize LETTER = new PageSize(612, 792);

  private final Fixtures.FakeToken token = new Fixtures.FakeToken(List.of(signingKey()));
  private final List<StampPlacement> placements = new ArrayList<>();

  /** Firmador que agrega una marca al final; falla con los documentos que indique la prueba. */
  private static final class MarkingSigner implements PdfSigner {
    final Map<String, RuntimeException> failures = new HashMap<>();

    @Override
    public PdfDocument sign(
        SignatureRequest request,
        Optional<RenderedStamp> appearance,
        SignatureToken token,
        SignatureLevel level) {
      RuntimeException failure = failures.get(request.document().name());
      if (failure != null) {
        throw failure;
      }
      byte[] content = request.document().content();
      byte[] signed = Arrays.copyOf(content, content.length + MARK.length);
      System.arraycopy(MARK, 0, signed, content.length, MARK.length);
      return PdfDocument.of(request.document().name(), signed);
    }
  }

  /** La firma es LTA válida si el documento termina con la marca. */
  private static final SignatureValidator VALIDATOR =
      document -> {
        byte[] content = document.content();
        boolean signed =
            content.length >= MARK.length
                && Arrays.equals(
                    content, content.length - MARK.length, content.length, MARK, 0, MARK.length);
        return new ValidationReport(
            signed
                ? List.of(Fixtures.check("s", Indication.TOTAL_PASSED, SignatureLevel.B_LTA))
                : List.of());
      };

  /** Documentos en memoria: el nombre define la cantidad de páginas («3p.pdf» tiene 3). */
  private static final class MemoryDocuments implements BatchDocuments<String> {
    final Map<String, PdfDocument> written = new HashMap<>();
    final List<String> unreadable = new ArrayList<>();

    @Override
    public String name(String item) {
      return item;
    }

    @Override
    public PdfDocument read(String item) throws IOException {
      if (unreadable.contains(item)) {
        throw new IOException("No se pudo leer " + item);
      }
      return PdfDocument.of(item, ("%PDF-1.7 " + item).getBytes(StandardCharsets.US_ASCII));
    }

    @Override
    public String write(String item, PdfDocument signed) {
      written.put(item, signed);
      return "salida/" + item;
    }
  }

  private static final PdfPreview PAGES =
      new PdfPreview() {
        @Override
        public List<PageSize> pageSizes(PdfDocument document) {
          int count = Character.digit(document.name().charAt(0), 10);
          return java.util.Collections.nCopies(count, LETTER);
        }

        @Override
        public PageImage renderPage(PdfDocument document, int page, double scale) {
          throw new UnsupportedOperationException();
        }
      };

  private final StampRenderer renderer =
      (stamp, values) -> {
        placements.add(stamp.placement());
        return new RenderedStamp(new byte[] {1}, stamp.placement(), 50);
      };

  private SignBatchUseCase useCase(MarkingSigner signer) {
    return new SignBatchUseCase(new SignDocumentUseCase(signer, VALIDATOR, renderer, CLOCK), PAGES);
  }

  private static BatchSettings settings(boolean visible) {
    StampTemplate template =
        new StampTemplate(
            "t", 200, 50, List.of(new StampElement.Rule(new StampBox(0, 0, 200, 2), "#000000")));
    return new BatchSettings(
        signingKey(),
        Optional.of("Aprobado"),
        Optional.empty(),
        visible ? Optional.of(template) : Optional.empty(),
        new RelativeStampPosition(1, true, 1, 1, 200),
        Optional.empty());
  }

  @Test
  void signsEveryDocumentWithTheStampOnTheLastPage() {
    MemoryDocuments documents = new MemoryDocuments();
    List<String> progress = new ArrayList<>();

    List<BatchItemResult> results =
        useCase(new MarkingSigner())
            .signAll(
                List.of("1p.pdf", "3p.pdf"),
                documents,
                settings(true),
                token,
                (done, total, result) -> progress.add(done + "/" + total + " " + result.name()),
                () -> false);

    assertThat(results).allMatch(BatchItemResult::isSigned);
    assertThat(results)
        .extracting(r -> r.output().orElseThrow())
        .containsExactly("salida/1p.pdf", "salida/3p.pdf");
    assertThat(documents.written).containsOnlyKeys("1p.pdf", "3p.pdf");
    assertThat(placements).extracting(StampPlacement::page).containsExactly(1, 3);
    assertThat(placements.getFirst().x()).isEqualTo(412);
    assertThat(progress).containsExactly("1/2 1p.pdf", "2/2 3p.pdf");
  }

  @Test
  void continuesAfterAFailedDocumentAndReportsWhy() {
    MarkingSigner signer = new MarkingSigner();
    signer.failures.put("2p.pdf", new SigningException("Sin sello de tiempo"));
    MemoryDocuments documents = new MemoryDocuments();
    documents.unreadable.add("4p.pdf");

    List<BatchItemResult> results =
        useCase(signer)
            .signAll(
                List.of("1p.pdf", "2p.pdf", "4p.pdf", "3p.pdf"),
                documents,
                settings(false),
                token,
                (done, total, result) -> {},
                () -> false);

    assertThat(results)
        .extracting(BatchItemResult::isSigned)
        .containsExactly(true, false, false, true);
    assertThat(results.get(1).error()).contains("Sin sello de tiempo");
    assertThat(results.get(2).error()).contains("No se pudo leer 4p.pdf");
    assertThat(placements).isEmpty();
  }

  @Test
  void aMissingPageFailsOnlyThatDocument() {
    BatchSettings onThirdPage =
        new BatchSettings(
            signingKey(),
            Optional.empty(),
            Optional.empty(),
            settings(true).template(),
            new RelativeStampPosition(3, false, 0, 0, 200),
            Optional.empty());

    List<BatchItemResult> results =
        useCase(new MarkingSigner())
            .signAll(
                List.of("1p.pdf", "3p.pdf"),
                new MemoryDocuments(),
                onThirdPage,
                token,
                (done, total, result) -> {},
                () -> false);

    assertThat(results.getFirst().error())
        .hasValueSatisfying(error -> assertThat(error).contains("no existe la página 3"));
    assertThat(results.get(1).isSigned()).isTrue();
  }

  @Test
  void aCardErrorStopsTheBatchToProtectThePin() {
    MarkingSigner signer = new MarkingSigner();
    signer.failures.put(
        "2p.pdf", new TokenException("La tarjeta no pudo firmar.", new IllegalStateException()));
    MemoryDocuments documents = new MemoryDocuments();

    List<BatchItemResult> results =
        useCase(signer)
            .signAll(
                List.of("1p.pdf", "2p.pdf", "3p.pdf", "4p.pdf"),
                documents,
                settings(false),
                token,
                (done, total, result) -> {},
                () -> false);

    assertThat(results)
        .extracting(BatchItemResult::isSigned)
        .containsExactly(true, false, false, false);
    assertThat(results.get(1).error()).contains("La tarjeta no pudo firmar.");
    assertThat(results.get(2).error())
        .hasValueSatisfying(error -> assertThat(error).contains("el lote se detuvo"));
    assertThat(documents.written).containsOnlyKeys("1p.pdf");
    assertThat(results)
        .extracting(BatchItemResult::cardProblem)
        .containsExactly(false, true, true, true);
  }

  @Test
  void cancellingStopsBeforeTheNextDocument() {
    MemoryDocuments documents = new MemoryDocuments();
    List<BatchItemResult> results =
        useCase(new MarkingSigner())
            .signAll(
                List.of("1p.pdf", "2p.pdf", "3p.pdf"),
                documents,
                settings(false),
                token,
                (done, total, result) -> {},
                () -> documents.written.size() >= 1);

    assertThat(results).hasSize(1);
    assertThat(documents.written).containsOnlyKeys("1p.pdf");
  }

  @Test
  void rejectsEmptyOrHugeBatches() {
    SignBatchUseCase useCase = useCase(new MarkingSigner());
    MemoryDocuments documents = new MemoryDocuments();

    assertThatThrownBy(() ->
            useCase.signAll(
                List.of(), documents, settings(false), token, (d, t, r) -> {}, () -> false))
        .isInstanceOf(IllegalArgumentException.class);
    List<String> huge = java.util.Collections.nCopies(SignBatchUseCase.MAX_DOCUMENTS + 1, "1p.pdf");
    assertThatThrownBy(() ->
            useCase.signAll(huge, documents, settings(false), token, (d, t, r) -> {}, () -> false))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void batchItemResultIsEitherSignedOrFailed() {
    assertThatThrownBy(() -> new BatchItemResult("a", Optional.of("x"), Optional.of("y")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new BatchItemResult("a", Optional.empty(), Optional.empty()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
