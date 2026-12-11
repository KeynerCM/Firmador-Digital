package io.github.keynercm.firmador.app;

import io.github.keynercm.firmador.adapter.infra.StampTemplateJson;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.ui.DocumentFiles;
import io.github.keynercm.firmador.ui.TemplateCatalog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Implementaciones de los puertos de la interfaz sobre el sistema de archivos. */
final class DesktopAdapters {

  private DesktopAdapters() {}

  /** Lee y guarda documentos sin reemplazar nunca un archivo existente. */
  static final class DiskDocuments implements DocumentFiles {

    @Override
    public PdfDocument read(Path path) throws IOException {
      if (Files.size(path) > PdfDocument.MAX_SIZE_BYTES) {
        throw new IOException("El documento supera el tamaño máximo de 100 MiB");
      }
      return PdfDocument.of(String.valueOf(path.getFileName()), Files.readAllBytes(path));
    }

    @Override
    public Path signedPathFor(Path original) {
      return OutputFiles.freePath(OutputFiles.defaultOutput(original));
    }

    @Override
    public Path signedPathIn(Path folder, Path original) {
      return OutputFiles.freePath(
          folder.resolve(String.valueOf(OutputFiles.defaultOutput(original).getFileName())));
    }

    @Override
    public void writeChosen(Path path, PdfDocument document) throws IOException {
      OutputFiles.writeAtomically(path, document.content(), true);
    }

    @Override
    public Path extendedPathFor(Path original) {
      return OutputFiles.freePath(OutputFiles.withSuffix(original, OutputFiles.LONG_TERM_SUFFIX));
    }

    @Override
    public void writeReport(Path path, byte[] content) throws IOException {
      OutputFiles.writeAtomically(path, content, true);
    }

    @Override
    public void writeNew(Path path, PdfDocument document) throws IOException {
      OutputFiles.writeAtomically(path, document.content(), false);
    }
  }

  /** Plantillas: la incluida y las de archivos JSON. */
  static final class Templates implements TemplateCatalog {

    @Override
    public StampTemplate defaultTemplate() {
      return StampTemplateJson.defaultTemplate();
    }

    @Override
    public StampTemplate load(Path path) throws IOException {
      if (Files.size(path) > StampTemplateJson.MAX_BYTES) {
        throw new IOException("La plantilla supera el tamaño máximo de 8 MiB");
      }
      return StampTemplateJson.read(Files.readAllBytes(path));
    }
  }
}
