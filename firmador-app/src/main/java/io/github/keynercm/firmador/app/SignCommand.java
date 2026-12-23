package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import io.github.keynercm.firmador.domain.ActiveContent;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.VisibleStamp;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/** Firma un PDF en nivel PAdES-BASELINE-LTA. */
@Command(
    name = "firmar",
    mixinStandardHelpOptions = true,
    description = {
      "Firma un PDF en nivel PAdES-BASELINE-LTA con sello de tiempo de la TSA SINPE.",
      "Requiere conexión a internet. Si la firma no alcanza el nivel exigido, no se guarda."
    })
final class SignCommand implements Callable<Integer> {

  /** Servicios de producción; se arman al ejecutar el comando, no al mostrar la ayuda. */
  private final Supplier<Wiring> wiring;

  @Spec picocli.CommandLine.Model.CommandSpec spec;

  @Parameters(index = "0", paramLabel = "ENTRADA", description = "PDF a firmar.")
  Path input;

  @Option(
      names = {"-o", "--salida"},
      paramLabel = "ARCHIVO",
      description = "PDF firmado (por defecto: <entrada>-firmado.pdf).")
  Path output;

  @Option(
      names = "--certificado",
      paramLabel = "ID",
      description = "Id (o inicio del id) del certificado, si hay más de uno.")
  String certificateId;

  @Option(names = "--motivo", paramLabel = "TEXTO", description = "Motivo de la firma.")
  String reason;

  @Option(names = "--lugar", paramLabel = "TEXTO", description = "Lugar de la firma.")
  String location;

  @Option(
      names = "--pkcs11",
      paramLabel = "RUTA",
      description = "Ruta absoluta de la librería PKCS#11 (en Windows es opcional).")
  Path pkcs11Library;

  @Option(
      names = "--slot",
      paramLabel = "ID",
      description = "Id del slot PKCS#11 (solo con --pkcs11; por defecto, el primero).")
  Integer pkcs11Slot;

  @Option(names = "--sobrescribir", description = "Reemplaza el archivo de salida si existe.")
  boolean overwrite;

  @ArgGroup(exclusive = false, heading = "%nSello visible:%n", headingKey = "selloVisible.heading")
  StampOptions stamp = new StampOptions();

  @Option(names = "--depurar", description = "Muestra la traza completa si hay un error.")
  boolean debug;

  SignCommand(Supplier<Wiring> wiring) {
    this.wiring = wiring;
  }

  @Override
  public Integer call() throws IOException {
    PrintWriter out = spec.commandLine().getOut();
    PdfDocument document = InputFiles.readPdf(input);
    Path target = output != null ? output : OutputFiles.defaultOutput(input);
    OutputFiles.requireWritable(target, overwrite);
    // Se valida el sello antes de abrir la tarjeta, para no pedir el PIN si la plantilla falla.
    Optional<VisibleStamp> visibleStamp = stamp.toVisibleStamp();
    warnAboutActiveContent(out, wiring.get().contentInspector().inspect(document));

    try (SignatureToken token =
        Wiring.openToken(
            Optional.ofNullable(pkcs11Library),
            pkcs11Slot == null ? OptionalInt.empty() : OptionalInt.of(pkcs11Slot))) {
      SigningKey key =
          KeySelection.choose(wiring.get().listSigningKeys().usableKeys(token), certificateId);
      out.println(tr("Firmando con: %s", key.subjectName()));
      out.println(tr("Obteniendo sello de tiempo y datos de validación..."));
      SignatureRequest request =
          new SignatureRequest(
              document,
              key,
              Optional.ofNullable(reason),
              Optional.ofNullable(location),
              visibleStamp);
      PdfDocument signed = wiring.get().signDocument().sign(request, token);
      OutputFiles.writeAtomically(target, signed.content(), overwrite);
    }
    out.println(
        tr("Documento firmado (PAdES-BASELINE-LTA verificado): %s", target.toAbsolutePath()));
    return 0;
  }

  static void warnAboutActiveContent(PrintWriter out, Set<ActiveContent> found) {
    if (found.isEmpty()) {
      return;
    }
    out.println(
        tr("Advertencia: este PDF tiene contenido activo que otros lectores podrían ejecutar:"));
    for (ActiveContent content : found) {
      out.println("  - " + content.title() + ": " + content.explanation());
    }
    out.println(tr("Firmador no lo ejecuta. Firme solo si confía en el origen del documento."));
  }
}
