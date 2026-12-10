/** Punto de entrada y raíz de composición: conecta adaptadores con casos de uso. */
module io.github.keynercm.firmador.app {
  requires io.github.keynercm.firmador.ui;
  requires io.github.keynercm.firmador.application;
  requires io.github.keynercm.firmador.adapter.dss;
  requires io.github.keynercm.firmador.adapter.token;
  requires io.github.keynercm.firmador.adapter.pdfbox;
  requires io.github.keynercm.firmador.adapter.infra;
  requires info.picocli;

  // picocli lee las anotaciones de los comandos por reflexión.
  opens io.github.keynercm.firmador.app to
      info.picocli;
}
