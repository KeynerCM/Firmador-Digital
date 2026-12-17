package io.github.keynercm.firmador.ui.viewmodel;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;
import static io.github.keynercm.firmador.ui.i18n.Texts.translatable;
import static io.github.keynercm.firmador.ui.i18n.Texts.translate;

import io.github.keynercm.firmador.ui.Settings;
import io.github.keynercm.firmador.ui.SettingsStore;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.UiServices;
import java.net.URI;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/**
 * Pantalla de ajustes (RF-10): carpeta y nombre de los firmados, autoridad de sellado de tiempo,
 * proxy de red y tema.
 *
 * <p>Los cambios son un borrador hasta que el usuario los guarda; entonces se aplican desde la
 * próxima firma, sin reiniciar.
 */
public final class SettingsViewModel {

  /** Nombre de ejemplo para mostrar cómo quedará el firmado. */
  static final String EXAMPLE_NAME = translatable("contrato");

  private final SettingsStore store;
  private final UiExecutor executor;

  private final ReadOnlyObjectWrapper<Settings> saved;
  private final BooleanProperty besideOriginal = new SimpleBooleanProperty();
  private final ObjectProperty<Path> outputFolder = new SimpleObjectProperty<>();
  private final StringProperty suffix = new SimpleStringProperty("");
  private final BooleanProperty sinpeTimestamps = new SimpleBooleanProperty();
  private final StringProperty customTimestampAuthority = new SimpleStringProperty("");
  private final ObjectProperty<Settings.Theme> theme = new SimpleObjectProperty<>();
  private final BooleanProperty keepHistory = new SimpleBooleanProperty(true);
  private final ObjectProperty<Settings.LanguageChoice> language = new SimpleObjectProperty<>();
  private final ObjectProperty<Path> pkcs11Library = new SimpleObjectProperty<>();
  private final BooleanProperty useProxy = new SimpleBooleanProperty();
  private final StringProperty proxyHost = new SimpleStringProperty("");
  private final StringProperty proxyPort = new SimpleStringProperty("");
  private final ObjectProperty<Status> status = new SimpleObjectProperty<>();
  private final BooleanProperty working = new SimpleBooleanProperty();

  private final StringBinding folderProblem;
  private final StringBinding suffixProblem;
  private final StringBinding timestampProblem;
  private final StringBinding proxyProblem;
  private final StringBinding example;
  private final BooleanBinding valid;
  private final BooleanBinding dirty;
  private final BooleanBinding canSave;

  /**
   * Crea el ViewModel con los ajustes vigentes.
   *
   * @param services servicios de la interfaz
   * @param executor ejecutor para guardar en segundo plano
   */
  public SettingsViewModel(UiServices services, UiExecutor executor) {
    this.store = services.settings();
    this.executor = Objects.requireNonNull(executor, "executor");
    this.saved = new ReadOnlyObjectWrapper<>(store.current());
    show(saved.get());
    status.set(Status.info(tr("Los cambios se aplican desde la próxima firma, sin reiniciar.")));

    folderProblem =
        Bindings.createStringBinding(
            () ->
                !besideOriginal.get() && outputFolder.get() == null
                    ? tr("Elija la carpeta donde guardar los firmados.")
                    : "",
            besideOriginal,
            outputFolder);
    suffixProblem =
        Bindings.createStringBinding(() -> Settings.suffixProblem(suffix.get()).orElse(""), suffix);
    timestampProblem =
        Bindings.createStringBinding(
            () ->
                sinpeTimestamps.get()
                    ? ""
                    : Settings.timestampAuthorityProblem(customTimestampAuthority.get()).orElse(""),
            sinpeTimestamps,
            customTimestampAuthority);
    proxyProblem =
        Bindings.createStringBinding(
            () ->
                useProxy.get()
                    ? Settings.proxyProblem(proxyHost.get(), proxyPort.get()).orElse("")
                    : "",
            useProxy,
            proxyHost,
            proxyPort);
    example =
        Bindings.createStringBinding(
            () ->
                translate(EXAMPLE_NAME)
                    + ".pdf  →  "
                    + translate(EXAMPLE_NAME)
                    + (suffixProblem.get().isEmpty() ? suffix.get() : "…")
                    + ".pdf",
            suffix,
            suffixProblem);
    valid =
        folderProblem
            .isEmpty()
            .and(suffixProblem.isEmpty())
            .and(timestampProblem.isEmpty())
            .and(proxyProblem.isEmpty());
    dirty =
        Bindings.createBooleanBinding(
            () -> draft().map(draft -> !draft.equals(saved.get())).orElse(true),
            saved,
            besideOriginal,
            outputFolder,
            suffix,
            sinpeTimestamps,
            customTimestampAuthority,
            theme,
            keepHistory,
            language,
            pkcs11Library,
            useProxy,
            proxyHost,
            proxyPort,
            valid);
    canSave = valid.and(dirty).and(working.not());
  }

  /** Guarda el borrador y lo aplica. */
  public void save() {
    Optional<Settings> draft = draft();
    if (draft.isEmpty() || working.get()) {
      return;
    }
    Settings next = draft.get();
    working.set(true);
    status.set(Status.working(tr("Guardando los ajustes…")));
    executor.run(
        () -> {
          store.save(next);
          return next;
        },
        applied -> {
          working.set(false);
          saved.set(applied);
          show(applied);
          status.set(Status.success(tr("Ajustes guardados. Se aplican desde la próxima firma.")));
        },
        error -> {
          working.set(false);
          status.set(
              Status.error(tr("No se pudieron guardar los ajustes: %s", Status.messageOf(error))));
        });
  }

  /** Descarta el borrador y vuelve a mostrar los ajustes guardados. */
  public void discard() {
    show(saved.get());
    status.set(Status.info(tr("Se descartaron los cambios.")));
  }

