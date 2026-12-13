package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.PageSize;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StampGuidesTest {

  private static final PageSize LETTER = new PageSize(612, 792);
  private static final double MARGIN = 36;
  private static final double WIDTH = 200;
  private static final double HEIGHT = 80;

  @ParameterizedTest(name = "x {0} → {1}, guía en {2}")
  @CsvSource({
    // El borde izquierdo al margen.
    "40, 36, 36",
    "31, 36, 36",
    // El centro del sello al centro de la hoja (306 − 100).
    "203, 206, 306",
    // El borde derecho al margen derecho (612 − 36 − 200).
    "372, 376, 576",
  })
  void snapsTheEdgesAndTheCenterAcrossThePage(double x, double snapped, double guide) {
    StampGuides guides = StampGuides.snap(LETTER, x, 300, WIDTH, HEIGHT, MARGIN, 6);

    assertThat(guides.x()).isEqualTo(snapped);
    assertThat(guides.vertical()).hasValue(guide);
  }

  @ParameterizedTest(name = "y {0} → {1}, guía en {2}")
  @CsvSource({"33, 36, 36", "352, 356, 396", "680, 676, 756"})
  void snapsTheEdgesAndTheMiddleDownThePage(double y, double snapped, double guide) {
    StampGuides guides = StampGuides.snap(LETTER, 300, y, WIDTH, HEIGHT, MARGIN, 6);

    assertThat(guides.y()).isEqualTo(snapped);
    assertThat(guides.horizontal()).hasValue(guide);
  }

  @Test
  void leavesTheStampWhereItIsFarFromEveryGuide() {
    StampGuides guides = StampGuides.snap(LETTER, 120, 250, WIDTH, HEIGHT, MARGIN, 6);

    assertThat(guides).isEqualTo(StampGuides.none(120, 250));
  }

  @Test
  void aZeroToleranceMovesTheStampFreely() {
    StampGuides guides = StampGuides.snap(LETTER, 38, 34, WIDTH, HEIGHT, MARGIN, 0);

    assertThat(guides.x()).isEqualTo(38);
    assertThat(guides.y()).isEqualTo(34);
    assertThat(guides.vertical()).isEmpty();
    assertThat(guides.horizontal()).isEmpty();
  }

  @Test
  void choosesTheClosestGuideWhenTwoAreNear() {
    // En una hoja angosta el margen y el centro quedan cerca: gana el más próximo.
    PageSize narrow = new PageSize(300, 400);
    StampGuides guides = StampGuides.snap(narrow, 45, 160, 200, HEIGHT, MARGIN, 10);

    assertThat(guides.x()).isEqualTo(50);
    assertThat(guides.vertical()).isEqualTo(OptionalDouble.of(150));
  }

  @Test
  void reportsTheGuidesOfAFinalPosition() {
    assertThat(StampGuides.at(LETTER, 36, 676, WIDTH, HEIGHT, MARGIN).vertical()).hasValue(36);
    assertThat(StampGuides.at(LETTER, 36, 676, WIDTH, HEIGHT, MARGIN).horizontal()).hasValue(756);
    assertThat(StampGuides.at(LETTER, 37, 600, WIDTH, HEIGHT, MARGIN).vertical()).isEmpty();
  }
}
