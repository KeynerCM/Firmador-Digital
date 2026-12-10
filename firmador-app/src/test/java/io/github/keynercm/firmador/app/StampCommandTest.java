package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.adapter.infra.StampTemplateJson;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StampCommandTest {

  @TempDir Path dir;

  private final StringWriter out = new StringWriter();
  private final StringWriter err = new StringWriter();

  private int run(String... args) {
    return FirmadorCli.run(args, new PrintWriter(out, true), new PrintWriter(err, true));
  }

  @Test
  void exampleWritesAValidTemplateAndNeverOverwrites() throws IOException {
    Path file = dir.resolve("mi-sello.json");

    assertThat(run("sello", "ejemplo", file.toString())).isZero();
    assertThat(StampTemplateJson.read(Files.readAllBytes(file)).name()).isEqualTo("Predeterminado");

    assertThat(run("sello", "ejemplo", file.toString())).isEqualTo(1);
    assertThat(err.toString()).contains("ya existe");
  }

  @Test
  void previewRendersTheTemplateAtThreeHundredDpi() throws IOException {
    Path png = dir.resolve("vista.png");

    assertThat(
            run("sello", "vista-previa", "predeterminado", png.toString(), "--cargo", "Tesorería"))
        .isZero();

    BufferedImage image = ImageIO.read(png.toFile());
    assertThat(image.getWidth()).isEqualTo(917);
    assertThat(image.getHeight()).isEqualTo(292);
  }

  @Test
  void previewReportsInvalidTemplates() throws IOException {
    Path bad = Files.writeString(dir.resolve("mala.json"), "{\"formato\":\"otro\"}");

    assertThat(run("sello", "vista-previa", bad.toString(), dir.resolve("x.png").toString()))
        .isEqualTo(1);
    assertThat(err.toString()).contains("no es una plantilla de sello").doesNotContain("\tat ");
  }

  @Test
  void signingWithAStampRequiresAPositionBeforeTouchingTheCard() throws IOException {
    Path pdf = Files.writeString(dir.resolve("doc.pdf"), "%PDF-1.7\n%%EOF\n");

    assertThat(run("firmar", pdf.toString(), "--sello", "predeterminado")).isEqualTo(1);
    assertThat(err.toString()).contains("--x y --y");
  }
}
