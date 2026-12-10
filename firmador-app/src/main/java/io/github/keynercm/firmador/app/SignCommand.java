package io.github.keynercm.firmador.app;

import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.VisibleStamp;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.Callable;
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

  private final Wiring wiring;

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

  @ArgGroup(exclusive = false, heading = "%nSello visible:%n")
  StampOptions stamp = new StampOptions();

  @Option(names = "--depurar", description = "Muestra la traza completa si hay un error.")
  boolean debug;

  SignCommand(Wiring wiring) {
    this.wiring = wiring;
  }

  @Override
  public Integer call() throws IOException {
    PrintWriter out = spec.commandLine().getOut();
    PdfDocument document =
        PdfDocument.of(String.valueOf(input.getFileName()), Files.readAllBytes(input));
    Path target = output != null ? output : OutputFiles.defaultOutput(input);
    // Se valida el sello antes de abrir la tarjeta, para no pedir el PIN si la plantilla falla.
    Optional<VisibleStamp> visibleStamp = stamp.toVisibleStamp();

    try (SignatureToken token =
        Wiring.openToken(
            Optional.ofNullable(pkcs11Library),
            pkcs11Slot == null ? OptionalInt.empty() : OptionalInt.of(pkcs11Slot))) {
      SigningKey key = chooseKey(wiring.listSigningKeys().usableKeys(token));
      out.println("Firmando con: " + key.subjectName());
      out.println("Obteniendo sello de tiempo y datos de validación...");
      SignatureRequest request =
          new SignatureRequest(
              document,
              key,
              Optional.ofNullable(reason),
              Optional.ofNullable(location),
              visibleStamp);
      PdfDocument signed = wiring.signDocument().sign(request, token);
      OutputFiles.writeAtomically(target, signed.content(), overwrite);
    }
    out.println("Documento firmado (PAdES-BASELINE-LTA verificado): " + target.toAbsolutePath());
    return 0;
  }

  private SigningKey chooseKey(List<SigningKey> keys) {
    if (keys.isEmpty()) {
      throw new SigningException(
          "No se encontraron certificados de firma vigentes. Verifique que la tarjeta esté"
              + " insertada.");
    }
    if (certificateId != null) {
      List<SigningKey> matches =
          keys.stream().filter(key -> key.id().startsWith(certificateId)).toList();
      if (matches.size() != 1) {
        throw new SigningException(
            "El id '" + certificateId + "' coincide con " + matches.size() + " certificados.");
      }
      return matches.getFirst();
    }
    if (keys.size() > 1) {
      throw new SigningException(
          "Hay "
              + keys.size()
              + " certificados de firma. Indique cuál usar con --certificado (vea el comando"
              + " 'certificados').");
    }
    return keys.getFirst();
  }
}
