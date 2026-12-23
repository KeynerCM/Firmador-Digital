package io.github.keynercm.firmador.ui.viewmodel;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.ActiveContent;
import io.github.keynercm.firmador.domain.PageSize;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.domain.TokenException;
import io.github.keynercm.firmador.domain.VisibleStamp;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.UiServices;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * Estado y acciones de la pantalla de firma: documento, página, certificado, sello y resultado.
 *
 * <p>No depende de controles de JavaFX, solo de sus propiedades observables, así que se prueba sin
 * pantalla.
 */
public final class SignViewModel {

  /** Margen predeterminado del sello respecto del borde de la página, en puntos. */
  static final double DEFAULT_MARGIN = 36;

  /** Ancho mínimo del sello, en puntos, para que siga siendo legible. */
  public static final double MIN_STAMP_WIDTH = 60;

  /** Posiciones rápidas del sello en la página. */
  public enum StampCorner {
    /** Abajo a la derecha, donde suelen ir las firmas. */
    BOTTOM_RIGHT,
    /** Abajo a la izquierda. */
    BOTTOM_LEFT,
    /** Arriba a la derecha. */
    TOP_RIGHT,
    /** Centrado en la página. */
    CENTER
  }

  private final UiServices services;
  private final UiExecutor executor;

  private final ObjectProperty<Path> documentPath = new SimpleObjectProperty<>();
  private final ObjectProperty<PdfDocument> document = new SimpleObjectProperty<>();
  private final ObservableList<PageSize> pages = FXCollections.observableArrayList();
  private final ObjectProperty<Set<ActiveContent>> activeContent =
      new SimpleObjectProperty<>(Set.of());
  private final IntegerProperty currentPage = new SimpleIntegerProperty(1);

  private final ObservableList<SigningKey> keys = FXCollections.observableArrayList();
  private final ObjectProperty<SigningKey> selectedKey = new SimpleObjectProperty<>();

  /**
   * Tarjeta de la última lectura, abierta, si el dispositivo lo permite ({@link
   * SignatureToken#reusable()}): firmar con ella no vuelve a recorrer el almacén de certificados.
   */
  private final AtomicReference<SignatureToken> openCard = new AtomicReference<>();

  private final BooleanProperty visibleStamp = new SimpleBooleanProperty(true);
  private final ObjectProperty<StampTemplate> template = new SimpleObjectProperty<>();
  private final IntegerProperty stampPage = new SimpleIntegerProperty(1);
  private final DoubleProperty stampX = new SimpleDoubleProperty();
  private final DoubleProperty stampY = new SimpleDoubleProperty();
  private final DoubleProperty stampWidth = new SimpleDoubleProperty();

  private final StringProperty position = new SimpleStringProperty("");
  private final StringProperty reason = new SimpleStringProperty("");
  private final StringProperty location = new SimpleStringProperty("");

  private final BooleanProperty busy = new SimpleBooleanProperty(false);
  private final ObjectProperty<Status> status = new SimpleObjectProperty<>(Status.idle());
  private final ObjectProperty<Path> lastSigned = new SimpleObjectProperty<>();

  private final BooleanBinding canSign;

  /** Si el usuario ya eligió una plantilla; entonces no se reemplaza por la recordada. */
  private boolean templateChosen;

  /**
   * Crea el ViewModel.
   *
   * @param services casos de uso y servicios
   * @param executor ejecutor del trabajo en segundo plano
   */
  public SignViewModel(UiServices services, UiExecutor executor) {
    this.services = Objects.requireNonNull(services, "services");
    this.executor = Objects.requireNonNull(executor, "executor");
    this.template.set(services.templates().defaultTemplate());
    this.stampWidth.set(template.get().width());
    this.canSign = document.isNotNull().and(selectedKey.isNotNull()).and(busy.not());
    this.template.addListener((observable, previous, next) -> resetStampWidth());
    this.template.addListener((observable, previous, next) -> rememberTemplate(next));
    restoreLastTemplate();
  }

  /**
   * Vuelve a elegir la última plantilla guardada que usó el usuario, si todavía existe y no eligió
   * otra mientras se buscaba.
   */
  private void restoreLastTemplate() {
    executor.run(
        () -> {
          Optional<String> name = services.templates().lastUsed();
          if (name.isEmpty()) {
            return Optional.<StampTemplate>empty();
          }
          return services.templates().saved().stream()
              .filter(saved -> saved.name().equals(name.get()))
              .findFirst();
        },
        found ->
            found.ifPresent(saved -> {
              if (!templateChosen) {
                template.set(saved);
              }
            }),
        error -> {
          // Si no se puede leer, se sigue con la predeterminada.
        });
  }

