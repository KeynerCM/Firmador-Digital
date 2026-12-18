package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import io.github.keynercm.firmador.domain.PdfDocument;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/** Amplía a PAdES-BASELINE-LTA las firmas de un PDF que no tienen validez a largo plazo. */
@Command(
    name = "ampliar",
    mixinStandardHelpOptions = true,
    description = {
      "Amplía a PAdES-BASELINE-LTA las firmas de un PDF que no tienen validez a largo plazo",
      "(por ejemplo, firmas sin sello de tiempo). No usa la tarjeta: agrega sellos de tiempo de la",
      "TSA SINPE y datos de validación. Requiere conexión a internet."
    })
final class ExtendCommand implements Callable<Integer> {

  /** Servicios de producción; se arman al ejecutar el comando, no al mostrar la ayuda. */
  private final Supplier<Wiring> wiring;

  @Spec picocli.CommandLine.Model.CommandSpec spec;

  @Parameters(index = "0", paramLabel = "ENTRADA", description = "PDF firmado.")
  Path input;

  @Option(
      names = {"-o", "--salida"},
      paramLabel = "ARCHIVO",
      description = "PDF ampliado (por defecto: <entrada>-lta.pdf).")
  Path output;

  @Option(names = "--sobrescribir", description = "Reemplaza el archivo de salida si existe.")
  boolean overwrite;

  @Option(names = "--depurar", description = "Muestra la traza completa si hay un error.")
  boolean debug;

  ExtendCommand(Supplier<Wiring> wiring) {
    this.wiring = wiring;
  }

  @Override
  public Integer call() throws IOException {
    PrintWriter out = spec.commandLine().getOut();
    PdfDocument document = InputFiles.readPdf(input);
    Path target =
        output != null ? output : OutputFiles.withSuffix(input, OutputFiles.LONG_TERM_SUFFIX);
    OutputFiles.requireWritable(target, overwrite);
    out.println(tr("Obteniendo sellos de tiempo y datos de validación..."));
    PdfDocument extended = wiring.get().extendToLongTerm().extend(document);
    OutputFiles.writeAtomically(target, extended.content(), overwrite);
    out.println(
        tr("Firmas ampliadas (PAdES-BASELINE-LTA verificado): %s", target.toAbsolutePath()));
    return 0;
  }
}
