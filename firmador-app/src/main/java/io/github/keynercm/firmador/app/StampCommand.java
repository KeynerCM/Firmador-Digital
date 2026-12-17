package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import io.github.keynercm.firmador.adapter.infra.StampTemplateJson;
import io.github.keynercm.firmador.adapter.pdfbox.Java2dStampRenderer;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.domain.VisibleStamp;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/** Herramientas para diseñar plantillas de sello sin la tarjeta. */
@Command(
    name = "sello",
    mixinStandardHelpOptions = true,
    description = "Crea y previsualiza plantillas de sello visible.",
    subcommands = {StampCommand.Example.class, StampCommand.Preview.class})
final class StampCommand {

  /** Guarda la plantilla predeterminada como punto de partida. */
  @Command(
      name = "ejemplo",
      mixinStandardHelpOptions = true,
      description = "Guarda la plantilla predeterminada en un archivo para editarla.")
  static final class Example implements Callable<Integer> {

    @Spec picocli.CommandLine.Model.CommandSpec spec;

    @Parameters(index = "0", paramLabel = "ARCHIVO", description = "Archivo .json de salida.")
    Path output;

    @Option(names = "--depurar", description = "Muestra la cadena de causas si hay un error.")
    boolean debug;

    @Override
    public Integer call() throws IOException {
      OutputFiles.writeAtomically(
          output, StampTemplateJson.write(StampTemplateJson.defaultTemplate()), false);
      spec.commandLine().getOut().println(tr("Plantilla guardada en: %s", output.toAbsolutePath()));
      return 0;
    }
  }

  /** Dibuja una plantilla con datos de ejemplo. */
  @Command(
      name = "vista-previa",
      mixinStandardHelpOptions = true,
      description = "Dibuja la plantilla con datos de ejemplo en una imagen PNG.")
  static final class Preview implements Callable<Integer> {

    static final ZoneId COSTA_RICA = ZoneId.of("America/Costa_Rica");

    @Spec picocli.CommandLine.Model.CommandSpec spec;

    @Parameters(
        index = "0",
        paramLabel = "PLANTILLA",
        description = "Plantilla .json o 'predeterminado'.")
    String template;

    @Parameters(index = "1", paramLabel = "SALIDA", description = "Imagen .png de salida.")
    Path output;

    @Option(
        names = "--nombre",
        paramLabel = "TEXTO",
        defaultValue = "Nombre Apellido Apellido",
        description = "Nombre de ejemplo.")
    String name;

    @Option(
        names = "--cargo",
        paramLabel = "TEXTO",
        defaultValue = "Cargo",
        description = "Cargo de ejemplo.")
    String position;

    @Option(names = "--sobrescribir", description = "Reemplaza la imagen si existe.")
    boolean overwrite;

    @Option(names = "--depurar", description = "Muestra la cadena de causas si hay un error.")
    boolean debug;

    @Override
    public Integer call() throws IOException {
      PrintWriter out = spec.commandLine().getOut();
      StampTemplate loaded = StampOptions.loadTemplate(template);
      VisibleStamp stamp =
          new VisibleStamp(
              loaded, new StampPlacement(1, 0, 0, loaded.width()), Optional.of(position));
      StampValues values =
          new StampValues(
              name,
              Optional.of("1-0000-0000"),
              ZonedDateTime.now(COSTA_RICA),
              Optional.of(position),
              Optional.of(tr("Motivo de ejemplo")),
              Optional.of(tr("Lugar de ejemplo")));
      byte[] png = new Java2dStampRenderer().render(stamp, values).png();
      OutputFiles.requireWritable(output, overwrite);
      OutputFiles.writeAtomically(output, png, overwrite);
      out.println(tr("Vista previa guardada en: %s", output.toAbsolutePath()));
      return 0;
    }
  }
}
