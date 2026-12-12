package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.viewmodel.TemplateEditorViewModel.ElementModel;
import io.github.keynercm.firmador.ui.viewmodel.TemplateEditorViewModel.Kind;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class TemplateEditorViewModelTest {

  private final FakeUi fake = new FakeUi();
  private final TemplateEditorViewModel editor =
      new TemplateEditorViewModel(fake.services(), UiExecutor.direct());

  @Test
  void startsFromTheDefaultTemplateWithANewName() {
    assertThat(editor.nameProperty().get()).isEqualTo("Mi sello");
    assertThat(editor.elements()).hasSize(1);
    assertThat(editor.dirtyProperty().get()).isFalse();
    assertThat(editor.canSaveBinding().get()).isTrue();
  }

  @Test
  void buildsATemplateWithTextImageAndRule() {
    editor.nameProperty().set("Presidencia");
    editor.addText();
    editor.selectedProperty().get().textProperty().set("{cargo} · {fecha}");
    editor.addRule();
    editor.addImage(Path.of("logo.png"));

    StampTemplate template = editor.toTemplate();

    assertThat(template.name()).isEqualTo("Presidencia");
    assertThat(template.elements())
        .hasSize(4)
        .hasAtLeastOneElementOfType(StampElement.Image.class)
        .hasAtLeastOneElementOfType(StampElement.Rule.class);
    assertThat(editor.dirtyProperty().get()).isTrue();
  }

  @Test
  void savesRenamesAndDeletes() {
    editor.nameProperty().set("Uno");
    editor.save();
    assertThat(fake.savedTemplates).containsOnlyKeys("Uno");
    assertThat(editor.saved()).extracting(StampTemplate::name).containsExactly("Uno");
    assertThat(editor.dirtyProperty().get()).isFalse();

    editor.nameProperty().set("Dos");
    editor.save();
    assertThat(fake.savedTemplates).containsOnlyKeys("Dos");

    editor.delete(editor.saved().getFirst());
    assertThat(fake.savedTemplates).isEmpty();
    assertThat(editor.saved()).isEmpty();
  }

  @Test
  void duplicatesWithAFreeName() {
    editor.nameProperty().set("Base");
    editor.save();

    editor.duplicate(editor.saved().getFirst());

    assertThat(editor.nameProperty().get()).isEqualTo("Base (copia)");
    editor.save();
    assertThat(fake.savedTemplates).containsOnlyKeys("Base", "Base (copia)");
  }

  @Test
  void invalidValuesAreReportedInsteadOfSaved() {
    editor.addText();
    editor.selectedProperty().get().textProperty().set("{desconocida}");

    editor.save();

    assertThat(fake.savedTemplates).isEmpty();
    assertThat(editor.statusProperty().get().kind()).isEqualTo(Status.Kind.ERROR);
    assertThat(editor.validationProblem()).isPresent();
  }

  @Test
  void elementsStayInsideTheStamp() {
    editor.addText();
    ElementModel text = editor.selectedProperty().get();

    editor.moveElement(text, 500, -20);
    assertThat(text.xProperty().get() + text.widthProperty().get())
        .isLessThanOrEqualTo(editor.widthProperty().get());
    assertThat(text.yProperty().get()).isZero();

    editor.resizeElement(text, 1000, 1000);
    assertThat(text.xProperty().get() + text.widthProperty().get())
        .isLessThanOrEqualTo(editor.widthProperty().get() + 1e-9);
    assertThat(editor.toTemplate().elements()).hasSize(2);
  }

  @Test
  void removesAndDuplicatesElements() {
    editor.addRule();
    editor.duplicateSelected();
    assertThat(editor.elements()).extracting(ElementModel::kind).endsWith(Kind.RULE, Kind.RULE);

    editor.removeSelected();
    editor.removeSelected();

    assertThat(editor.elements()).hasSize(1);
  }

  @Test
  void importsAndExports() {
    editor.importFrom(Path.of("compartida.json"));
    assertThat(editor.nameProperty().get()).isEqualTo("Cargada");
    assertThat(fake.savedTemplates).containsKey("Cargada");

    editor.exportTo(Path.of("salida.json"));
    assertThat(fake.exportedTemplates).containsKey(Path.of("salida.json"));
  }

  @Test
  void rendersAPreviewWithSampleValues() {
    assertThat(editor.renderPreview()).isPresent();
    assertThat(fake.renderedValues.getLast().holderName()).isEqualTo("Nombre del firmante");
  }
}
