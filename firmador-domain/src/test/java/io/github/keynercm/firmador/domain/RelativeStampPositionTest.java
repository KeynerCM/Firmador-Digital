package io.github.keynercm.firmador.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;

class RelativeStampPositionTest {

  private static final PageSize LETTER = new PageSize(612, 792);
  private static final PageSize A4 = new PageSize(595, 842);
  private static final PageSize LANDSCAPE = new PageSize(842, 595);

  private static StampTemplate template() {
    return new StampTemplate(
        "t", 200, 50, List.of(new StampElement.Rule(new StampBox(0, 0, 200, 2), "#000000")));
  }

  @Test
  void bottomRightStaysBottomRightOnOtherPageSizes() {
    RelativeStampPosition position = new RelativeStampPosition(1, true, 1, 1, 200);

    StampPlacement onA4 = position.placementIn(List.of(LETTER, A4), template());

    assertThat(onA4.page()).isEqualTo(2);
    assertThat(onA4.x()).isCloseTo(395, within(0.001));
    assertThat(onA4.y()).isCloseTo(792, within(0.001));
    assertThat(onA4.width()).isEqualTo(200);
  }

  @Test
  void roundTripsAPlacementFromAReferenceDocument() {
    StampPlacement reference = new StampPlacement(3, 376, 706, 200);

    RelativeStampPosition position = RelativeStampPosition.from(reference, LETTER, 50, 3);
    StampPlacement same = position.placementIn(List.of(LETTER, LETTER, LETTER), template());

    assertThat(position.fromEnd()).isTrue();
    assertThat(position.describePage()).isEqualTo("última");
    assertThat(same.page()).isEqualTo(3);
    assertThat(same.x()).isCloseTo(376, within(0.001));
    assertThat(same.y()).isCloseTo(706, within(0.001));
  }

  @Test
  void pagesFromTheStartAreKept() {
    RelativeStampPosition position =
        RelativeStampPosition.from(new StampPlacement(1, 0, 0, 200), LETTER, 50, 4);

    assertThat(position.fromEnd()).isFalse();
    assertThat(position.placementIn(List.of(A4, A4, A4, A4, A4), template()).page()).isEqualTo(1);
    assertThat(position.describePage()).isEqualTo("1");
  }

  @Test
  void shrinksAStampThatDoesNotFit() {
    RelativeStampPosition position = new RelativeStampPosition(1, false, 0.5, 0.5, 600);

    StampPlacement placement = position.placementIn(List.of(new PageSize(300, 300)), template());

    assertThat(placement.width()).isEqualTo(300);
    assertThat(placement.x()).isZero();
    assertThat(placement.y()).isCloseTo((300 - 75) / 2.0, within(0.001));
  }

  @Test
  void landscapePagesKeepTheProportion() {
    StampPlacement placement =
        new RelativeStampPosition(1, false, 1, 0, 200).placementIn(List.of(LANDSCAPE), template());

    assertThat(placement.x()).isCloseTo(642, within(0.001));
    assertThat(placement.y()).isZero();
  }

  @Test
  void missingPagesAreReportedInSpanish() {
    RelativeStampPosition position = new RelativeStampPosition(3, false, 0, 0, 100);

    assertThatThrownBy(() -> position.placementIn(List.of(LETTER), template()))
        .isInstanceOf(SigningException.class)
        .hasMessage("El documento tiene 1 página; no existe la página 3.");
    assertThat(new RelativeStampPosition(2, true, 0, 0, 100).describePage()).isEqualTo("penúltima");
    assertThat(new RelativeStampPosition(4, true, 0, 0, 100).describePage())
        .isEqualTo("4 desde el final");
  }

  @Test
  void validatesItsValues() {
    assertThatThrownBy(() -> new RelativeStampPosition(0, false, 0, 0, 100))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new RelativeStampPosition(1, false, 1.5, 0, 100))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new RelativeStampPosition(1, false, 0, Double.NaN, 100))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new RelativeStampPosition(1, false, 0, 0, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void anchoredPositionsKeepTheMarginOnLetterPages() {
    StampPlacement bottomRight =
        RelativeStampPosition.anchored(RelativeStampPosition.Anchor.BOTTOM_RIGHT, 1, true, 200, 50)
            .placementIn(List.of(LETTER), template());
    StampPlacement topLeft =
        RelativeStampPosition.anchored(RelativeStampPosition.Anchor.TOP_LEFT, 1, false, 200, 50)
            .placementIn(List.of(LETTER), template());
    StampPlacement center =
        RelativeStampPosition.anchored(RelativeStampPosition.Anchor.CENTER, 1, false, 200, 50)
            .placementIn(List.of(LETTER), template());

    assertThat(bottomRight.x()).isCloseTo(612 - 200 - 36, within(1e-9));
    assertThat(bottomRight.y()).isCloseTo(792 - 50 - 36, within(1e-9));
    assertThat(topLeft.x()).isCloseTo(36, within(1e-9));
    assertThat(topLeft.y()).isCloseTo(36, within(1e-9));
    assertThat(center.x()).isCloseTo(206, within(1e-9));
  }

  @Test
  void anchoredPositionsHugTheEdgeWhenThereIsNoRoomForTheMargin() {
    RelativeStampPosition wide =
        RelativeStampPosition.anchored(RelativeStampPosition.Anchor.BOTTOM_LEFT, 1, false, 580, 50);

    assertThat(wide.xRatio()).isZero();
  }
}
