/** Casos de uso de la aplicación; dependen solo del dominio. */
module io.github.keynercm.firmador.application {
  requires transitive io.github.keynercm.firmador.domain;

  exports io.github.keynercm.firmador.application;
}
