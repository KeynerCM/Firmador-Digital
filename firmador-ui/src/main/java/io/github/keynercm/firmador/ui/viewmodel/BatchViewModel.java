package io.github.keynercm.firmador.ui.viewmodel;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;
import static io.github.keynercm.firmador.ui.i18n.Texts.translatable;
import static io.github.keynercm.firmador.ui.i18n.Texts.translate;

import io.github.keynercm.firmador.application.BatchDocuments;
import io.github.keynercm.firmador.application.BatchItemResult;
import io.github.keynercm.firmador.application.BatchSettings;
import io.github.keynercm.firmador.application.SignBatchUseCase;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.RelativeStampPosition;
import io.github.keynercm.firmador.domain.RelativeStampPosition.Anchor;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.TokenException;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.UiServices;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * Estado y acciones de la firma por lotes (RF-07): lista de documentos con el estado de cada uno,
 * posición del sello común y avance.
 *
 * <p>El certificado, la plantilla, el cargo, el motivo y el lugar se comparten con la pantalla de
 * firma, así que se eligen una sola vez.
 */
public final class BatchViewModel {

  /** Estado de un documento del lote. */
  public enum EntryState {
    /** Todavía no se firma. */
    PENDING(translatable("En espera")),
    /** Se está firmando. */
    SIGNING(translatable("Firmando…")),
    /** Firmado y verificado. */
    SIGNED(translatable("Firmado")),
    /** No se pudo firmar. */
    FAILED(translatable("No se firmó"));

    private final String description;

    EntryState(String description) {
      this.description = description;
    }

    /** {@return descripción para el usuario} */
    public String description() {
      return translate(description);
    }
  }

  /** Documento del lote. */
  public static final class Entry {
    private final Path path;
    private final ReadOnlyObjectWrapper<EntryState> state =
        new ReadOnlyObjectWrapper<>(EntryState.PENDING);
    private final ReadOnlyObjectWrapper<String> detail = new ReadOnlyObjectWrapper<>("");

    Entry(Path path) {
      this.path = path;
    }

    /** {@return archivo del documento} */
    public Path path() {
      return path;
    }

    /** {@return nombre del archivo} */
    public String name() {
      return String.valueOf(path.getFileName());
    }

    /** {@return estado del documento} */
    public ReadOnlyObjectProperty<EntryState> stateProperty() {
      return state.getReadOnlyProperty();
    }

    /** {@return dónde quedó o por qué falló} */
    public ReadOnlyObjectProperty<String> detailProperty() {
      return detail.getReadOnlyProperty();
    }

    void update(EntryState next, String text) {
      state.set(next);
      detail.set(text);
    }
  }

  private final UiServices services;
  private final UiExecutor executor;
  private final SignViewModel sign;
  private final ObservableList<Entry> entries = FXCollections.observableArrayList();
  private final BooleanProperty visibleStamp = new SimpleBooleanProperty(true);
  private final ObjectProperty<Anchor> anchor = new SimpleObjectProperty<>(Anchor.BOTTOM_RIGHT);
  private final BooleanProperty lastPage = new SimpleBooleanProperty(true);
  private final BooleanProperty busy = new SimpleBooleanProperty(false);
  private final IntegerProperty done = new SimpleIntegerProperty(0);
  private final ObjectProperty<Status> status =
      new SimpleObjectProperty<>(
          new Status(
              Status.Kind.IDLE, tr("Agregue los PDF que quiere firmar con el mismo sello.")));
  private final ObjectProperty<Path> outputFolder = new SimpleObjectProperty<>();
  private final ObjectProperty<Path> destination = new SimpleObjectProperty<>();
  private final AtomicBoolean cancelRequested = new AtomicBoolean(false);
  private final BooleanBinding canStart;

  /**
   * Crea el ViewModel.
   *
   * @param services casos de uso y servicios
   * @param executor ejecutor del trabajo en segundo plano
   * @param sign pantalla de firma, con la que se comparten certificado, plantilla y detalles
   */
  public BatchViewModel(UiServices services, UiExecutor executor, SignViewModel sign) {
    this.services = Objects.requireNonNull(services, "services");
    this.executor = Objects.requireNonNull(executor, "executor");
    this.sign = Objects.requireNonNull(sign, "sign");
    this.canStart =
        Bindings.isNotEmpty(entries).and(sign.selectedKeyProperty().isNotNull()).and(busy.not());
  }

