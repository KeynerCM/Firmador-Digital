/** Adaptador de firma y validación PAdES basado en EU DSS. */
module io.github.keynercm.firmador.adapter.dss {
  requires transitive io.github.keynercm.firmador.domain;
  requires jpms_dss_alert;
  // Anotaciones de las clases JAXB de los informes de DSS; solo hacen falta al compilar.
  requires static jakarta.xml.bind;
  requires jpms_dss_diagnostic_data;
  requires jpms_dss_document;
  requires jpms_dss_enumerations;
  requires jpms_dss_jaxb_common;
  requires transitive jpms_dss_model;
  requires jpms_dss_pades;
  // Lector de PDF de DSS: cuenta páginas para decidir la comparación visual completa.
  requires jpms_dss_pades_pdfbox;
  requires jpms_dss_service;
  requires jpms_dss_simple_report;
  requires transitive jpms_dss_spi;
  requires jpms_dss_validation;
  requires org.slf4j;

  exports io.github.keynercm.firmador.adapter.dss;
}
