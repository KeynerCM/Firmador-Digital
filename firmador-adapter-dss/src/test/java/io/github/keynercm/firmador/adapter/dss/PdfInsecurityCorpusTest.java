package io.github.keynercm.firmador.adapter.dss;

import static io.github.keynercm.firmador.adapter.dss.PdfAttacks.BENIGN;
import static io.github.keynercm.firmador.adapter.dss.PdfAttacks.MALICIOUS;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.adapter.dss.testing.TestPki;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Corpus de ataques a firmas PDF de pdf-insecurity.org (T9, {@code docs/seguridad.md}).
 *
 * <p>Cada prueba parte de un documento firmado en PAdES-BASELINE-LTA, aplica un ataque y comprueba
 * dos cosas: que el ataque surte efecto (el archivo muestra {@value PdfAttacks#MALICIOUS} o deja de
 * tener una firma íntegra) y que el validador no lo presenta como una firma válida sin advertencia.
 * El contrato es: o ninguna firma pasa, o la firma pasa con un cambio posterior sospechoso, que la
 * interfaz muestra como «Atención» en la tarjeta.
 */
class PdfInsecurityCorpusTest {

  private static TestPki pki;
  private static byte[] contract;
  private static byte[] withHiddenAmount;
  private static byte[] withAmountField;
  private static byte[] withShadowPages;

  @BeforeAll
  static void signTheVictims() {
    pki = TestPki.create();
    contract = sign(PdfAttacks.contract());
    withHiddenAmount = sign(PdfAttacks.contractWithHiddenAmount());
    withAmountField = sign(PdfAttacks.contractWithAmountField());
    withShadowPages = sign(PdfAttacks.contractWithShadowPages());
  }

  @Test
  void theVictimsAreCleanLongTermSignaturesBeforeTheAttack() {
    for (byte[] victim :
        new byte[][] {contract, withHiddenAmount, withAmountField, withShadowPages}) {
      SignatureCheck check = validate(victim).signatures().getFirst();

      assertThat(check.isValidLongTerm()).isTrue();
      assertThat(details(check).laterChanges()).isEmpty();
    }
    assertThat(visibleText(contract)).contains(BENIGN).doesNotContain(MALICIOUS);
  }

  // --- Universal Signature Forgery (USF) -------------------------------------------------------

  @Test
  void usfASignatureValueOfZerosIsNotASignature() {
    ValidationReport report = validate(PdfAttacks.usfZeroedContents(contract));

    assertThat(report.signatures()).noneMatch(PdfInsecurityCorpusTest::passes);
  }

  @Test
  void usfASignatureWithoutByteRangeIsNotASignature() {
    ValidationReport report = validate(PdfAttacks.usfMissingByteRange(contract));

    assertThat(report.signatures()).noneMatch(PdfInsecurityCorpusTest::passes);
  }

  @Test
  void usfAnEmptyByteRangeFails() {
    ValidationReport report = validate(PdfAttacks.usfEmptyByteRange(contract));

    assertThat(report.signatures())
        .singleElement()
        .satisfies(check -> {
          assertThat(check.indication()).isEqualTo(Indication.TOTAL_FAILED);
          assertThat(details(check).signedDataIntact()).isFalse();
        });
  }

  // --- Incremental Saving Attack (ISA) ---------------------------------------------------------

  @Test
  void isaAnIncrementalUpdateThatRewritesThePageIsWarned() {
    byte[] attacked = PdfAttacks.isaReplacedContent(contract);

    assertThat(visibleText(attacked)).contains(MALICIOUS);
    assertWarned(attacked, LaterChange.UNDEFINED, LaterChange.VISUAL_DIFFERENCE);
  }

  @Test
  void isaObjectsAppendedWithoutCrossReferenceAreWarned() {
    byte[] attacked = PdfAttacks.isaWithoutXref(contract);

    // PDFBox (la vista previa) y DSS siguen el último startxref y no ven el objeto agregado, pero
    // un lector que reconstruye el archivo sí: el archivo lo trae al final.
    assertThat(visibleText(attacked)).contains(BENIGN).doesNotContain(MALICIOUS);
    assertThat(new String(attacked, StandardCharsets.ISO_8859_1)).endsWith("endobj\n");
    assertWarned(attacked, LaterChange.TRAILING_DATA);
  }

  // --- Signature Wrapping Attack (SWA) ---------------------------------------------------------

  @Test
  void swaARevisionHiddenInsideTheSignatureGapIsWarned() {
    byte[] attacked = PdfAttacks.swaWrappedRevision(contract);

    assertThat(visibleText(attacked)).contains(MALICIOUS);
    assertWarned(attacked, LaterChange.UNDEFINED, LaterChange.VISUAL_DIFFERENCE);
  }

  // --- Shadow attacks --------------------------------------------------------------------------

  @Test
  void shadowHideRemovingTheCoverIsWarned() {
    byte[] attacked = PdfAttacks.shadowHide(withHiddenAmount);

    assertThat(visibleText(attacked)).contains(MALICIOUS).doesNotContain("100 colones");
    assertWarned(attacked, LaterChange.UNDEFINED, LaterChange.VISUAL_DIFFERENCE);
  }

  @Test
  void shadowReplaceFillingAFormFieldThatChangesThePageIsWarned() {
    byte[] attacked = PdfAttacks.shadowReplace(withAmountField);

    assertThat(fieldValue(attacked)).isEqualTo(MALICIOUS);
    // Llenar un formulario es un cambio permitido, pero aquí cambia lo que se ve.
    assertWarned(attacked, LaterChange.FORM_FILL, LaterChange.VISUAL_DIFFERENCE);
  }

  @Test
  void shadowReplaceIsWarnedAlsoInDocumentsLongerThanDssComparesByDefault() {
    int pages = DssSignatureValidator.DSS_VISUAL_COMPARISON_PAGES + 2;
    byte[] attacked = PdfAttacks.shadowReplace(sign(PdfAttacks.contractWithAmountField(pages)));

    assertThat(fieldValue(attacked)).isEqualTo(MALICIOUS);
    assertWarned(attacked, LaterChange.FORM_FILL, LaterChange.VISUAL_DIFFERENCE);
  }

  @Test
  void shadowHideAndReplaceSwappingThePageTreeIsWarned() {
    byte[] attacked = PdfAttacks.shadowHideAndReplace(withShadowPages);

    assertThat(visibleText(attacked)).contains(MALICIOUS).doesNotContain(BENIGN);
    assertWarned(attacked, LaterChange.UNDEFINED, LaterChange.VISUAL_DIFFERENCE);
  }

  // --- Evil Annotation Attack (EAA) ------------------------------------------------------------

  @Test
  void eaaAnAnnotationDrawnOverTheAmountIsWarned() {
    byte[] attacked = PdfAttacks.evilAnnotation(contract);

    assertThat(annotationTexts(attacked)).contains(MALICIOUS);
    // DSS deja las anotaciones nuevas fuera de su comparación visual: solo informa ANNOTATIONS.
    assertWarned(attacked, LaterChange.ANNOTATIONS);
  }

  // --- Cambios legítimos -----------------------------------------------------------------------

  @Test
  void aCommentAddedByAReviewerIsShownAsAnAnnotationChange() {
    SignatureCheck check = validate(PdfAttacks.stickyNote(contract)).signatures().getFirst();

    // Una nota no se distingue de una anotación maligna sin compararlas a ojo: se advierte igual.
    assertThat(check.isValidLongTerm()).isTrue();
    assertThat(details(check).laterChanges()).containsExactly(LaterChange.ANNOTATIONS);
  }

  @Test
  void aSecondSignatureIsNotSuspicious() {
    assertCosignedWithoutWarning(contract, Optional.empty());
  }

  @Test
  void aSecondSignatureOnALongDocumentIsNotSuspicious() {
    assertCosignedWithoutWarning(
        sign(
            PdfAttacks.contractWithAmountField(
                DssSignatureValidator.DSS_VISUAL_COMPARISON_PAGES + 2)),
        Optional.empty());
  }

  @Test
  void aVisibleSecondSignatureOverTheTextIsOnlyAnotherSignature() throws IOException {
    StampPlacement overTheAmount = new StampPlacement(1, 60, 80, 180);
    RenderedStamp stamp = new RenderedStamp(stampPng(), overTheAmount, overTheAmount.width() / 2);

    assertCosignedWithoutWarning(contract, Optional.of(stamp));
  }

  private static void assertCosignedWithoutWarning(byte[] signed, Optional<RenderedStamp> stamp) {
    TestPki secondSigner = TestPki.create();
    byte[] cosigned =
        new DssPadesSigner(secondSigner.trustServices())
            .sign(
                SignatureRequest.of(
                    PdfDocument.of("contrato.pdf", signed), secondSigner.signingKey()),
                stamp,
                secondSigner.token(),
                SignatureLevel.B_LTA)
            .content();

    ValidationReport report = validate(cosigned);

    assertThat(report.signatures()).hasSize(2);
    assertThat(report.signatures())
        .noneMatch(check -> details(check).hasSuspiciousChanges())
        .noneMatch(check -> details(check).laterChanges().contains(LaterChange.FORM_FILL))
        .anyMatch(check -> details(check).laterChanges().contains(LaterChange.OTHER_SIGNATURES));
  }

  // --- Utilidades ------------------------------------------------------------------------------

  private static byte[] stampPng() throws IOException {
    BufferedImage image = new BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    graphics.setColor(new Color(0x2E75B6));
    graphics.fillRect(0, 0, 400, 200);
    graphics.dispose();
    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      ImageIO.write(image, "png", out);
      return out.toByteArray();
    }
  }

  private static byte[] sign(byte[] unsigned) {
    return new DssPadesSigner(pki.trustServices())
        .sign(
            SignatureRequest.of(PdfDocument.of("contrato.pdf", unsigned), pki.signingKey()),
            Optional.empty(),
            pki.token(),
            SignatureLevel.B_LTA)
        .content();
  }

  private static ValidationReport validate(byte[] content) {
    return new DssSignatureValidator(pki.trustServices())
        .validate(PdfDocument.of("contrato.pdf", content));
  }

  private static SignatureDetails details(SignatureCheck check) {
    return check.details().orElseThrow();
  }

  /** Una firma «pasa» si es válida y no trae ningún cambio posterior sospechoso. */
  private static boolean passes(SignatureCheck check) {
    return check.indication() == Indication.TOTAL_PASSED
        && !check.details().map(SignatureDetails::hasSuspiciousChanges).orElse(false);
  }

  private static void assertWarned(byte[] attacked, LaterChange... expected) {
    ValidationReport report = validate(attacked);

    assertThat(report.signatures()).isNotEmpty().noneMatch(PdfInsecurityCorpusTest::passes);
    assertThat(report.signatures())
        .allSatisfy(check -> assertThat(details(check).laterChanges()).contains(expected));
  }

  private static String visibleText(byte[] content) {
    try (PDDocument document = Loader.loadPDF(content)) {
      return new PDFTextStripper().getText(document);
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  private static String fieldValue(byte[] content) {
    try (PDDocument document = Loader.loadPDF(content)) {
      return document.getDocumentCatalog().getAcroForm().getField("monto").getValueAsString();
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  private static java.util.List<String> annotationTexts(byte[] content) {
    try (PDDocument document = Loader.loadPDF(content)) {
      return document.getPage(0).getAnnotations().stream()
          .map(PDAnnotation::getContents)
          .filter(text -> text != null)
          .toList();
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }
}
