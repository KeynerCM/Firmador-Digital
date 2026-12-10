package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class StampModelTest {

  static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
  static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};

  static StampTemplate template() {
    return new StampTemplate(
        "Vicepresidencia",
        240,
        120,
        List.of(
            new StampElement.Image(new StampBox(0, 0, 100, 120), PNG),
            new StampElement.Rule(new StampBox(110, 10, 2, 100), "#1F4E79"),
            new StampElement.Text(
                new StampBox(120, 60, 120, 20), "{nombre}", 10, true, "#222222")));
  }

  @Test
  void boxesValidateTheirMeasures() {
    assertThat(new StampBox(10, 10, 50, 20).fitsWithin(60, 30)).isTrue();
    assertThat(new StampBox(10, 10, 50, 21).fitsWithin(60, 30)).isFalse();
    assertThatThrownBy(() -> new StampBox(-1, 0, 1, 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new StampBox(0, 0, 0, 1)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new StampBox(Double.NaN, 0, 1, 1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void textValidatesSizeColourAndLength() {
    StampBox box = new StampBox(0, 0, 10, 10);
    assertThatThrownBy(() -> new StampElement.Text(box, " ", 10, false, "#000000"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new StampElement.Text(box, "x", 0, false, "#000000"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new StampElement.Text(box, "x", 73, false, "#000000"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new StampElement.Text(box, "x", 10, false, "red"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new StampElement.Rule(box, "#12345"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void imagesAcceptOnlyPngOrJpegAndAreImmutable() {
    StampBox box = new StampBox(0, 0, 10, 10);
    byte[] input = PNG.clone();
    StampElement.Image image = new StampElement.Image(box, input);
    input[1] = 'X';

    assertThat(image.content()).isEqualTo(PNG);
    assertThat(new StampElement.Image(box, JPEG).content()).isEqualTo(JPEG);
    assertThat(image)
        .isEqualTo(new StampElement.Image(box, PNG))
        .hasSameHashCodeAs(new StampElement.Image(box, PNG));
    assertThat(image.toString()).contains(PNG.length + " bytes");
    assertThatThrownBy(() -> new StampElement.Image(box, new byte[] {1, 2, 3, 4}))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("PNG o JPEG");
    assertThatThrownBy(() -> new StampElement.Image(box, new byte[0]))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void templateRejectsElementsOutsideTheStamp() {
    StampElement outside = new StampElement.Rule(new StampBox(200, 0, 50, 10), "#000000");

    assertThatThrownBy(() -> new StampTemplate("X", 100, 50, List.of(outside)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("se sale");
    assertThatThrownBy(() -> new StampTemplate("X", 100, 50, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new StampTemplate(" ", 100, 50, template().elements()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new StampTemplate("X", 601, 50, template().elements()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void placementDerivesHeightFromTheTemplateProportion() {
    StampPlacement placement = new StampPlacement(1, 300, 600, 180);

    assertThat(template().aspectRatio()).isEqualTo(2.0);
    assertThat(placement.heightFor(template())).isEqualTo(90.0);
    assertThatThrownBy(() -> new StampPlacement(0, 0, 0, 10))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new StampPlacement(1, -1, 0, 10))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new StampPlacement(1, 0, 0, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void visibleStampValidatesThePosition() {
    StampPlacement placement = new StampPlacement(1, 0, 0, 100);

    assertThat(new VisibleStamp(template(), placement, Optional.of("Presidencia")).position())
        .contains("Presidencia");
    assertThatThrownBy(() -> new VisibleStamp(template(), placement, Optional.of(" ")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void renderedStampIsImmutable() {
    StampPlacement placement = new StampPlacement(2, 10, 20, 100);
    byte[] png = PNG.clone();
    RenderedStamp stamp = new RenderedStamp(png, placement, 50);
    png[0] = 0;

    assertThat(stamp.png()).isEqualTo(PNG);
    assertThat(stamp.placement()).isEqualTo(placement);
    assertThat(stamp.height()).isEqualTo(50);
    assertThat(stamp)
        .isEqualTo(new RenderedStamp(PNG, placement, 50))
        .hasSameHashCodeAs(new RenderedStamp(PNG, placement, 50));
    assertThat(stamp.toString()).contains(PNG.length + " bytes");
    assertThatThrownBy(() -> new RenderedStamp(new byte[0], placement, 50))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new RenderedStamp(PNG, placement, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
