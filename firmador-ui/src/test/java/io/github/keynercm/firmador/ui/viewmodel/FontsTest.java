package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.ui.view.Fonts;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

/** Cada peso de Outfit carga y la hoja de estilos lo alcanza por el nombre que usa. */
@EnabledIf("io.github.keynercm.firmador.ui.viewmodel.DisplayAvailable#check")
class FontsTest {

  @BeforeAll
  static void startJavaFx() throws InterruptedException {
    FxTestSupport.start();
  }

  @Test
  void everyWeightLoads() throws InterruptedException, ExecutionException, TimeoutException {
    List<String> loaded = FxTestSupport.onFxThread(Fonts::load);

    assertThat(loaded)
        .containsExactly(
            "Outfit Light", "Outfit Regular", "Outfit Medium", "Outfit SemiBold", "Outfit Bold");
    assertThat(FxTestSupport.onFxThread(Fonts::load)).isSameAs(loaded);
  }

  @Test
  void theStylesheetNamesReachEachWeight()
      throws InterruptedException, ExecutionException, TimeoutException {
    FxTestSupport.onFxThread(Fonts::load);

    assertThat(name(() -> Font.font(Fonts.FAMILY, FontWeight.NORMAL, 13)))
        .isEqualTo("Outfit Regular");
    assertThat(name(() -> Font.font(Fonts.FAMILY, FontWeight.BOLD, 13))).isEqualTo("Outfit Bold");
    assertThat(name(() -> Font.font("Outfit Light", 13))).isEqualTo("Outfit Light");
    assertThat(name(() -> Font.font("Outfit Medium", 13))).isEqualTo("Outfit Medium");
    assertThat(name(() -> Font.font("Outfit SemiBold", 13))).isEqualTo("Outfit SemiBold");
  }

  private static String name(java.util.function.Supplier<Font> font)
      throws InterruptedException, ExecutionException, TimeoutException {
    return FxTestSupport.onFxThread(() -> font.get().getName());
  }
}