  private void rememberTemplate(StampTemplate chosen) {
    templateChosen = true;
    if (chosen == null) {
      return;
    }
    String name = chosen.name();
    executor.run(
        () -> {
          services.templates().rememberLastUsed(name);
          return name;
        },
        remembered -> {},
        error -> {
          // Recordarla es una comodidad: si falla, la firma no se ve afectada.
        });
  }

  /**
   * Abre un PDF y coloca el sello abajo a la derecha de la última página.
   *
   * @param path archivo PDF
   */
  public void openDocument(Path path) {
    startWork(tr("Abriendo el documento…"));
    executor.run(
        () -> {
          PdfDocument loaded = services.files().read(path);
          return new Opened(
              loaded,
              services.preview().pageSizes(loaded),
              services.contentInspector().inspect(loaded));
        },
        opened -> {
          documentPath.set(path);
          document.set(opened.document());
          pages.setAll(opened.pages());
          activeContent.set(opened.activeContent());
          currentPage.set(1);
          lastSigned.set(null);
          stampPage.set(opened.pages().size());
          placeStampAtDefault();
          finish(
              Status.info(tr("%s · %d páginas", opened.document().name(), opened.pages().size())));
        },
        this::fail);
  }

  /** Lee los certificados de firma vigentes de la tarjeta. */
  public void readCard() {
    startWork(tr("Leyendo la tarjeta…"));
    executor.run(
        () -> {
          SignatureToken token = services.tokens().open();
          boolean kept = false;
          try {
            List<SigningKey> found = services.listSigningKeys().usableKeys(token);
            if (token.reusable() && !found.isEmpty()) {
              keepOpen(token);
              kept = true;
            }
            return found;
          } finally {
            if (!kept) {
              token.close();
            }
          }
        },
        found -> {
          SigningKey previous = selectedKey.get();
          keys.setAll(found);
          selectedKey.set(
              found.stream()
                  .filter(key -> previous != null && key.id().equals(previous.id()))
                  .findFirst()
                  .orElse(found.isEmpty() ? null : found.getFirst()));
          finish(
              found.isEmpty()
                  ? Status.error(tr("No se encontraron certificados de firma vigentes."))
                  : Status.info(tr("Certificado de firma listo.")));
        },
        this::fail);
  }

  /** Firma el documento y lo guarda junto al original con el sufijo -firmado. */
  public void sign() {
    sign(null);
  }

  /**
   * Ruta sugerida para guardar el documento firmado: junto al original, con un nombre libre.
   *
   * @return la ruta sugerida, o {@code null} si no hay documento
   */
  public Path suggestedSignedPath() {
    Path source = documentPath.get();
    return source == null ? null : services.files().signedPathFor(source);
  }

  /**
   * Firma el documento y lo guarda donde eligió el usuario.
   *
   * @param chosenTarget archivo elegido en el diálogo de guardar; {@code null} para guardarlo junto
   *     al original con el sufijo -firmado
   */
  public void sign(Path chosenTarget) {
    if (!canSign.get()) {
      return;
    }
    if (chosenTarget != null && sameFile(chosenTarget, documentPath.get())) {
      status.set(
          Status.error(
              tr("Elija un nombre distinto del documento original: el original no se reemplaza.")));
      return;
    }
    Path source = documentPath.get();
    SigningKey chosen = selectedKey.get();
    SignatureRequest request =
        new SignatureRequest(
            document.get(),
            chosen,
            optional(reason.get()),
            optional(location.get()),
            visibleStamp.get() ? Optional.of(currentStamp()) : Optional.empty());
    startWork(tr("Firmando… revise la ventana del PIN y espere el sello de tiempo."));
    executor.run(
        () -> {
          PdfDocument signed;
          SigningKey key;
          SignatureToken card = openCard.get();
          if (card != null && services.listSigningKeys().isUsable(chosen)) {
            // La tarjeta leída sigue abierta: se firma con ella sin recorrer otra vez el almacén.
            key = chosen;
            signed = services.signDocument().sign(withKey(request, key), card);
          } else {
            try (SignatureToken token = services.tokens().open()) {
              key = sameKey(services.listSigningKeys().usableKeys(token), chosen);
              signed = services.signDocument().sign(withKey(request, key), token);
            }
          }
          Path target =
              chosenTarget == null ? services.files().signedPathFor(source) : chosenTarget;
          if (chosenTarget == null) {
            services.files().writeNew(target, signed);
          } else {
            services.files().writeChosen(target, signed);
          }
          return new Saved(target, HistoryNotes.note(services, source, target, signed, key));
        },
        saved -> {
          lastSigned.set(saved.target());
          finish(
              Status.success(
                  saved.noted()
                      ? tr(
                          "Documento firmado (PAdES-BASELINE-LTA verificado): %s",
                          saved.target().getFileName())
                      : tr(
                          "Documento firmado (PAdES-BASELINE-LTA verificado): %s. No se pudo"
                              + " anotar en el historial.",
                          saved.target().getFileName())));
        },
        this::fail);
  }

