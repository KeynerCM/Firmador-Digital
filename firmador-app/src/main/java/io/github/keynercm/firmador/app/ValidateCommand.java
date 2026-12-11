package io.github.keynercm.firmador.app;

import io.github.keynercm.firmador.domain.CertificateInfo;
import io.github.keynercm.firmador.domain.DocumentValidation;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.TimestampInfo;
import io.github.keynercm.firmador.domain.ValidationReportExporter.ReportFormat;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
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

  private final Wiring wiring;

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

  ValidateCommand(Wiring wiring) {
    this.wiring = wiring;
  }

  @Override
  public Integer call() throws IOException {
    PrintWriter out = spec.commandLine().getOut();
    ReportFormat format = reportFile == null ? null : formatOf(reportFile);
    DocumentValidation validation =
        wiring
            .validateDocument()
            .validateInDetail(
                PdfDocument.of(String.valueOf(file.getFileName()), Files.readAllBytes(file)));
    print(out, validation, wiring.clock().getZone());
    if (reportFile != null) {
      byte[] report = wiring.exporter(format).export(validation);
      OutputFiles.writeAtomically(reportFile, report, overwrite);
      out.println("Informe guardado: " + reportFile.toAbsolutePath());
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
    throw new IllegalArgumentException("El informe debe terminar en .pdf o .json: " + path);
  }

  static void print(PrintWriter out, DocumentValidation validation, ZoneId zone) {
    DateTimeFormatter time =
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss xxx", Locale.ROOT).withZone(zone);
    DateTimeFormatter date = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT).withZone(zone);
    List<SignatureCheck> signatures = validation.report().signatures();
    out.println("Documento: " + validation.documentName());
    out.println("SHA-256: " + validation.sha256());
    if (signatures.isEmpty()) {
      out.println("El documento no tiene firmas.");
      return;
    }
    for (int i = 0; i < signatures.size(); i++) {
      SignatureCheck check = signatures.get(i);
      out.printf("%nFirma %d de %d: %s%n", i + 1, signatures.size(), check.signerName());
      out.println("  veredicto: " + check.verdict().description());
      out.println(
          "  resultado: "
              + check.indication()
              + check.subIndication().map(sub -> " (" + sub + ")").orElse(""));
      out.println("  nivel: " + check.level().map(Enum::name).orElse("no PAdES Baseline"));
      out.println("  validez a largo plazo: " + (check.isValidLongTerm() ? "sí" : "no"));
      check.signingTime().ifPresent(at -> out.println("  hora declarada: " + time.format(at)));
      check.details().ifPresent(details -> printDetails(out, details, time, date));
    }
  }

  private static void printDetails(
      PrintWriter out, SignatureDetails details, DateTimeFormatter time, DateTimeFormatter date) {
    out.println(
        "  hora certificada: "
            + details
                .certifiedTime()
                .map(time::format)
                .orElse(
                    details.timestamps().isEmpty()
                        ? "sin sello de tiempo"
                        : "ningún sello de tiempo es válido"));
    details
        .signer()
        .ifPresent((CertificateInfo certificate) ->
            out.println(
                "  certificado: emitido por "
                    + certificate.issuerName()
                    + ", vigente hasta "
                    + date.format(certificate.notAfter())));
    out.println("  cadena de confianza: " + (details.chainTrusted() ? "sí" : "no"));
    out.println(
        "  integridad: "
            + (details.signatureIntact() && details.signedDataIntact() ? "intacta" : "alterada"));
    out.println(
        "  revocación: "
            + details.revocation().status().description()
            + details.revocation().source().map(source -> " (" + source + ")").orElse(""));
    for (TimestampInfo timestamp : details.timestamps()) {
      out.println(
          "  "
              + timestamp.kind().description().toLowerCase(Locale.ROOT)
              + ": "
              + time.format(timestamp.productionTime())
              + ", "
              + timestamp.producer()
              + (timestamp.valid() ? "" : " (no válido)"));
    }
    if (details.laterChanges().isEmpty()) {
      out.println("  cambios posteriores: ninguno");
    } else {
      for (LaterChange change : details.laterChanges()) {
        out.println("  cambio posterior: " + change.description());
      }
    }
  }
}
