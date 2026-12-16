package io.github.keynercm.firmador.adapter.pdfbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.ActiveContent;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SigningException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentNameDictionary;
import org.apache.pdfbox.pdmodel.PDEmbeddedFilesNameTreeNode;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;
import org.apache.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionJavaScript;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionLaunch;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.junit.jupiter.api.Test;

class PdfBoxContentInspectorTest {

  private static final PdfBoxContentInspector INSPECTOR = new PdfBoxContentInspector();

  private static PdfDocument pdf(Consumer<PDDocument> change) throws IOException {
    try (PDDocument document = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      document.addPage(new PDPage());
      change.accept(document);
      document.save(out);
      return PdfDocument.of("prueba.pdf", out.toByteArray());
    }
  }

  @Test
  void aPlainDocumentHasNoActiveContent() throws IOException {
    assertThat(INSPECTOR.inspect(pdf(document -> {}))).isEmpty();
  }

  @Test
  void findsJavaScriptThatRunsOnOpen() throws IOException {
    PdfDocument document =
        pdf(d -> d.getDocumentCatalog().setOpenAction(new PDActionJavaScript("app.alert(1)")));

    assertThat(INSPECTOR.inspect(document)).containsExactly(ActiveContent.JAVASCRIPT);
  }

  @Test
  void findsLaunchActionsInLinksAndChainedActions() throws IOException {
    PdfDocument document =
        pdf(d -> {
          PDActionJavaScript first = new PDActionJavaScript("1");
          PDActionLaunch launch = new PDActionLaunch();
          launch.getCOSObject().setString(COSName.F, "calc.exe");
          first.getCOSObject().setItem(COSName.NEXT, launch);
          PDAnnotationLink link = new PDAnnotationLink();
          link.setAction(first);
          try {
            d.getPage(0).getAnnotations().add(link);
          } catch (IOException e) {
            throw new IllegalStateException(e);
          }
        });

    assertThat(INSPECTOR.inspect(document))
        .containsExactlyInAnyOrder(ActiveContent.JAVASCRIPT, ActiveContent.LAUNCH_ACTIONS);
  }

  @Test
  void findsEmbeddedFilesAndXfaForms() throws IOException {
    PdfDocument document =
        pdf(d -> {
          try {
            PDEmbeddedFile file =
                new PDEmbeddedFile(
                    d, new java.io.ByteArrayInputStream("hola".getBytes(StandardCharsets.UTF_8)));
            PDComplexFileSpecification spec = new PDComplexFileSpecification();
            spec.setFile("adjunto.txt");
            spec.setEmbeddedFile(file);
            PDEmbeddedFilesNameTreeNode tree = new PDEmbeddedFilesNameTreeNode();
            tree.setNames(Map.of("adjunto.txt", spec));
            PDDocumentNameDictionary names = new PDDocumentNameDictionary(d.getDocumentCatalog());
            names.setEmbeddedFiles(tree);
            d.getDocumentCatalog().setNames(names);
          } catch (IOException e) {
            throw new IllegalStateException(e);
          }
          PDAcroForm form = new PDAcroForm(d);
          form.getCOSObject().setItem(COSName.getPDFName("XFA"), new COSDictionary());
          d.getDocumentCatalog().setAcroForm(form);
        });

    assertThat(INSPECTOR.inspect(document))
        .containsExactlyInAnyOrder(ActiveContent.EMBEDDED_FILES, ActiveContent.XFA_FORMS);
  }

  @Test
  void aCyclicActionChainDoesNotHang() throws IOException {
    PdfDocument document =
        pdf(d -> {
          PDActionJavaScript action = new PDActionJavaScript("1");
          action.getCOSObject().setItem(COSName.NEXT, action.getCOSObject());
          d.getDocumentCatalog().setOpenAction(action);
        });

    assertThat(INSPECTOR.inspect(document)).containsExactly(ActiveContent.JAVASCRIPT);
  }

  @Test
  void findsJavaScriptHiddenAfterTheFirstActionOfANextList() throws IOException {
    // SEC-C2: /Next puede ser una lista; antes solo se miraba su primer elemento.
    PdfDocument document =
        pdf(d -> {
          PDActionGoTo harmless = new PDActionGoTo();
          COSArray next = new COSArray();
          next.add(new PDActionGoTo().getCOSObject());
          next.add(new PDActionJavaScript("app.alert(1)").getCOSObject());
          harmless.getCOSObject().setItem(COSName.NEXT, next);
          d.getDocumentCatalog().setOpenAction(harmless);
        });

    assertThat(INSPECTOR.inspect(document)).containsExactly(ActiveContent.JAVASCRIPT);
  }