  /** Documento firmado ya guardado y si quedó anotado en el historial. */
  private record Saved(Path target, boolean noted) {}

  /**
   * Mueve el sello, sin dejar que se salga de la página.
   *
   * @param x distancia al borde izquierdo, en puntos
   * @param y distancia al borde superior, en puntos
   */
  public void moveStamp(double x, double y) {
    PageSize page = pageSize(stampPage.get());
    if (page == null) {
      return;
    }
    double maxX = Math.max(0, page.width() - stampWidth.get());
    double maxY = Math.max(0, page.height() - stampHeight());
    stampX.set(clamp(x, 0, maxX));
    stampY.set(clamp(y, 0, maxY));
  }

  /**
   * Mueve el sello a otra página y posición, sin dejar que se salga de ella.
   *
   * @param page número de página, desde 1
   * @param x distancia al borde izquierdo, en puntos
   * @param y distancia al borde superior, en puntos
   */
  public void moveStampTo(int page, double x, double y) {
    if (page >= 1 && page <= pages.size()) {
      stampPage.set(page);
      moveStamp(x, y);
    }
  }

  /**
   * Arrastra el sello a una página y posición, atrayéndolo a las guías de alineación cercanas: los
   * márgenes de las posiciones rápidas y el centro de la página.
   *
   * @param page número de página, desde 1
   * @param x distancia deseada al borde izquierdo, en puntos
   * @param y distancia deseada al borde superior, en puntos
   * @param tolerance distancia máxima para atraer el sello a una guía, en puntos; 0 lo deja libre
   * @return la posición final del sello y las guías en las que quedó, para dibujarlas
   */
  public StampGuides dragStampTo(int page, double x, double y, double tolerance) {
    PageSize size = pageSize(page);
    if (size == null) {
      return StampGuides.none(stampX.get(), stampY.get());
    }
    double width = stampWidth.get();
    double height = stampHeight();
    StampGuides snapped =
        StampGuides.snap(size, x, y, width, height, DEFAULT_MARGIN, Math.max(0, tolerance));
    moveStampTo(page, snapped.x(), snapped.y());
    return StampGuides.at(size, stampX.get(), stampY.get(), width, height, DEFAULT_MARGIN);
  }

  /**
   * Centra el sello en un punto de una página, por ejemplo donde el usuario hizo doble clic.
   *
   * @param page número de página, desde 1
   * @param centerX centro horizontal deseado, en puntos
   * @param centerY centro vertical deseado, en puntos
   */
  public void placeStampCenteredAt(int page, double centerX, double centerY) {
    moveStampTo(page, centerX - stampWidth.get() / 2, centerY - stampHeight() / 2);
  }

  /**
   * Coloca el sello en una posición rápida de su página actual.
   *
   * @param corner posición
   */
  public void placeStamp(StampCorner corner) {
    PageSize page = pageSize(stampPage.get());
    if (page == null) {
      return;
    }
    double right = page.width() - stampWidth.get() - DEFAULT_MARGIN;
    double bottom = page.height() - stampHeight() - DEFAULT_MARGIN;
    switch (corner) {
      case BOTTOM_RIGHT -> moveStamp(right, bottom);
      case BOTTOM_LEFT -> moveStamp(DEFAULT_MARGIN, bottom);
      case TOP_RIGHT -> moveStamp(right, DEFAULT_MARGIN);
      case CENTER ->
          moveStamp((page.width() - stampWidth.get()) / 2, (page.height() - stampHeight()) / 2);
    }
  }

