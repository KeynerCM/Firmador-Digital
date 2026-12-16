package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import io.github.keynercm.firmador.adapter.infra.StampTemplateJson;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.VisibleStamp;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import picocli.CommandLine.Option;

/** Opciones del sello visible, compartidas por los comandos que lo usan. */
final class StampOptions {

  static final String DEFAULT_TEMPLATE = "predeterminado";

  @Option(
      names = "--sello",
      paramLabel = "PLANTILLA",
      description =
          "Plantilla del sello (.json) o 'predeterminado'. Sin esta opción la firma es invisible.")
  String template;

  @Option(
      names = "--pagina",
      paramLabel = "N",
      defaultValue = "1",
      description = "Página del sello (desde 1).")
  int page;

  @Option(
      names = "--x",
      paramLabel = "PUNTOS",
      description = "Distancia del sello al borde izquierdo, en puntos.")
  Double x;

  @Option(
      names = "--y",
      paramLabel = "PUNTOS",
      description = "Distancia del sello al borde superior, en puntos.")
  Double y;

  @Option(
      names = "--ancho",
      paramLabel = "PUNTOS",
      description = "Ancho del sello en la página (por defecto, el de la plantilla).")
  Double width;

  @Option(names = "--cargo", paramLabel = "TEXTO", description = "Cargo para la variable {cargo}.")
  String position;

  /** Sello pedido por el usuario, si lo hay. */
  Optional<VisibleStamp> toVisibleStamp() throws IOException {
    if (template == null) {
      return Optional.empty();
    }
    if (x == null || y == null) {
      throw new IllegalArgumentException(tr("Con --sello hay que indicar --x y --y (en puntos)."));
    }
    StampTemplate loaded = loadTemplate(template);
    StampPlacement placement =
        new StampPlacement(page, x, y, width != null ? width : loaded.width());
    return Optional.of(new VisibleStamp(loaded, placement, Optional.ofNullable(position)));
  }

  static StampTemplate loadTemplate(String nameOrPath) throws IOException {
    if (DEFAULT_TEMPLATE.equals(nameOrPath)) {
      return StampTemplateJson.defaultTemplate();
    }
    Path file = Path.of(nameOrPath);
    if (Files.size(file) > StampTemplateJson.MAX_BYTES) {
      throw new IllegalArgumentException(tr("La plantilla supera el tamaño máximo de 8 MiB"));
    }
    return StampTemplateJson.read(Files.readAllBytes(file));
  }
}
