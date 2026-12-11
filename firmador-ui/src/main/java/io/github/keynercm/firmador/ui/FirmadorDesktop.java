package io.github.keynercm.firmador.ui;

import io.github.keynercm.firmador.ui.fx.FirmadorFxApp;
import javafx.application.Application;

/** Punto de entrada de la interfaz gráfica. */
public final class FirmadorDesktop {

  private FirmadorDesktop() {}

  /**
   * Abre la ventana principal y bloquea hasta que se cierra.
   *
   * @param services casos de uso y servicios creados por la raíz de composición
   */
  public static void launch(UiServices services) {
    FirmadorFxApp.useServices(services);
    Application.launch(FirmadorFxApp.class);
  }
}