  /**
   * Cambia el ancho del sello (el alto sigue la proporción de la plantilla), sin que se salga de la
   * página ni quede ilegible.
   *
   * @param width ancho deseado, en puntos
   */
  public void resizeStamp(double width) {
    PageSize page = pageSize(stampPage.get());
    double max =
        page == null
            ? StampTemplate.MAX_SIZE
            : Math.min(
                Math.min(StampTemplate.MAX_SIZE, page.width()),
                page.height() * template.get().aspectRatio());
    stampWidth.set(clamp(width, MIN_STAMP_WIDTH, Math.max(MIN_STAMP_WIDTH, max)));
    moveStamp(stampX.get(), stampY.get());
  }

  /** Cierra el documento para empezar de nuevo, conservando el certificado y la plantilla. */
  public void closeDocument() {
    documentPath.set(null);
    document.set(null);
    pages.clear();
    activeContent.set(Set.of());
    currentPage.set(1);
    lastSigned.set(null);
    status.set(Status.idle());
  }

  /**
   * Coloca el sello en la página que se está viendo.
   *
   * @param page número de página
   */
  public void moveStampToPage(int page) {
    if (page >= 1 && page <= pages.size()) {
      stampPage.set(page);
      moveStamp(stampX.get(), stampY.get());
    }
  }

  /**
   * Dibuja el sello con los datos del certificado elegido, para mostrarlo sobre la página.
   *
   * @return el sello dibujado
   */
  public RenderedStamp renderStampPreview() {
    return stampPreviewTask().get();
  }

  /**
   * Trabajo que dibuja el sello. Los datos se toman ahora, en el hilo de la interfaz; el trabajo
   * solo dibuja, así que puede correr en segundo plano sin leer propiedades de JavaFX.
   *
   * @return el trabajo
   */
  public Supplier<RenderedStamp> stampPreviewTask() {
    SigningKey key = selectedKey.get();
    StampValues values =
        new StampValues(
            key == null ? tr("Nombre del firmante") : StampValues.displayName(key.subjectName()),
            key == null ? Optional.of("0-0000-0000") : key.holderId().map(StampValues::displayId),
            ZonedDateTime.now(services.clock()),
            optional(position.get()),
            optional(reason.get()),
            optional(location.get()));
    VisibleStamp stamp = currentStamp();
    return () -> services.stampRenderer().render(stamp, values);
  }

  /**
   * Alto del sello en puntos, según el ancho y la proporción de la plantilla.
   *
   * @return el alto
   */
  public double stampHeight() {
    return stampWidth.get() / template.get().aspectRatio();
  }

  private VisibleStamp currentStamp() {
    return new VisibleStamp(
        template.get(),
        new StampPlacement(stampPage.get(), stampX.get(), stampY.get(), stampWidth.get()),
        optional(position.get()));
  }

  private void placeStampAtDefault() {
    PageSize page = pageSize(stampPage.get());
    if (page == null) {
      return;
    }
    stampWidth.set(Math.min(template.get().width(), page.width() - 2 * DEFAULT_MARGIN));
    moveStamp(
        page.width() - stampWidth.get() - DEFAULT_MARGIN,
        page.height() - stampHeight() - DEFAULT_MARGIN);
  }

  private void resetStampWidth() {
    stampWidth.set(template.get().width());
    moveStamp(stampX.get(), stampY.get());
  }

  private PageSize pageSize(int page) {
    return page >= 1 && page <= pages.size() ? pages.get(page - 1) : null;
  }

  static boolean sameFile(Path first, Path second) {
    if (first == null || second == null) {
      return false;
    }
    if (first.toAbsolutePath().normalize().equals(second.toAbsolutePath().normalize())) {
      return true;
    }
    // Rutas distintas pueden ser el mismo archivo: mayúsculas en Windows, enlaces simbólicos o
    // enlaces duros.
    try {
      return Files.exists(first) && Files.exists(second) && Files.isSameFile(first, second);
    } catch (IOException e) {
      return false;
    }
  }

  private static SigningKey sameKey(List<SigningKey> available, SigningKey chosen) {
    return available.stream()
        .filter(key -> key.id().equals(chosen.id()))
        .findFirst()
        .orElseThrow(() ->
            new SigningException(
                tr("El certificado elegido ya no está disponible. Vuelva a leer la tarjeta.")));
  }

  private static SignatureRequest withKey(SignatureRequest request, SigningKey key) {
    return new SignatureRequest(
        request.document(), key, request.reason(), request.location(), request.stamp());
  }