  /** Llena el borrador con los valores de fábrica; quedan sin guardar hasta {@link #save()}. */
  public void restoreDefaults() {
    show(Settings.defaults());
    status.set(Status.info(tr("Valores de fábrica listos. Guarde para aplicarlos.")));
  }

  /** {@return los ajustes del borrador, o vacío si alguno no es válido} */
  public Optional<Settings> draft() {
    if (!Settings.suffixProblem(suffix.get()).isEmpty()) {
      return Optional.empty();
    }
    if (!besideOriginal.get() && (outputFolder.get() == null || !outputFolder.get().isAbsolute())) {
      return Optional.empty();
    }
    URI timestampAuthority;
    if (sinpeTimestamps.get()) {
      timestampAuthority = Settings.SINPE_TSA;
    } else if (Settings.timestampAuthorityProblem(customTimestampAuthority.get()).isEmpty()) {
      timestampAuthority = URI.create(customTimestampAuthority.get().strip());
    } else {
      return Optional.empty();
    }
    Optional<Settings.Proxy> proxy = Optional.empty();
    if (useProxy.get()) {
      if (Settings.proxyProblem(proxyHost.get(), proxyPort.get()).isPresent()) {
        return Optional.empty();
      }
      proxy =
          Optional.of(
              new Settings.Proxy(
                  proxyHost.get().strip(), Integer.parseInt(proxyPort.get().strip())));
    }
    return Optional.of(
        new Settings(
            besideOriginal.get() ? Optional.empty() : Optional.of(outputFolder.get()),
            suffix.get(),
            timestampAuthority,
            Objects.requireNonNullElse(theme.get(), Settings.Theme.SYSTEM),
            keepHistory.get(),
            Objects.requireNonNullElse(language.get(), Settings.LanguageChoice.SYSTEM),
            Optional.ofNullable(pkcs11Library.get()).filter(Path::isAbsolute),
            proxy));
  }

  private void show(Settings settings) {
    besideOriginal.set(settings.outputFolder().isEmpty());
    outputFolder.set(settings.outputFolder().orElse(null));
    suffix.set(settings.signedSuffix());
    sinpeTimestamps.set(settings.usesSinpeTimestamps());
    customTimestampAuthority.set(
        settings.usesSinpeTimestamps() ? "" : settings.timestampAuthority().toString());
    theme.set(settings.theme());
    keepHistory.set(settings.keepHistory());
    language.set(settings.language());
    pkcs11Library.set(settings.pkcs11Library().orElse(null));
    useProxy.set(settings.proxy().isPresent());
    proxyHost.set(settings.proxy().map(Settings.Proxy::host).orElse(""));
    proxyPort.set(settings.proxy().map(proxy -> Integer.toString(proxy.port())).orElse(""));
  }

  /** {@return ajustes guardados y vigentes} */
  public ReadOnlyObjectProperty<Settings> savedProperty() {
    return saved.getReadOnlyProperty();
  }

  /** {@return si los firmados se guardan junto al original} */
  public BooleanProperty besideOriginalProperty() {
    return besideOriginal;
  }

  /** {@return carpeta elegida para los firmados} */
  public ObjectProperty<Path> outputFolderProperty() {
    return outputFolder;
  }

  /** {@return sufijo del nombre del firmado} */
  public StringProperty suffixProperty() {
    return suffix;
  }

  /** {@return si se usa la TSA SINPE} */
  public BooleanProperty sinpeTimestampsProperty() {
    return sinpeTimestamps;
  }

  /** {@return dirección de otra TSA} */
  public StringProperty customTimestampAuthorityProperty() {
    return customTimestampAuthority;
  }

  /** {@return tema de colores} */
  public ObjectProperty<Settings.Theme> themeProperty() {
    return theme;
  }

  /** {@return librería PKCS#11 del controlador de la tarjeta, o nula para el almacén de Windows} */
  public ObjectProperty<Path> pkcs11LibraryProperty() {
    return pkcs11Library;
  }

  /** {@return si las consultas de red salen por un proxy} */
  public BooleanProperty useProxyProperty() {
    return useProxy;
  }

  /** {@return nombre o dirección IP del proxy} */
  public StringProperty proxyHostProperty() {
    return proxyHost;
  }

  /** {@return puerto del proxy, como texto} */
  public StringProperty proxyPortProperty() {
    return proxyPort;
  }

  /** {@return problema con el proxy, o texto vacío} */
  public StringBinding proxyProblemBinding() {
    return proxyProblem;
  }

  /** {@return idioma de la interfaz} */
  public ObjectProperty<Settings.LanguageChoice> languageProperty() {
    return language;
  }

  /** {@return si se anota cada firma en el historial} */
  public BooleanProperty keepHistoryProperty() {
    return keepHistory;
  }

  /** {@return problema con la carpeta, o texto vacío} */
  public StringBinding folderProblemBinding() {
    return folderProblem;
  }

  /** {@return problema con el sufijo, o texto vacío} */
  public StringBinding suffixProblemBinding() {
    return suffixProblem;
  }

  /** {@return problema con la TSA, o texto vacío} */
  public StringBinding timestampProblemBinding() {
    return timestampProblem;
  }

  /** {@return ejemplo del nombre del firmado} */
  public StringBinding exampleBinding() {
    return example;
  }

  /** {@return si el borrador difiere de lo guardado} */
  public BooleanBinding dirtyBinding() {
    return dirty;
  }

  /** {@return si se puede guardar} */
  public BooleanBinding canSaveBinding() {
    return canSave;
  }

  /** {@return mensaje de estado} */
  public ObjectProperty<Status> statusProperty() {
    return status;
  }
}
