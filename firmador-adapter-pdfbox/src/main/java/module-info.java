/** Adaptador de render y sello visual: dibuja las plantillas de sello. */
module io.github.keynercm.firmador.adapter.pdfbox {
  requires transitive io.github.keynercm.firmador.domain;
  requires java.desktop;

  exports io.github.keynercm.firmador.adapter.pdfbox;
}
