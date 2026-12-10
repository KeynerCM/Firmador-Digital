/** Adaptador de render: páginas de PDF con Apache PDFBox y plantillas de sello con Java2D. */
module io.github.keynercm.firmador.adapter.pdfbox {
  requires transitive io.github.keynercm.firmador.domain;
  requires java.desktop;
  requires org.apache.pdfbox;
  requires org.apache.pdfbox.io;

  exports io.github.keynercm.firmador.adapter.pdfbox;
}
