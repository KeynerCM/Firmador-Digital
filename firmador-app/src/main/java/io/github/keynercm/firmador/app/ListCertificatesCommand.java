package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningKey;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

/** Lista los certificados de firma disponibles. */
@Command(
    name = "certificados",
    mixinStandardHelpOptions = true,
    description = "Lista los certificados de firma vigentes de la tarjeta.")
final class ListCertificatesCommand implements Callable<Integer> {

  /** Servicios de producción; se arman al ejecutar el comando, no al mostrar la ayuda. */
  private final Supplier<Wiring> wiring;

  @Spec picocli.CommandLine.Model.CommandSpec spec;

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

  @Option(names = "--depurar", description = "Muestra la traza completa si hay un error.")
  boolean debug;

  ListCertificatesCommand(Supplier<Wiring> wiring) {
    this.wiring = wiring;
  }

  @Override
  public Integer call() {
    PrintWriter out = spec.commandLine().getOut();
    try (SignatureToken token =
        Wiring.openToken(
            Optional.ofNullable(pkcs11Library),
            pkcs11Slot == null ? OptionalInt.empty() : OptionalInt.of(pkcs11Slot))) {
      List<SigningKey> keys = wiring.get().listSigningKeys().usableKeys(token);
      if (keys.isEmpty()) {
        out.println(tr("No se encontraron certificados de firma vigentes."));
        return 1;
      }
      for (SigningKey key : keys) {
        out.print(tr("%s%n  id: %s%n  vence: %s%n", key.subjectName(), key.id(), key.notAfter()));
      }
      return 0;
    }
  }
}