  @Test
  void findsActionsInFormFieldsAndBookmarks() throws IOException {
    PdfDocument fields =
        pdf(d -> {
          PDAcroForm form = new PDAcroForm(d);
          COSDictionary field = new COSDictionary();
          field.setName(COSName.FT, "Tx");
          COSDictionary actions = new COSDictionary();
          actions.setItem(COSName.K, new PDActionJavaScript("1").getCOSObject());
          field.setItem(COSName.AA, actions);
          COSArray list = new COSArray();
          list.add(field);
          form.getCOSObject().setItem(COSName.FIELDS, list);
          d.getDocumentCatalog().setAcroForm(form);
        });
    PdfDocument bookmarks =
        pdf(d -> {
          PDDocumentOutline outline = new PDDocumentOutline();
          PDOutlineItem item = new PDOutlineItem();
          item.setTitle("Capítulo");
          PDActionLaunch launch = new PDActionLaunch();
          launch.getCOSObject().setString(COSName.F, "calc.exe");
          item.setAction(launch);
          outline.addLast(item);
          d.getDocumentCatalog().setDocumentOutline(outline);
        });

    assertThat(INSPECTOR.inspect(fields)).containsExactly(ActiveContent.JAVASCRIPT);
    assertThat(INSPECTOR.inspect(bookmarks)).containsExactly(ActiveContent.LAUNCH_ACTIONS);
  }

  @Test
  void findsExternalActionsMultimediaAndOptionalLayers() throws IOException {
    PdfDocument document =
        pdf(d -> {
          COSDictionary submit = new COSDictionary();
          submit.setName(COSName.S, "SubmitForm");
          d.getDocumentCatalog().getCOSObject().setItem(COSName.OPEN_ACTION, submit);
          COSDictionary media = new COSDictionary();
          media.setName(COSName.SUBTYPE, "RichMedia");
          COSArray annotations = new COSArray();
          annotations.add(media);
          d.getPage(0).getCOSObject().setItem(COSName.ANNOTS, annotations);
          d.getDocumentCatalog()
              .getCOSObject()
              .setItem(COSName.getPDFName("OCProperties"), new COSDictionary());
        });

    assertThat(INSPECTOR.inspect(document))
        .containsExactlyInAnyOrder(
            ActiveContent.EXTERNAL_ACTIONS,
            ActiveContent.MULTIMEDIA,
            ActiveContent.OPTIONAL_CONTENT);
  }

  @Test
  void aWalkThatReachesItsLimitSaysSoInsteadOfFindingNothing() {
    COSArray chain = new COSArray();
    for (int i = 0; i < 20; i++) {
      chain.add(new COSDictionary());
    }
    java.util.Set<ActiveContent> found = java.util.EnumSet.noneOf(ActiveContent.class);

    assertThat(PdfBoxContentInspector.walk(chain, found, 5)).isFalse();
    assertThat(PdfBoxContentInspector.walk(chain, found, 100)).isTrue();
  }

  @Test
  void plainLinksToWebsitesAreNotActiveContent() throws IOException {
    PdfDocument document =
        pdf(d -> {
          PDActionURI uri = new PDActionURI();
          uri.setURI("https://example.org");
          PDAnnotationLink link = new PDAnnotationLink();
          link.setAction(uri);
          try {
            d.getPage(0).getAnnotations().add(link);
          } catch (IOException e) {
            throw new IllegalStateException(e);
          }
        });

    assertThat(INSPECTOR.inspect(document)).isEmpty();
  }

  @Test
  void rejectsDocumentsThatAreNotReadable() {
    assertThatThrownBy(() ->
            INSPECTOR.inspect(
                PdfDocument.of("roto.pdf", "%PDF-1.7 roto".getBytes(StandardCharsets.US_ASCII))))
        .isInstanceOf(SigningException.class);
    assertThat(List.of(ActiveContent.values()))
        .allSatisfy(content -> assertThat(content.explanation()).isNotBlank());
  }
}
