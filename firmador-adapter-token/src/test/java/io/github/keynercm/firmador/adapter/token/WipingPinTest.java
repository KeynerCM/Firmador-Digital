package io.github.keynercm.firmador.adapter.token;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WipingPinTest {

  private final List<char[]> handedOut = new ArrayList<>();
  private final WipingPkcs11Token.WipingPin pin =
      new WipingPkcs11Token.WipingPin(() -> {
        char[] value = "1234".toCharArray();
        handedOut.add(value);
        return value;
      });

  @Test
  void handsOutThePinOfTheSourceAndFillsItWithZerosWhenWiped() {
    char[] given = pin.getPassword();

    assertThat(given).containsExactly('1', '2', '3', '4');
    pin.wipe();
    assertThat(given).containsOnly('\0');
  }

  @Test
  void askingAgainWipesThePreviousPin() {
    char[] first = pin.getPassword();
    char[] second = pin.getPassword();

    assertThat(first).containsOnly('\0');
    assertThat(second).containsExactly('1', '2', '3', '4');
    pin.wipe();
    assertThat(handedOut).allSatisfy(value -> assertThat(value).containsOnly('\0'));
  }

  @Test
  void wipingTwiceOrBeforeAskingDoesNothing() {
    pin.wipe();
    char[] given = pin.getPassword();
    pin.wipe();
    pin.wipe();

    assertThat(given).containsOnly('\0');
    assertThat(handedOut).hasSize(1);
  }
}
