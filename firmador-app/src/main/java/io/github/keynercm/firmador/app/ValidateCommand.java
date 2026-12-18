package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import io.github.keynercm.firmador.domain.CertificateInfo;
import io.github.keynercm.firmador.domain.DocumentValidation;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.TimestampInfo;
import io.github.keynercm.firmador.domain.ValidationReportExporter.ReportFormat;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/** Valida las firmas de un PDF y, si se pide, guarda el informe. */
@Command(
    name = "validar",
    mixinStandardHelpOptions = true,
    description = {
      "Valida las firmas de un PDF contra la raíz nacional de Costa Rica.",
      "Muestra firmante, hora certificada, nivel, revocación, integridad y cambios posteriores."
    })
final class ValidateCommand implements Callable<Integer> {

  /** Servicios de producción; se arman al ejecutar el comando, no al mostrar la ayuda. */
  private final Supplier<Wiring> wiring;

  @Spec picocli.CommandLine.Model.CommandSpec spec;

  @Parameters(index = "0", paramLabel = "ARCHIVO", description = "PDF a validar.")
  Path file;

  @Option(
      names = "--informe",
      paramLabel = "ARCHIVO",
      description = "Guarda el informe de validación (.pdf legible o .json estructurado).")
  Path reportFile;

  @Option(names = "--sobrescribir", description = "Reemplaza el informe si ya existe.")
  boolean overwrite;

  @Option(names = "--depurar", description = "Muestra la traza completa si hay un error.")
  boolean debug;

  ValidateCommand(Supplier<Wiring> wiring) {
    this.wiring = wiring;
  }

  @Override
  public Integer call() throws IOException {
    PrintWriter out = spec.commandLine().getOut();
    ReportFormat format = reportFile == null ? null : formatOf(reportFile);
    if (reportFile != null) {
      OutputFiles.requireWritable(reportFile, overwrite);
    }
    DocumentValidation validation =
        wiring.get().validateDocument().validateInDetail(InputFiles.readPdf(file));
    print(out, validation, wiring.get().clock().getZone());
    if (reportFile != null) {
      byte[] report = wiring.get().exporter(format).export(validation);
      OutputFiles.writeAtomically(reportFile, report, overwrite);
      out.println(tr("Informe guardado: %s", reportFile.toAbsolutePath()));
    }
    return validation.allValidLongTerm() ? 0 : 1;
  }

  static ReportFormat formatOf(Path path) {
    String name = String.valueOf(path.getFileName()).toLowerCase(Locale.ROOT);
    for (ReportFormat format : ReportFormat.values()) {
      if (name.endsWith("." + format.extension())) {
        return format;
      }
    }
    throw new IllegalArgumentException(tr("El informe debe terminar en .pdf o .json: %s", path));
  }

  static void print(PrintWriter out, DocumentValidation validation, ZoneId zone) {
    DateTimeFormatter time =
        DateTimeFormatter.ofPattern(tr("dd/MM/yyyy HH:mm:ss xxx"), Locale.ROOT).withZone(zone);
    DateTimeFormatter date =
        DateTimeFormatter.ofPattern(tr("dd/MM/yyyy"), Locale.ROOT).withZone(zone);
    List<SignatureCheck> signatures = validation.report().signatures();
    out.println(tr("Documento: %s", validation.documentName()));
    out.println("SHA-256: " + validation.sha256());
    if (signatures.isEmpty()) {
      out.println(tr("El documento no tiene firmas."));
      return;
    }
    for (int i = 0; i < signatures.size(); i++) {
      SignatureCheck check = signatures.get(i);
      out.print(tr("%nFirma %d de %d: %s%n", i + 1, signatures.size(), check.signerName()));
      out.println(tr("  veredicto: %s", check.verdict().description()));
      out.println(
          tr(
              "  resultado: %s%s",
              check.indication(), check.subIndication().map(sub -> " (" + sub + ")").orElse("")));
      out.println(tr("  nivel: %s", check.level().map(Enum::name).orElse(tr("no PAdES Baseline"))));
      out.println(tr("  validez a largo plazo: %s", check.isValidLongTerm() ? tr("sí") : tr("no")));
      check.signingTime().ifPresent(at -> out.println(tr("  hora declarada: %s", time.format(at))));
      check.details().ifPresent(details -> printDetails(out, details, time, date));
    }
  }

  private static void printDetails(
      PrintWriter out, SignatureDetails details, DateTimeFormatter time, DateTimeFormatter date) {
    out.println(
        tr(
            "  hora certificada: %s",
            details
                .certifiedTime()
                .map(time::format)
                .orElse(
                    details.timestamps().isEmpty()
                        ? tr("sin sello de tiempo")
                        : tr("ningún sello de tiempo es válido"))));
    details
        .signer()
        .ifPresent((CertificateInfo certificate) ->
            out.println(
                tr(
                    "  certificado: emitido por %s, vigente hasta %s",
                    certificate.issuerName(), date.format(certificate.notAfter()))));
    out.println(tr("  cadena de confianza: %s", details.chainTrusted() ? tr("sí") : tr("no")));
    out.println(
        tr(
            "  integridad: %s",
            details.signatureIntact() && details.signedDataIntact()
                ? tr("intacta")
                : tr("alterada")));
    out.println(
        tr(
            "  revocación: %s%s",
            details.revocation().status().description(),
            details.revocation().source().map(source -> " (" + source + ")").orElse("")));
    for (TimestampInfo timestamp : details.timestamps()) {
      out.println(
          "  "
              + timestamp.kind().description().toLowerCase(Locale.ROOT)
              + ": "
              + time.format(timestamp.productionTime())
              + ", "
              + timestamp.producer()
              + (timestamp.valid() ? "" : tr(" (no válido)")));
    }
    if (details.laterChanges().isEmpty()) {
      out.println(tr("  cambios posteriores: ninguno"));
    } else {
      for (LaterChange change : details.laterChanges()) {
        out.println(tr("  cambio posterior: %s", change.description()));
      }
    }
  }
}
