package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import io.github.keynercm.firmador.adapter.dss.DssPadesExtender;
import io.github.keynercm.firmador.adapter.dss.DssPadesSigner;
import io.github.keynercm.firmador.adapter.dss.DssSignatureValidator;
import io.github.keynercm.firmador.adapter.dss.DssTrustServices;
import io.github.keynercm.firmador.adapter.infra.JsonSigningHistory;
import io.github.keynercm.firmador.adapter.infra.JsonValidationReportExporter;
import io.github.keynercm.firmador.adapter.pdfbox.Java2dStampRenderer;
import io.github.keynercm.firmador.adapter.pdfbox.PdfBoxContentInspector;
import io.github.keynercm.firmador.adapter.pdfbox.PdfBoxPreview;
import io.github.keynercm.firmador.adapter.pdfbox.PdfValidationReportExporter;
import io.github.keynercm.firmador.adapter.token.DssSignatureToken;
import io.github.keynercm.firmador.application.ExtendToLongTermUseCase;
import io.github.keynercm.firmador.application.ListSigningKeysUseCase;
import io.github.keynercm.firmador.application.SignBatchUseCase;
import io.github.keynercm.firmador.application.SignDocumentUseCase;
import io.github.keynercm.firmador.application.ValidateDocumentUseCase;
import io.github.keynercm.firmador.domain.PdfContentInspector;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.ValidationReportExporter;
import io.github.keynercm.firmador.domain.i18n.Language;
import io.github.keynercm.firmador.domain.i18n.Translator;
import io.github.keynercm.firmador.ui.PinPrompt;
import io.github.keynercm.firmador.ui.Settings;
import io.github.keynercm.firmador.ui.UiServices;
import java.io.Console;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/** Raíz de composición: crea los adaptadores y los inyecta en los casos de uso. */
record Wiring(
    SignDocumentUseCase signDocument,
    ListSigningKeysUseCase listSigningKeys,
    ValidateDocumentUseCase validateDocument,
    ExtendToLongTermUseCase extendToLongTerm,
    SignBatchUseCase signBatch,
    List<ValidationReportExporter> reportExporters,
    PdfContentInspector contentInspector,
    DssTrustServices trustServices,
    Clock clock) {

  /** Configuración regional del sistema, antes de que la cambie el idioma elegido. */
  private static final Locale SYSTEM_LOCALE = Locale.getDefault();

  /** Copia la lista de exportadores. */
  Wiring {
    reportExporters = List.copyOf(reportExporters);
  }

  static Wiring production() {
    DssTrustServices services = DssTrustServices.costaRica();
    DssSignatureValidator validator = new DssSignatureValidator(services);
    // La zona horaria del sistema es la que se muestra en {fecha} del sello y en los informes.
    Clock clock = Clock.system(ZoneId.systemDefault());
    String generator = "Firmador Digital " + VersionProvider.version();
    SignDocumentUseCase signDocument =
        new SignDocumentUseCase(
            new DssPadesSigner(services), validator, new Java2dStampRenderer(), clock);
    return new Wiring(
        signDocument,
        new ListSigningKeysUseCase(clock),
        new ValidateDocumentUseCase(validator, clock),
        new ExtendToLongTermUseCase(new DssPadesExtender(services), validator),
        new SignBatchUseCase(signDocument, new PdfBoxPreview()),
        List.of(
            new PdfValidationReportExporter(clock.getZone(), generator),
            new JsonValidationReportExporter(generator)),
        new PdfBoxContentInspector(),
        services,
        clock);
  }

  /**
   * Exportador de informes para un formato.
   *
   * @param format formato pedido
   * @return el exportador
   */
  ValidationReportExporter exporter(ValidationReportExporter.ReportFormat format) {
    return reportExporters.stream()
        .filter(exporter -> exporter.format() == format)
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("Sin exportador para " + format));
  }

  /**
   * Hace pasar las consultas de red por el proxy de los ajustes, o las vuelve directas si no hay.
   *
   * @param trustServices servicios de red
   * @param settings ajustes del usuario
   */
  static void applyProxy(DssTrustServices trustServices, Settings settings) {
    settings
        .proxy()
        .ifPresentOrElse(
            proxy -> trustServices.useProxy(proxy.host(), proxy.port()),
            trustServices::useDirectConnection);
  }

  /**
   * Servicios para la interfaz gráfica. En Windows usa el almacén de certificados, donde el
   * middleware de la tarjeta pide el PIN en su propia ventana.
   *
   * <p>Lee los ajustes del usuario y aplica la TSA, el proxy y el idioma elegidos; la línea de
   * comandos no los usa.
   */
  UiServices desktop() {
    SettingsFile settings =
        new SettingsFile(
            DesktopAdapters.dataFolder().resolve("ajustes.properties"),
            applied -> {
              trustServices.useTimestampAuthority(applied.timestampAuthority());
              applyProxy(trustServices, applied);
              Language language = applied.language().resolve(SYSTEM_LOCALE);
              Translator.setLanguage(language);
              // Los textos propios de JavaFX (por ejemplo, los nombres de colores) siguen la
              // configuración regional; JavaFX los lee una vez, así que cambian al reabrir.
              Locale.setDefault(language.locale());
            });
    return new UiServices(
        signDocument,
        listSigningKeys,
        validateDocument,
        extendToLongTerm,
        signBatch,
        reportExporters,
        new PdfBoxPreview(),
        contentInspector,
        new Java2dStampRenderer(),
        () -> desktopToken(settings.current().pkcs11Library(), isWindows()),
        new DesktopAdapters.DiskDocuments(settings::current),
        new DesktopAdapters.Templates(DesktopAdapters.Templates.defaultFolder()),
        settings,
        new JsonSigningHistory(DesktopAdapters.dataFolder().resolve("historial.json")),
        clock);
  }

  /**
   * Dispositivo de firma de la ventana: la librería PKCS#11 elegida en Ajustes, con el PIN en una
   * ventana de Firmador, o, en Windows y sin librería, el almacén de certificados.
   *
   * @param library librería elegida en Ajustes
   * @param windows si el sistema es Windows
   * @return el dispositivo abierto
   * @throws SigningException fuera de Windows y sin librería, con el camino para elegirla
   */
  static SignatureToken desktopToken(Optional<Path> library, boolean windows) {
    if (library.isPresent()) {
      return DssSignatureToken.pkcs11(library.get(), PinPrompt::ask);
    }
    if (!windows) {
      throw new SigningException(
          tr(
              "Para firmar en este sistema, elija la librería PKCS#11 del controlador de la tarjeta"
                  + " en Ajustes > Tarjeta."));
    }
    return DssSignatureToken.windowsStore();
  }

  private static boolean isWindows() {
    return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("windows");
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
      throw new SigningException(tr("La opción --slot solo aplica junto con --pkcs11."));
    }
    if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("windows")) {
      throw new SigningException(
          tr("En este sistema operativo indique la librería PKCS#11 de la tarjeta con --pkcs11."));
    }
    return DssSignatureToken.windowsStore();
  }

  private static char[] readPinFromConsole() {
    Console console =
        Optional.ofNullable(System.console())
            .filter(Console::isTerminal)
            .orElseThrow(() ->
                new SigningException(
                    tr(
                        "No hay una terminal interactiva para pedir el PIN. Ejecute el comando"
                            + " en una terminal.")));
    char[] pin = console.readPassword("%s", tr("PIN de la tarjeta: "));
    if (pin == null || pin.length == 0) {
      throw new SigningException(tr("No se ingresó el PIN."));
    }
    return pin;
  }
}
