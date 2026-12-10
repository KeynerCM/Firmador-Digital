/** Adaptador de acceso a la tarjeta de firma (MSCAPI y PKCS#11). */
module io.github.keynercm.firmador.adapter.token {
  requires transitive io.github.keynercm.firmador.domain;
  requires jpms_dss_token;
  requires jpms_dss_model;
  requires jpms_dss_enumerations;

  exports io.github.keynercm.firmador.adapter.token;
}
