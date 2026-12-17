package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.adapter.infra.StampTemplateJson;
import io.github.keynercm.firmador.domain.StampTemplate;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DesktopTemplatesTest {

  @TempDir Path dir;

  private StampTemplate named(String name) {
    StampTemplate base = StampTemplateJson.defaultTemplate();
    return new StampTemplate(name, base.width(), base.height(), base.elements());
  }

  @Test
  void remembersTheLastTemplateUsedForSigning() throws IOException {
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(dir.resolve("plantillas"));
    assertThat(templates.lastUsed()).isEmpty();

    templates.rememberLastUsed("Vicepresidencia de Limón");

    assertThat(new DesktopAdapters.Templates(dir.resolve("plantillas")).lastUsed())
        .contains("Vicepresidencia de Limón");
    assertThat(templates.saved()).isEmpty();
  }

  @Test
  void ignoresADamagedRememberedName() throws IOException {
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(dir.resolve("plantillas"));
    Files.createDirectories(dir.resolve("plantillas"));
    Files.writeString(templates.lastUsedFile(), "Una\u0007Dos");
    assertThat(templates.lastUsed()).isEmpty();

    Files.writeString(templates.lastUsedFile(), "x".repeat(81));
    assertThat(templates.lastUsed()).isEmpty();
  }

  @Test
  void savesListsAndDeletesTemplatesInTheUserFolder() throws IOException {
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(dir.resolve("plantillas"));
    assertThat(templates.saved()).isEmpty();

    templates.save(named("Vicepresidencia de Limón"));
    templates.save(named("Acta"));

    assertThat(templates.saved())
        .extracting(StampTemplate::name)
        .containsExactly("Acta", "Vicepresidencia de Limón");
    assertThat(templates.fileFor("Vicepresidencia de Limón").getFileName().toString())
        .startsWith("vicepresidencia-de-limon-")
        .endsWith(".json");
    assertThat(templates.fileFor("Vicepresidencia de Limón")).exists();

    templates.delete("Acta");
    assertThat(templates.saved())
        .extracting(StampTemplate::name)
        .containsExactly("Vicepresidencia de Limón");
  }

  @Test
  void damagedFilesAreSkipped() throws IOException {
    Path folder = Files.createDirectories(dir.resolve("plantillas"));
    Files.writeString(folder.resolve("rota.json"), "{ no es json");
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(folder);
    templates.save(named("Buena"));

    assertThat(templates.saved()).extracting(StampTemplate::name).containsExactly("Buena");
  }

  @Test
  void fileNamesAreAsciiAndNeverEmpty() {
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(dir);

    assertThat(templates.fileFor("Ñandú Él / Ünico!").getFileName().toString())
        .matches("nandu-el-unico-[0-9a-f]{8}\\.json");
    assertThat(templates.fileFor("¿?").getFileName().toString())
        .matches("plantilla-[0-9a-f]{8}\\.json");
    assertThat(templates.fileFor("../../secreto").getParent()).isEqualTo(dir);
    assertThat(templates.fileFor("CON").getFileName().toString()).matches("con-[0-9a-f]{8}\\.json");
  }

  @Test
  void namesThatDifferOnlyInCaseOrSymbolsKeepTheirOwnFiles() throws IOException {
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(dir.resolve("plantillas"));

    templates.save(named("Acta"));
    templates.save(named("ACTA"));
    templates.save(named("Acta!"));

    assertThat(templates.saved())
        .extracting(StampTemplate::name)
        .containsExactlyInAnyOrder("Acta", "ACTA", "Acta!");
  }

  @Test
  void renamingToTheSameNameInCapitalsKeepsTheTemplate() throws IOException {
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(dir.resolve("plantillas"));
    templates.save(named("Acta"));

    // Lo que hace el editor al renombrar: guarda con el nombre nuevo y borra el anterior.
    templates.save(named("ACTA"));
    templates.delete("Acta");

    assertThat(templates.saved()).extracting(StampTemplate::name).containsExactly("ACTA");
  }

  @Test
  void aTemplateSavedWithTheOldFileNameIsReplacedAndCanBeRenamed() throws IOException {
    Path folder = Files.createDirectories(dir.resolve("plantillas"));
    Files.write(folder.resolve("acta.json"), StampTemplateJson.write(named("Acta")));
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(folder);

    templates.save(named("Acta"));
    assertThat(folder.resolve("acta.json")).doesNotExist();
    assertThat(templates.saved()).extracting(StampTemplate::name).containsExactly("Acta");

    Files.write(folder.resolve("acta.json"), StampTemplateJson.write(named("Acta")));
    templates.delete("Acta");
    assertThat(templates.saved()).isEmpty();
  }

  @Test
  void refusesASavedTemplateBeyondTheLimitInsteadOfHidingIt() throws IOException {
    Path folder = Files.createDirectories(dir.resolve("plantillas"));
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(folder);
    for (int i = 0; i < DesktopAdapters.Templates.MAX_SAVED; i++) {
      Files.write(folder.resolve("otra-" + i + ".json"), StampTemplateJson.write(named("X" + i)));
    }

    assertThatThrownBy(() -> templates.save(named("Una más")))
        .isInstanceOf(IOException.class)
        .hasMessageContaining("borre alguna");
  }

  @Test
  void renamingATemplateWorksWithTheMaximumSaved() throws IOException {
    // Auditoría v2 (V2-M4): renombrar guardaba la nueva antes de borrar la vieja y chocaba con el
    // máximo.
    Path folder = Files.createDirectories(dir.resolve("plantillas"));
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(folder);
    for (int i = 0; i < DesktopAdapters.Templates.MAX_SAVED; i++) {
      Files.write(folder.resolve("otra-" + i + ".json"), StampTemplateJson.write(named("X" + i)));
    }

    templates.replace("X7", named("Renombrada"));

    assertThat(templates.saved())
        .extracting(StampTemplate::name)
        .contains("Renombrada")
        .doesNotContain("X7")
        .hasSize(DesktopAdapters.Templates.MAX_SAVED);
  }

  @Test
  void damagedFilesDoNotCountTowardsTheMaximum() throws IOException {
    Path folder = Files.createDirectories(dir.resolve("plantillas"));
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(folder);
    for (int i = 0; i < DesktopAdapters.Templates.MAX_SAVED; i++) {
      Files.writeString(folder.resolve("danada-" + i + ".json"), "{");
    }

    templates.save(named("Nueva"));

    assertThat(templates.saved()).extracting(StampTemplate::name).containsExactly("Nueva");
  }

  @Test
  void exportsAndRejectsHugeImages() throws IOException {
    DesktopAdapters.Templates templates = new DesktopAdapters.Templates(dir);
    Path exported = dir.resolve("compartir.json");

    templates.export(named("Compartida"), exported);
    assertThat(templates.load(exported).name()).isEqualTo("Compartida");

    Path huge = dir.resolve("enorme.png");
    Files.write(huge, new byte[3 * 1024 * 1024]);
    assertThatThrownBy(() -> templates.readImage(huge)).isInstanceOf(IOException.class);
  }
}
