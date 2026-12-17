package io.github.keynercm.firmador.ui.viewmodel;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;
import static io.github.keynercm.firmador.ui.i18n.Texts.translatable;
import static io.github.keynercm.firmador.ui.i18n.Texts.translate;

import io.github.keynercm.firmador.domain.SigningRecord;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.UiServices;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;

/**
 * Historial de firmas (RF-11): lista con búsqueda y, por cada firma, si el archivo firmado sigue
 * igual, cambió o ya no está.
 */
public final class HistoryViewModel {

  /** Estado del archivo firmado comparado con el resumen anotado al firmarlo. */
  public enum FileState {
    /** Todavía se está revisando. */
    CHECKING(translatable("Revisando…")),
    /** El archivo tiene el mismo SHA-256 que al firmarlo. */
    INTACT(translatable("Sin cambios desde la firma")),
    /** El archivo cambió; por ejemplo, se le agregó otra firma o se amplió a largo plazo. */
    CHANGED(translatable("Cambió después de firmarlo (otra firma, ampliación o edición)")),
    /** El archivo ya no está en esa ruta. */
    MISSING(translatable("No se encuentra en esa ruta"));

    private final String description;

    FileState(String description) {
      this.description = description;
    }

    /** {@return descripción para el usuario} */
    public String description() {
      return translate(description);
    }
  }

  /** Una fila del historial. */
  public static final class Row {
    private final SigningRecord record;
    private final ObjectProperty<FileState> state = new SimpleObjectProperty<>(FileState.CHECKING);

    Row(SigningRecord record) {
      this.record = record;
    }

    /** {@return la firma anotada} */
    public SigningRecord record() {
      return record;
    }

    /** {@return ruta del documento firmado} */
    public Path signedPath() {
      return Path.of(record.signedPath());
    }

    /** {@return estado del archivo firmado} */
    public ReadOnlyObjectProperty<FileState> stateProperty() {
      return state;
    }
  }

  /** Firmas recientes que se muestran en la pantalla de inicio. */
  public static final int RECENT_COUNT = 5;

  private final UiServices services;
  private final UiExecutor executor;
  private final ObservableList<Row> rows = FXCollections.observableArrayList();
  private final FilteredList<Row> visible = new FilteredList<>(rows, row -> true);
  private final ObservableList<Row> recent = FXCollections.observableArrayList();
  private final StringProperty search = new SimpleStringProperty("");
  private final ObjectProperty<Status> status = new SimpleObjectProperty<>();
  private final BooleanProperty busy = new SimpleBooleanProperty();
  private final ReadOnlyBooleanWrapper enabled = new ReadOnlyBooleanWrapper(true);
  private final StringBinding summary;
  private final AtomicInteger generation = new AtomicInteger();

  /**
   * Crea el ViewModel; el historial se lee con {@link #refresh()}.
   *
   * @param services servicios de la interfaz
   * @param executor ejecutor para leer y revisar archivos en segundo plano
   */
  public HistoryViewModel(UiServices services, UiExecutor executor) {
    this.services = Objects.requireNonNull(services, "services");
    this.executor = Objects.requireNonNull(executor, "executor");
    search.addListener((observable, previous, next) -> visible.setPredicate(this::matches));
    rows.addListener(
        (javafx.beans.InvalidationListener)
            observable -> recent.setAll(rows.subList(0, Math.min(RECENT_COUNT, rows.size()))));
    summary =
        Bindings.createStringBinding(
            () -> {
              if (rows.isEmpty()) {
                return tr("Todavía no hay firmas anotadas.");
              }
              String total = rows.size() == 1 ? tr("1 firma") : tr("%d firmas", rows.size());
              return visible.size() == rows.size() ? total : tr("%d de %s", visible.size(), total);
            },
            rows,
            visible);
    status.set(
        Status.info(tr("Solo se anotan el nombre, la ruta y el SHA-256; nunca el documento.")));
  }