  private void startWork(String message) {
    busy.set(true);
    status.set(Status.working(message));
  }

  private void finish(Status result) {
    busy.set(false);
    status.set(result);
  }

  private void fail(Throwable error) {
    // Si falló la tarjeta (PIN, lector, tarjeta retirada), las llaves leídas ya no sirven: se
    // quitan para que «Firmar» no siga habilitado como si nada y haya que volver a leerla.
    if (error instanceof TokenException) {
      forgetKeys();
    }
    finish(Status.error(Status.messageOf(error)));
  }

  /**
   * Quita las llaves leídas de la tarjeta: tras un problema con ella (PIN, lector, tarjeta
   * retirada) ya no sirven y hay que volver a leerla.
   */
  public void forgetKeys() {
    keys.clear();
    selectedKey.set(null);
    releaseCard();
  }

  /** Cierra la tarjeta que quedó abierta en la última lectura, si la hay. */
  public void releaseCard() {
    SignatureToken card = openCard.getAndSet(null);
    if (card != null) {
      card.close();
    }
  }

  private void keepOpen(SignatureToken token) {
    SignatureToken previous = openCard.getAndSet(token);
    if (previous != null) {
      previous.close();
    }
  }

  private static Optional<String> optional(String text) {
    return text == null || text.isBlank() ? Optional.empty() : Optional.of(text.strip());
  }

  private static double clamp(double value, double min, double max) {
    return Math.max(min, Math.min(max, value));
  }

  private record Opened(
      PdfDocument document, List<PageSize> pages, Set<ActiveContent> activeContent) {}

  // Propiedades para enlazar las vistas.

  /** {@return ruta del documento abierto} */
  public ObjectProperty<Path> documentPathProperty() {
    return documentPath;
  }

  /** {@return documento abierto} */
  public ObjectProperty<PdfDocument> documentProperty() {
    return document;
  }

  /** {@return tamaños de las páginas} */
  public ObservableList<PageSize> pages() {
    return pages;
  }

  /** {@return contenido activo del documento abierto (JavaScript, adjuntos…); vacío si no hay} */
  public ObjectProperty<Set<ActiveContent>> activeContentProperty() {
    return activeContent;
  }

  /** {@return página que se muestra, desde 1} */
  public IntegerProperty currentPageProperty() {
    return currentPage;
  }

  /** {@return certificados de firma disponibles} */
  public ObservableList<SigningKey> keys() {
    return keys;
  }

  /** {@return certificado elegido} */
  public ObjectProperty<SigningKey> selectedKeyProperty() {
    return selectedKey;
  }

  /** {@return si la firma lleva sello visible} */
  public BooleanProperty visibleStampProperty() {
    return visibleStamp;
  }

  /** {@return plantilla del sello} */
  public ObjectProperty<StampTemplate> templateProperty() {
    return template;
  }

  /** {@return página del sello} */
  public IntegerProperty stampPageProperty() {
    return stampPage;
  }

  /** {@return posición horizontal del sello en puntos} */
  public DoubleProperty stampXProperty() {
    return stampX;
  }

  /** {@return posición vertical del sello en puntos (desde arriba)} */
  public DoubleProperty stampYProperty() {
    return stampY;
  }

  /** {@return ancho del sello en puntos} */
  public DoubleProperty stampWidthProperty() {
    return stampWidth;
  }

  /** {@return cargo} */
  public StringProperty positionProperty() {
    return position;
  }

  /** {@return motivo} */
  public StringProperty reasonProperty() {
    return reason;
  }

  /** {@return lugar} */
  public StringProperty locationProperty() {
    return location;
  }

  /** {@return si hay trabajo en curso} */
  public BooleanProperty busyProperty() {
    return busy;
  }

  /** {@return mensaje de estado} */
  public ObjectProperty<Status> statusProperty() {
    return status;
  }

  /** {@return último documento firmado} */
  public ObjectProperty<Path> lastSignedProperty() {
    return lastSigned;
  }

  /** {@return si se puede firmar ahora} */
  public BooleanBinding canSignBinding() {
    return canSign;
  }

  /** {@return texto del certificado elegido para mostrar} */
  public javafx.beans.binding.StringBinding cardSummary() {
    return Bindings.createStringBinding(
        () ->
            selectedKey.get() == null
                ? tr("Sin tarjeta leída")
                : StampValues.displayName(selectedKey.get().subjectName()),
        selectedKey);
  }
}