  /**
   * Agrega documentos al lote; ignora los que no son PDF, los repetidos y los que pasan del máximo.
   *
   * @param paths archivos elegidos o soltados
   */
  public void addFiles(List<Path> paths) {
    if (busy.get()) {
      return;
    }
    int ignored = 0;
    for (Path path : paths) {
      boolean pdf = String.valueOf(path.getFileName()).toLowerCase(Locale.ROOT).endsWith(".pdf");
      boolean repeated = entries.stream().anyMatch(entry -> entry.path().equals(path));
      if (!pdf || repeated || entries.size() >= SignBatchUseCase.MAX_DOCUMENTS) {
        ignored++;
      } else {
        entries.add(new Entry(path));
      }
    }
    outputFolder.set(null);
    done.set(0);
    status.set(
        ignored == 0
            ? Status.info(tr("%d documentos en el lote.", entries.size()))
            : Status.info(
                tr(
                    "%d documentos en el lote. Se omitieron %d archivos que no son PDF, ya estaban o"
                        + " pasaban del máximo de %d.",
                    entries.size(), ignored, SignBatchUseCase.MAX_DOCUMENTS)));
  }

  /**
   * Quita un documento del lote.
   *
   * @param entry documento
   */
  public void remove(Entry entry) {
    if (!busy.get()) {
      entries.remove(entry);
    }
  }

  /** Vacía el lote. */
  public void clear() {
    if (!busy.get()) {
      entries.clear();
      done.set(0);
      outputFolder.set(null);
      status.set(new Status(Status.Kind.IDLE, tr("Agregue los PDF que quiere firmar.")));
    }
  }

  /** Firma todos los documentos del lote. */
  public void start() {
    if (!canStart.get()) {
      return;
    }
    SigningKey chosen = sign.selectedKeyProperty().get();
    List<Entry> items = List.copyOf(entries);
    items.forEach(entry -> entry.update(EntryState.PENDING, ""));
    items.getFirst().update(EntryState.SIGNING, "");
    Optional<StampTemplate> template =
        visibleStamp.get() ? Optional.of(sign.templateProperty().get()) : Optional.empty();
    double width = sign.stampWidthProperty().get();
    double height = template.map(t -> width / t.aspectRatio()).orElse(width / 3);
    RelativeStampPosition position =
        RelativeStampPosition.anchored(anchor.get(), 1, lastPage.get(), width, height);
    cancelRequested.set(false);
    done.set(0);
    busy.set(true);
    status.set(
        Status.working(tr("Firmando %d documentos… revise la ventana del PIN.", items.size())));
    // Lo que el hilo de fondo necesita se toma ahora: las propiedades de JavaFX solo se leen en el
    // hilo de la interfaz.
    Optional<String> reason = optional(sign.reasonProperty().get());
    Optional<String> location = optional(sign.locationProperty().get());
    Optional<String> jobTitle = optional(sign.positionProperty().get());
    Path folder = destination.get();
    executor.run(
        () -> {
          try (SignatureToken token = services.tokens().open()) {
            SigningKey key = sameKey(services.listSigningKeys().usableKeys(token), chosen);
            BatchSettings settings =
                new BatchSettings(key, reason, location, template, position, jobTitle);
            return services
                .signBatch()
                .signAll(
                    items,
                    new FileBatch(key, folder),
                    settings,
                    token,
                    (count, total, result) -> executor.onUi(() -> progress(items, count, result)),
                    cancelRequested::get);
          }
        },
        results -> finish(items, results),
        error -> {
          items.stream()
              .filter(entry -> entry.stateProperty().get() == EntryState.SIGNING)
              .forEach(entry -> entry.update(EntryState.PENDING, ""));
          if (error instanceof TokenException) {
            sign.forgetKeys();
          }
          busy.set(false);
          status.set(Status.error(Status.messageOf(error)));
        });
  }

  /** Pide detener el lote después del documento en curso. */
  public void cancel() {
    if (busy.get()) {
      cancelRequested.set(true);
      status.set(Status.working(tr("Cancelando: se detiene al terminar el documento en curso…")));
    }
  }