  /** Lee el historial y revisa en segundo plano si cada archivo firmado sigue igual. */
  public void refresh() {
    int current = generation.incrementAndGet();
    enabled.set(services.settings().current().keepHistory());
    busy.set(true);
    executor.run(
        () -> services.history().entries(),
        records -> {
          if (current != generation.get()) {
            return;
          }
          rows.setAll(records.stream().map(Row::new).toList());
          busy.set(false);
          check(List.copyOf(rows), current);
        },
        error -> {
          // Un error de una lectura vieja no pisa el resultado de la más reciente.
          if (current != generation.get()) {
            return;
          }
          busy.set(false);
          status.set(Status.error(tr("No se pudo leer el historial: %s", Status.messageOf(error))));
        });
  }

  private void check(List<Row> toCheck, int current) {
    if (toCheck.isEmpty()) {
      return;
    }
    executor.runInBackground(
        () -> {
          for (Row row : toCheck) {
            if (current != generation.get()) {
              break;
            }
            FileState state = stateOf(row.record());
            executor.onUi(() -> row.state.set(state));
          }
          return null;
        },
        ignored -> {},
        error -> {});
  }

  private FileState stateOf(SigningRecord record) {
    try {
      String sha256 = services.files().sha256(Path.of(record.signedPath()));
      // Comparación en tiempo constante; no es un secreto, pero así no hay excepciones que
      // justificar.
      return MessageDigest.isEqual(
              sha256.getBytes(StandardCharsets.US_ASCII),
              record.sha256().getBytes(StandardCharsets.US_ASCII))
          ? FileState.INTACT
          : FileState.CHANGED;
    } catch (NoSuchFileException | InvalidPathException e) {
      return FileState.MISSING;
    } catch (IOException | RuntimeException e) {
      // Ilegible o demasiado grande: no se puede afirmar que siga igual.
      return FileState.CHANGED;
    }
  }

  /**
   * Quita una firma del historial; el documento no se toca.
   *
   * @param row la fila
   */
  public void remove(Row row) {
    executor.run(
        () -> {
          services.history().remove(row.record());
          return row;
        },
        removed -> {
          rows.remove(removed);
          status.set(Status.success(tr("Se quitó del historial; el documento no se tocó.")));
        },
        error -> status.set(Status.error(tr("No se pudo quitar: %s", Status.messageOf(error)))));
  }

  /** Borra todo el historial; los documentos no se tocan. */
  public void clear() {
    executor.run(
        () -> {
          services.history().clear();
          return null;
        },
        ignored -> {
          generation.incrementAndGet();
          rows.clear();
          status.set(Status.success(tr("Historial borrado. Los documentos no se tocaron.")));
        },
        error -> status.set(Status.error(tr("No se pudo borrar: %s", Status.messageOf(error)))));
  }

  private boolean matches(Row row) {
    String wanted = search.get() == null ? "" : search.get().strip().toLowerCase(Locale.ROOT);
    if (wanted.isEmpty()) {
      return true;
    }
    SigningRecord record = row.record();
    return (record.documentName() + "\n" + record.signer() + "\n" + record.signedPath())
        .toLowerCase(Locale.ROOT)
        .contains(wanted);
  }

  /**
   * Fecha y hora de una firma en la zona horaria del equipo.
   *
   * @param row la fila
   * @return por ejemplo «12/12/2026 09:00»
   */
  public String when(Row row) {
    return DateTimeFormatter.ofPattern(tr("dd/MM/yyyy HH:mm"), Locale.ROOT)
        .format(row.record().signedAt().atZone(services.clock().getZone()));
  }

  /** {@return las últimas firmas, sin filtrar, para la pantalla de inicio} */
  public ObservableList<Row> recent() {
    return recent;
  }

  /** {@return filas que cumplen la búsqueda, de la más reciente a la más antigua} */
  public ObservableList<Row> rows() {
    return visible;
  }

  /** {@return texto de búsqueda: nombre, firmante o carpeta} */
  public StringProperty searchProperty() {
    return search;
  }

  /** {@return resumen: cuántas firmas hay y cuántas se muestran} */
  public StringBinding summaryBinding() {
    return summary;
  }

  /** {@return si el historial está activado en Ajustes} */
  public ReadOnlyBooleanProperty enabledProperty() {
    return enabled.getReadOnlyProperty();
  }

  /** {@return si se está leyendo el historial} */
  public BooleanProperty busyProperty() {
    return busy;
  }

  /** {@return mensaje de estado} */
  public ObjectProperty<Status> statusProperty() {
    return status;
  }
}
