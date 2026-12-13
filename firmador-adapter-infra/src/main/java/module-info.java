/** Adaptador de configuración y almacenamiento local: plantillas de sello e historial de firmas. */
module io.github.keynercm.firmador.adapter.infra {
  requires transitive io.github.keynercm.firmador.domain;
  requires tools.jackson.databind;

  exports io.github.keynercm.firmador.adapter.infra;
}
