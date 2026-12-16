package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.SigningException;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Dispositivo de firma de la ventana según los ajustes y el sistema. */
class DesktopTokenTest {

  @Test
  void outsideWindowsWithoutALibraryTheMessagePointsToSettings() {
    assertThatThrownBy(() -> Wiring.desktopToken(Optional.empty(), false))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("Ajustes > Tarjeta")
        .hasMessageNotContaining("--pkcs11");
  }

  @Test
  void aChosenLibraryIsValidatedBeforeAskingForThePin() {
    // Una ruta relativa se rechaza antes de abrir nada: la ventana del PIN no llega a mostrarse.
    assertThatThrownBy(() -> Wiring.desktopToken(Optional.of(Path.of("libASEP11.so")), false))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("absoluta");
  }
}
