/** Adaptador de firma y validación PAdES basado en EU DSS. */
module io.github.keynercm.firmador.adapter.dss {
  requires transitive io.github.keynercm.firmador.domain;
  requires jpms_dss_alert;
  requires jpms_dss_enumerations;
  requires transitive jpms_dss_model;
  requires jpms_dss_pades;
  requires jpms_dss_service;
  requires jpms_dss_simple_report;
  requires transitive jpms_dss_spi;
  requires jpms_dss_validation;
  requires org.slf4j;

  exports io.github.keynercm.firmador.adapter.dss;
}