  private void progress(List<Entry> items, int count, BatchItemResult result) {
    Entry entry = items.get(count - 1);
    if (result.isSigned()) {
      entry.update(EntryState.SIGNED, result.output().map(BatchViewModel::fileName).orElse(""));
      result.output().map(Path::of).map(Path::getParent).ifPresent(outputFolder::set);
    } else {
      entry.update(EntryState.FAILED, result.error().orElse(""));
    }
    done.set(count);
    if (count < items.size() && !cancelRequested.get()) {
      items.get(count).update(EntryState.SIGNING, "");
    }
  }

  private void finish(List<Entry> items, List<BatchItemResult> results) {
    busy.set(false);
    if (results.stream().anyMatch(BatchItemResult::cardProblem)) {
      // El lote se detuvo por la tarjeta: las llaves leídas ya no sirven.
      sign.forgetKeys();
    }
    long signed = results.stream().filter(BatchItemResult::isSigned).count();
    items.stream()
        .skip(results.size())
        .forEach(entry -> entry.update(EntryState.PENDING, tr("No se firmó: el lote se canceló.")));
    if (signed == items.size()) {
      status.set(
          Status.success(
              tr(
                  "%d de %d documentos firmados (PAdES-BASELINE-LTA verificado).",
                  signed, items.size())));
    } else if (results.size() < items.size() && cancelRequested.get()) {
      status.set(
          Status.info(
              tr("%d de %d documentos firmados. El lote se canceló.", signed, items.size())));
    } else {
      status.set(
          Status.error(
              tr(
                  "%d de %d documentos firmados. Revise los que no se firmaron.",
                  signed, items.size())));
    }
  }

  private static String fileName(String output) {
    return String.valueOf(Path.of(output).getFileName());
  }

  private static SigningKey sameKey(List<SigningKey> available, SigningKey chosen) {
    return available.stream()
        .filter(key -> key.id().equals(chosen.id()))
        .findFirst()
        .orElseThrow(() ->
            new SigningException(
                tr("El certificado elegido ya no está disponible. Vuelva a leer la tarjeta.")));
  }

  private static Optional<String> optional(String text) {
    return text == null || text.isBlank() ? Optional.empty() : Optional.of(text.strip());
  }

  /** Lee cada documento del disco y guarda el firmado junto al original. */
  private final class FileBatch implements BatchDocuments<Entry> {
    private final SigningKey key;
    private final Path folder;

    FileBatch(SigningKey key, Path folder) {
      this.key = key;
      this.folder = folder;
    }

    @Override
    public String name(Entry item) {
      return item.name();
    }

    @Override
    public PdfDocument read(Entry item) throws IOException {
      return services.files().read(item.path());
    }

    @Override
    public String write(Entry item, PdfDocument signed) throws IOException {
      Path target =
          folder == null
              ? services.files().signedPathFor(item.path())
              : services.files().signedPathIn(folder, item.path());
      services.files().writeNew(target, signed);
      HistoryNotes.note(services, item.path(), target, signed, key);
      return target.toString();
    }
  }

  /** {@return carpeta elegida para los firmados; vacía para guardarlos junto a cada original} */
  public ObjectProperty<Path> destinationProperty() {
    return destination;
  }

  /** {@return documentos del lote} */
  public ObservableList<Entry> entries() {
    return entries;
  }

  /** {@return si las firmas llevan sello visible} */
  public BooleanProperty visibleStampProperty() {
    return visibleStamp;
  }

  /** {@return posición del sello en la página} */
  public ObjectProperty<Anchor> anchorProperty() {
    return anchor;
  }

  /** {@return si el sello va en la última página (si no, en la primera)} */
  public BooleanProperty lastPageProperty() {
    return lastPage;
  }

  /** {@return si hay un lote en curso} */
  public BooleanProperty busyProperty() {
    return busy;
  }

  /** {@return documentos terminados en el lote en curso o el último} */
  public IntegerProperty doneProperty() {
    return done;
  }

  /** {@return mensaje de estado} */
  public ObjectProperty<Status> statusProperty() {
    return status;
  }

  /** {@return carpeta donde quedaron los firmados} */
  public ObjectProperty<Path> outputFolderProperty() {
    return outputFolder;
  }

  /** {@return si se puede iniciar el lote} */
  public BooleanBinding canStartBinding() {
    return canStart;
  }

  /** {@return pantalla de firma con la que se comparten certificado y sello} */
  public SignViewModel sign() {
    return sign;
  }
}
