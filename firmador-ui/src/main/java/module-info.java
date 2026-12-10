/** Interfaz gráfica JavaFX (patrón MVVM). */
module io.github.keynercm.firmador.ui {
  requires transitive io.github.keynercm.firmador.application;
  requires transitive javafx.base;
  requires javafx.controls;
  requires javafx.graphics;

  exports io.github.keynercm.firmador.ui;
  exports io.github.keynercm.firmador.ui.viewmodel;

  // JavaFX crea la clase Application por reflexión.
  opens io.github.keynercm.firmador.ui to
      javafx.graphics;
}
