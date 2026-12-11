package io.github.keynercm.firmador.app;

import io.github.keynercm.firmador.adapter.dss.DssPadesSigner;
import io.github.keynercm.firmador.adapter.dss.DssSignatureValidator;
import io.github.keynercm.firmador.adapter.dss.DssTrustServices;
import io.github.keynercm.firmador.adapter.pdfbox.Java2dStampRenderer;
import io.github.keynercm.firmador.adapter.pdfbox.PdfBoxPreview;
import io.github.keynercm.firmador.adapter.token.DssSignatureToken;
import io.github.keynercm.firmador.application.ListSigningKeysUseCase;
import io.github.keynercm.firmador.application.SignDocumentUseCase;
import io.github.keynercm.firmador.application.ValidateDocumentUseCase;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.ui.UiServices;
import java.io.Console;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/** Raíz de composición: crea los adaptadores y los inyecta en los casos de uso. */
record Wiring(
    SignDocumentUseCase signDocument,
    ListSigningKeysUseCase listSigningKeys,
    ValidateDocumentUseCase validateDocument,
    Clock clock) {

  static Wiring production() {
    DssTrustServices services = DssTrustServices.costaRica();
    DssSignatureValidator validator = new DssSignatureValidator(services);
    // La zona horaria del sistema es la que se muestra en {fecha} del sello.
    Clock clock = Clock.system(ZoneId.systemDefault());
    return new Wiring(
        new SignDocumentUseCase(
            new DssPadesSigner(services), validator, new Java2dStampRenderer(), clock),
        new ListSigningKeysUseCase(clock),
        new ValidateDocumentUseCase(validator, clock),
        clock);
  }

  /**
   * Servicios para la interfaz gráfica. En Windows usa el almacén de certificados, donde el
   * middleware de la tarjeta pide el PIN en su propia ventana.
   */
  UiServices desktop() {
    return new UiServices(
        signDocument,
        listSigningKeys,
        validateDocument,
        new PdfBoxPreview(),
        new Java2dStampRenderer(),
        () -> openToken(Optional.empty(), OptionalInt.empty()),
        new DesktopAdapters.DiskDocuments(),
        new DesktopAdapters.Templates(),
        clock);
  }

  /**
   * Abre el dispositivo de firma: la librería PKCS#11 indicada o, en Windows, el almacén de
   * certificados del sistema.
   */
  static SignatureToken openToken(Optional<Path> pkcs11Library, OptionalInt pkcs11Slot) {
    if (pkcs11Library.isPresent()) {
      return DssSignatureToken.pkcs11(pkcs11Library.get(), Wiring::readPinFromConsole, pkcs11Slot);
    }
    if (pkcs11Slot.isPresent()) {
      throw new SigningException("La opción --slot solo aplica junto con --pkcs11.");
    }
    if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("windows")) {
      throw new SigningException(
          "En este sistema operativo indique la librería PKCS#11 de la tarjeta con --pkcs11.");
    }
    return DssSignatureToken.windowsStore();
  }

  private static char[] readPinFromConsole() {
    Console console =
        Optional.ofNullable(System.console())
            .filter(Console::isTerminal)
            .orElseThrow(() ->
                new SigningException(
                    "No hay una terminal interactiva para pedir el PIN. Ejecute el comando"
                        + " en una terminal."));
    char[] pin = console.readPassword("PIN de la tarjeta: ");
    if (pin == null || pin.length == 0) {
      throw new SigningException("No se ingresó el PIN.");
    }
    return pin;
  }
}
