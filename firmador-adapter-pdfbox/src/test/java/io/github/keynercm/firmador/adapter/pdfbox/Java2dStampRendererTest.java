package io.github.keynercm.firmador.adapter.pdfbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.StampBox;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.domain.VisibleStamp;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class Java2dStampRendererTest {

  private static final Java2dStampRenderer RENDERER = new Java2dStampRenderer();
  private static final StampValues VALUES =
      new StampValues(
          "María José Zamora Vargas",
          Optional.of("1-0234-0567"),
          ZonedDateTime.of(2026, 12, 10, 8, 5, 0, 0, ZoneId.of("America/Costa_Rica")),
          Optional.of("PRESIDENCIA"),
          Optional.empty(),
          Optional.empty());

  /** Sello con la estructura del documento de FEITEC: logo, barra, firma y textos. */
  static StampTemplate feitecLikeTemplate() throws IOException {
    return new StampTemplate(
        "Presidencia",
        240,
        110,
        List.of(
            new StampElement.Image(new StampBox(4, 30, 90, 50), logo()),
            new StampElement.Rule(new StampBox(100, 5, 1.5, 100), "#2E75B6"),
            new StampElement.Text(
                new StampBox(108, 52, 130, 10), "firmado digitalmente", 6, false, "#555555"),
            new StampElement.Text(new StampBox(108, 64, 130, 14), "{nombre}", 8.5, true, "#333333"),
            new StampElement.Text(new StampBox(108, 78, 130, 10), "{cargo}", 6.5, false, "#333333"),
            new StampElement.Text(
                new StampBox(108, 90, 130, 10),
                "Cédula {cedula} · {fecha}",
                5.5,
                false,
                "#777777")));
  }

  /** Logo sintético: dos bloques de color con transparencia alrededor. */
  static byte[] logo() throws IOException {
    BufferedImage image = new BufferedImage(180, 100, BufferedImage.TYPE_INT_ARGB);
    Graphics2D graphics = image.createGraphics();
    graphics.setColor(new Color(0x2E75B6));
    graphics.fillRoundRect(10, 10, 70, 80, 20, 20);
    graphics.setColor(new Color(0x8DC63F));
    graphics.fillRoundRect(100, 10, 70, 80, 20, 20);
    graphics.dispose();
    return png(image);
  }

  private static byte[] png(BufferedImage image) throws IOException {
    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      ImageIO.write(image, "png", out);
      return out.toByteArray();
    }
  }

  private static BufferedImage read(byte[] png) throws IOException {
    return ImageIO.read(new ByteArrayInputStream(png));
  }

  @Test
  void rendersAtThreeHundredDpiAndKeepsThePlacement() throws IOException {
    StampPlacement placement = new StampPlacement(1, 300, 650, 180);

    RenderedStamp stamp =
        RENDERER.render(
            new VisibleStamp(feitecLikeTemplate(), placement, Optional.empty()), VALUES);
    BufferedImage image = read(stamp.png());

    assertThat(image.getWidth()).isEqualTo(1000);
    assertThat(image.getHeight()).isEqualTo(459);
    assertThat(stamp.placement()).isEqualTo(placement);
    assertThat(stamp.height()).isEqualTo(180 / (240.0 / 110));
  }

  @Test
  void matchesTheGoldenImage() throws IOException {
    VisibleStamp stamp =
        new VisibleStamp(feitecLikeTemplate(), new StampPlacement(1, 0, 0, 240), Optional.empty());
    BufferedImage actual = read(RENDERER.render(stamp, VALUES).png());
    Path actualDirectory = Files.createDirectories(Path.of("build", "golden-actual"));
    Path actualFile = actualDirectory.resolve("sello-feitec.png");
    ImageIO.write(actual, "png", actualFile.toFile());

    BufferedImage expected;
    try (InputStream in = getClass().getResourceAsStream("golden/sello-feitec.png")) {
      assertThat(in)
          .as("Falta la imagen de referencia; revise y copie %s", actualFile.toAbsolutePath())
          .isNotNull();
      expected = ImageIO.read(in);
    }

    assertThat(actual.getWidth()).isEqualTo(expected.getWidth());
    assertThat(actual.getHeight()).isEqualTo(expected.getHeight());
    assertThat(GoldenImages.differentPixelRatio(expected, actual))
        .as(
            "Proporción de píxeles distintos; la imagen obtenida está en %s",
            actualFile.toAbsolutePath())
        .isLessThanOrEqualTo(GoldenImages.MAX_DIFFERENT_PIXEL_RATIO);
  }

  @Test
  void longTextNeverLeavesItsBox() throws IOException {
    StampBox box = new StampBox(10, 10, 60, 20);
    StampTemplate template =
        new StampTemplate(
            "Largo", 100, 40, List.of(new StampElement.Text(box, "{nombre}", 12, true, "#000000")));
    StampValues longName =
        new StampValues(
            "Nombre Extraordinariamente Largo Para Una Caja Pequeña",
            Optional.empty(),
            VALUES.signingTime(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty());

    BufferedImage image =
        read(
            RENDERER
                .render(
                    new VisibleStamp(template, new StampPlacement(1, 0, 0, 100), Optional.empty()),
                    longName)
                .png());

    int rightEdge = (int) Math.ceil((box.x() + box.width()) * Java2dStampRenderer.DPI / 72.0);
    for (int x = rightEdge + 2; x < image.getWidth(); x++) {
      for (int y = 0; y < image.getHeight(); y++) {
        assertThat(image.getRGB(x, y) >>> 24).as("píxel (%d, %d) fuera de la caja", x, y).isZero();
      }
    }
  }

  @Test
  void rejectsImagesThatAreTooLargeBeforeDecodingThem() throws IOException {
    byte[] huge =
        png(
            new BufferedImage(
                Java2dStampRenderer.MAX_IMAGE_DIMENSION + 1, 1, BufferedImage.TYPE_INT_RGB));

    assertThatThrownBy(() -> Java2dStampRenderer.decode(huge))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("demasiado grande");
  }

  @Test
  void shorteningTextNeverSplitsACharacterOutsideTheBasicPlane() {
    // Auditoría v2 (SEC-M6): el recorte por char podía dejar media pareja sustituta.
    java.awt.Graphics2D graphics =
        new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
    try {
      java.awt.FontMetrics metrics = graphics.getFontMetrics(new java.awt.Font("Dialog", 0, 40));
      String text = "Firma 𝐀𝐁𝐂𝐃𝐄𝐅𝐆𝐇𝐈𝐉 de prueba";
      for (double width = 10; width < metrics.stringWidth(text); width += 7) {
        String fitted = Java2dStampRenderer.truncate(metrics, text, width);
        assertThat(fitted.codePoints().noneMatch(point -> point >= 0xD800 && point <= 0xDFFF))
            .as("ancho %s: %s", width, fitted)
            .isTrue();
      }
    } finally {
      graphics.dispose();
    }
  }

  @Test
  void rejectsBytesThatAreNotAnImage() {
    byte[] fake = {(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 0};

    assertThatThrownBy(() -> Java2dStampRenderer.decode(fake)).isInstanceOf(SigningException.class);
  }

  @Test
  void anAlmostZeroSizeNeverCreatesAnEmptyImage() {
    // SEC-M4: 1e-11 puntos daban 0 píxeles y BufferedImage fallaba.
    assertThat(Java2dStampRenderer.pixels(1e-11)).isEqualTo(1);
    assertThat(Java2dStampRenderer.pixels(240)).isEqualTo(1000);
  }

  @Test
  void textDirectionAndControlCharactersAreNotDrawn() {
    assertThat(Java2dStampRenderer.printable("ANA\u202EZEREP\u0000\u2028")).isEqualTo("ANAZEREP");
  }

  @Test
  void imagesThatAreNotPngOrJpegAreRejected() throws IOException {
    java.awt.image.BufferedImage image =
        new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_RGB);
    java.io.ByteArrayOutputStream bmp = new java.io.ByteArrayOutputStream();
    javax.imageio.ImageIO.write(image, "bmp", bmp);

    assertThatThrownBy(() -> Java2dStampRenderer.decode(bmp.toByteArray()))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("formato");
  }
}
