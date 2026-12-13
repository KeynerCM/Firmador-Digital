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
    assertThat(dir.resolve("plantillas").resolve("vicepresidencia-de-limon.json")).exists();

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
        .isEqualTo("nandu-el-unico.json");
    assertThat(templates.fileFor("¿?").getFileName().toString()).isEqualTo("plantilla.json");
    assertThat(templates.fileFor("../../secreto").getParent()).isEqualTo(dir);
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
