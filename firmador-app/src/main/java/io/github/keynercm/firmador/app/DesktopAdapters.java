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

  /** Cantidad máxima de nombres alternativos que se prueban para no sobrescribir. */
  static final int MAX_ALTERNATIVE_NAMES = 99;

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
      Path candidate = OutputFiles.defaultOutput(original);
      String name = String.valueOf(candidate.getFileName());
      String base = name.substring(0, name.length() - ".pdf".length());
      for (int index = 2; Files.exists(candidate) && index <= MAX_ALTERNATIVE_NAMES; index++) {
        candidate = candidate.resolveSibling(base + " (" + index + ").pdf");
      }
      return candidate;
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
