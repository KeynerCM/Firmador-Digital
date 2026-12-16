package io.github.keynercm.firmador.adapter.dss;

import eu.europa.esig.dss.pdf.IPdfObjFactory;
import eu.europa.esig.dss.pdf.PdfMemoryUsageSetting;
import eu.europa.esig.dss.pdf.modifications.DefaultPdfDifferencesFinder;
import eu.europa.esig.dss.pdf.pdfbox.PdfBoxDefaultObjectFactory;
import eu.europa.esig.dss.signature.resources.TempFileResourcesHandlerBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.OptionalInt;
import java.util.stream.Stream;

/**
 * Fábricas de PDF de DSS para firmar, ampliar y validar, con el trabajo pesado en archivos
 * temporales y no en la memoria (caso crítico 5, documentos de hasta 100 MiB).
 *
 * <p>DSS abre el PDF varias veces (cada revisión firmada y el documento final) y escribe cada
 * revisión nueva entera: al firmar en LTA son varias copias del documento a la vez. Con los flujos
 * de PDFBox y las revisiones en archivos temporales, el heap ya no crece con cada una. Los archivos
 * contienen el documento del usuario: cada sesión los escribe en una carpeta propia (solo del dueño
 * en Linux y macOS) y {@link Session#close()} borra la carpeta entera al terminar, también si la
 * operación falla.
 */
final class PdfObjFactories {

  /** Prefijo de la carpeta y de los archivos temporales, en la carpeta temporal del sistema. */
  static final String TEMP_FILE_PREFIX = "firmador-dss-";

  private PdfObjFactories() {}

  /**
   * Abre una sesión con la comparación visual que DSS hace por omisión.
   *
   * @return la sesión; hay que cerrarla
   */
  static Session open() {
    return open(OptionalInt.empty());
  }

  /**
   * Abre una sesión y, si se indica, compara a ojo hasta esa cantidad de páginas en lugar de las
   * que DSS compara por omisión.
   *
   * @param visualComparisonPages páginas que se comparan a ojo
   * @return la sesión; hay que cerrarla
   */
  static Session open(OptionalInt visualComparisonPages) {
    Path folder;
    try {
      folder = Files.createTempDirectory(TEMP_FILE_PREFIX);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    TempFileResourcesHandlerBuilder files =
        new TempFileResourcesHandlerBuilder()
            .setFileNamePrefix(TEMP_FILE_PREFIX)
            .setTempFileDirectory(folder.toFile());
    PdfBoxDefaultObjectFactory factory = new PdfBoxDefaultObjectFactory();
    factory.setPdfMemoryUsageSetting(PdfMemoryUsageSetting.fileOnly());
    factory.setResourcesHandlerBuilder(files);
    visualComparisonPages.ifPresent(pages -> {
      DefaultPdfDifferencesFinder differences = new DefaultPdfDifferencesFinder();
      differences.setMaximalPagesAmountForVisualComparison(pages);
      factory.setPdfDifferencesFinder(differences);
    });
    return new Session(factory, files, folder);
  }

  /** Fábrica de una operación y sus archivos temporales. */
  static final class Session implements AutoCloseable {
    private final IPdfObjFactory factory;
    private final TempFileResourcesHandlerBuilder files;
    private final Path folder;

    private Session(IPdfObjFactory factory, TempFileResourcesHandlerBuilder files, Path folder) {
      this.factory = factory;
      this.files = files;
      this.folder = folder;
    }

    /** {@return la fábrica para el servicio o el validador de DSS} */
    IPdfObjFactory factory() {
      return factory;
    }

    /**
     * Borra los archivos temporales de la operación y su carpeta. En Windows el antivirus puede
     * retener un momento un archivo recién cerrado: se reintenta unas veces antes de dejarlo para
     * el cierre del programa.
     */
    @Override
    public void close() {
      files.clear();
      for (int attempt = 0; attempt < 10 && Files.exists(folder); attempt++) {
        try (Stream<Path> left = Files.walk(folder)) {
          for (Path path : left.sorted(Comparator.reverseOrder()).toList()) {
            Files.deleteIfExists(path);
          }
        } catch (IOException e) {
          try {
            Thread.sleep(100);
          } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return;
          }
        }
      }
      folder.toFile().deleteOnExit();
    }
  }
}
