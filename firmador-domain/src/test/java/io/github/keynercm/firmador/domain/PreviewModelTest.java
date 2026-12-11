package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PreviewModelTest {

  @Test
  void pageSizeMustBePositive() {
    assertThat(new PageSize(612, 792).width()).isEqualTo(612);
    assertThatThrownBy(() -> new PageSize(0, 792)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PageSize(612, Double.POSITIVE_INFINITY))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void pageImageIsImmutable() {
    byte[] png = {1, 2, 3};
    PageImage image = new PageImage(png, 10, 20);
    png[0] = 9;

    assertThat(image.png()).containsExactly(1, 2, 3);
    assertThat(image.widthPixels()).isEqualTo(10);
    assertThat(image.heightPixels()).isEqualTo(20);
    assertThat(image)
        .isEqualTo(new PageImage(new byte[] {1, 2, 3}, 10, 20))
        .hasSameHashCodeAs(new PageImage(new byte[] {1, 2, 3}, 10, 20));
    assertThat(image.toString()).contains("10x20");
    assertThatThrownBy(() -> new PageImage(new byte[0], 1, 1))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
