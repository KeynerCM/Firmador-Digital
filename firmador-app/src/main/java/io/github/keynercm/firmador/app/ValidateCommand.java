package io.github.keynercm.firmador.app;

import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.ValidationReport;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/** Valida las firmas de un PDF. */
@Command(
    name = "validar",
    mixinStandardHelpOptions = true,
    description = "Valida las firmas de un PDF contra la raíz nacional de Costa Rica.")
final class ValidateCommand implements Callable<Integer> {

  private final Wiring wiring;

  @Spec picocli.CommandLine.Model.CommandSpec spec;

  @Parameters(index = "0", paramLabel = "ARCHIVO", description = "PDF a validar.")
  Path file;

  @Option(names = "--depurar", description = "Muestra la traza completa si hay un error.")
  boolean debug;

  ValidateCommand(Wiring wiring) {
    this.wiring = wiring;
  }

  @Override
  public Integer call() throws IOException {
    PrintWriter out = spec.commandLine().getOut();
    ValidationReport report =
        wiring
            .validateDocument()
            .validate(PdfDocument.of(String.valueOf(file.getFileName()), Files.readAllBytes(file)));
    if (report.signatures().isEmpty()) {
      out.println("El documento no tiene firmas.");
      return 1;
    }
    boolean allLongTerm = true;
    for (SignatureCheck check : report.signatures()) {
      out.printf(
          "%s%n  resultado: %s%s%n  nivel: %s%n  validez a largo plazo: %s%n",
          check.signerName(),
          check.indication(),
          check.subIndication().map(sub -> " (" + sub + ")").orElse(""),
          check.level().map(Enum::name).orElse("no PAdES Baseline"),
          check.isValidLongTerm() ? "sí" : "no");
      allLongTerm &= check.isValidLongTerm();
    }
    return allLongTerm ? 0 : 1;
  }
}
