package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.PageImage;
import io.github.keynercm.firmador.domain.PageSize;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.viewmodel.SignViewModel;
import io.github.keynercm.firmador.ui.viewmodel.StampGuides;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javafx.animation.PauseTransition;
import javafx.beans.Observable;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.value.ChangeListener;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.ZoomEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Line;
import javafx.stage.Screen;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Documento completo con desplazamiento continuo y el sello encima.
 *
 * <p>Las páginas se dibujan solo cuando se ven. El sello se arrastra (también de una página a
 * otra), se redimensiona desde la esquina, se coloca con doble clic y se mueve con las flechas.
 *
 * <p>Zoom con Ctrl + rueda, pellizcando en el panel táctil o con Ctrl + / Ctrl − / Ctrl 0, siempre
 * alrededor del punto señalado. El documento se mueve con la rueda o el panel táctil (también de
 * lado) y arrastrándolo con el ratón fuera del sello.
 */
final class DocumentCanvas extends ScrollPane {

  static final double PAGE_GAP = 24;
  static final double MIN_SCALE = 0.25;
  static final double MAX_SCALE = 3.0;

  /** Distancia en pantalla a la que el sello se atrae a una guía de alineación, en píxeles. */
  static final double GUIDE_PIXELS = 6;

  private final SignViewModel model;
  private final PdfPreview preview;
  private final UiExecutor executor;

  private final Pane canvas = new Pane();
  private final List<StackPane> pageNodes = new ArrayList<>();
  private final List<ImageView> pageImages = new ArrayList<>();
  private final Set<Integer> renderedPages = new HashSet<>();
  private final Set<Integer> pendingPages = new HashSet<>();

  /** Páginas que no se pudieron dibujar: no se reintentan en cada desplazamiento. */
  private final Set<Integer> failedPages = new HashSet<>();

  private final StampOverlay stamp = new StampOverlay();
  private final Line verticalGuide = guideLine();
  private final Line horizontalGuide = guideLine();
  private final DoubleProperty scale = new SimpleDoubleProperty(1.0);
  // Mientras se hace zoom se estira la imagen ya dibujada; al detenerse se vuelve a dibujar nítida.
  private final PauseTransition sharpen = new PauseTransition(Duration.millis(220));
  private boolean fitWidthPending = true;
  private int generation;

  DocumentCanvas(SignViewModel model, PdfPreview preview, UiExecutor executor) {
    this.model = model;
    this.preview = preview;
    this.executor = executor;
    getStyleClass().add("document-canvas");
    setContent(canvas);
    // El arrastre para mover el documento lo maneja installPanning, para no competir con el sello.
    setPannable(false);
    setFitToWidth(false);
    canvas.getStyleClass().add("canvas");
    canvas.getChildren().addAll(stamp, verticalGuide, horizontalGuide);

    model.pages().addListener((Observable observable) -> rebuildPages());
    model.documentProperty().addListener(observable -> rebuildPages());
    scale.addListener(observable -> relayout(true));
    viewportBoundsProperty()
        .addListener((observable, previous, next) -> {
          if (fitWidthPending && next.getWidth() > 0 && !pageNodes.isEmpty()) {
            fitWidth();
          } else {
            relayout(false);
          }
        });
    vvalueProperty().addListener(observable -> onScroll());

    for (Observable input :
        new Observable[] {
          model.stampXProperty(),
          model.stampYProperty(),
          model.stampWidthProperty(),
          model.stampPageProperty(),
          model.visibleStampProperty()
        }) {
      input.addListener(observable -> positionStamp());
    }
    for (Observable input :
        new Observable[] {
          model.selectedKeyProperty(), model.templateProperty(), model.positionProperty(),
          model.reasonProperty(), model.locationProperty(), model.stampWidthProperty()
        }) {
      input.addListener(observable -> renderStamp());
    }

    sharpen.setOnFinished(event -> {
      renderedPages.clear();
      renderVisiblePages();
    });
    // Ctrl + rueda (y el pellizco de los paneles táctiles de Windows, que llega así): el factor es
    // proporcional al movimiento, para que el zoom sea suave en vez de saltar un 10 % por evento.
    addEventFilter(
        ScrollEvent.SCROLL,
        event -> {
          if (event.isControlDown() && event.getDeltaY() != 0) {
            zoomAt(zoomFactorFor(event.getDeltaY()), event.getSceneX(), event.getSceneY());
            event.consume();
          }
        });
    // Pellizco como gesto (pantallas y paneles táctiles que JavaFX reconoce como zoom).
    addEventHandler(
        ZoomEvent.ZOOM,
        event -> {
          zoomAt(event.getZoomFactor(), event.getSceneX(), event.getSceneY());
          event.consume();
        });
    // Ctrl +, Ctrl − y Ctrl 0 en toda la ventana mientras el documento se ve, no solo con el foco
    // dentro de él (por ejemplo, después de pulsar un botón de la barra).
    EventHandler<KeyEvent> zoomKeys =
        event -> {
          if (!event.isShortcutDown() || !Overlays.shown(this)) {
            return;
          }
          switch (event.getCode()) {
            case PLUS, ADD, EQUALS -> zoomBy(1.2);
            case MINUS, SUBTRACT -> zoomBy(1 / 1.2);
            case DIGIT0, NUMPAD0 -> fitWidth();
            default -> {
              return;
            }
          }
          event.consume();
        };
    sceneProperty()
        .addListener((observable, previous, scene) -> {
          if (previous != null) {
            previous.removeEventHandler(KeyEvent.KEY_PRESSED, zoomKeys);
          }
          if (scene != null) {
            scene.addEventHandler(KeyEvent.KEY_PRESSED, zoomKeys);
          }
        });
    // Si la ventana pasa a un monitor con otra escala, las páginas se vuelven a dibujar nítidas.
    ChangeListener<Number> rescale =
        (observable, previous, next) -> {
          renderedPages.clear();
          renderVisiblePages();
        };
    sceneProperty()
        .flatMap(Scene::windowProperty)
        .addListener((observable, previous, window) -> {
          if (previous != null) {
            previous.outputScaleXProperty().removeListener(rescale);
          }
          if (window != null) {
            window.outputScaleXProperty().addListener(rescale);
          }
        });
    installPanning();
    installStampInteractions();
  }

  /** Factor de zoom para un movimiento de rueda o de panel táctil. */
  static double zoomFactorFor(double deltaY) {
    return clamp(Math.pow(1.0025, deltaY), 0.5, 2.0);
  }

  /** {@return la escala actual (1.0 = tamaño real)} */
  DoubleProperty scaleProperty() {
    return scale;
  }

  /** Ajusta la escala para que las páginas ocupen el ancho visible. */
  void fitWidth() {
    double available = getViewportBounds().getWidth() - 2 * PAGE_GAP;
    double widest = model.pages().stream().mapToDouble(PageSize::width).max().orElse(0);
    if (available > 0 && widest > 0) {
      fitWidthPending = false;
      scale.set(clamp(available / widest, MIN_SCALE, 1.5));
    }
  }

  /**
   * Multiplica la escala por un factor.
   *
   * @param factor factor de zoom
   */
  void zoomBy(double factor) {
    Point2D center = localToScene(getWidth() / 2, getHeight() / 2);
    zoomAt(factor, center.getX(), center.getY());
  }

  /**
   * Cambia la escala manteniendo fijo el punto del documento que está bajo el puntero.
   *
   * @param factor factor de zoom
   * @param sceneX posición horizontal del puntero en la escena
   * @param sceneY posición vertical del puntero en la escena
   */
  void zoomAt(double factor, double sceneX, double sceneY) {
    fitWidthPending = false;
    double oldScale = scale.get();
    double newScale = clamp(oldScale * factor, MIN_SCALE, MAX_SCALE);
    if (Double.compare(oldScale, newScale) == 0 || pageNodes.isEmpty()) {
      scale.set(newScale);
      return;
    }
    Point2D local = canvas.sceneToLocal(sceneX, sceneY);
    double viewX = local.getX() - viewportLeft();
    double viewY = local.getY() - viewportTop();
    int page = nearestPage(local.getY());
    StackPane before = pageNodes.get(page);
    double pageX = (local.getX() - before.getLayoutX()) / oldScale;
    double pageY = (local.getY() - before.getLayoutY()) / oldScale;

    scale.set(newScale);
    layout();

    StackPane after = pageNodes.get(page);
    scrollTo(
        after.getLayoutX() + pageX * newScale - viewX,
        after.getLayoutY() + pageY * newScale - viewY);
  }

  private int nearestPage(double y) {
    for (int index = 0; index < pageNodes.size(); index++) {
      StackPane node = pageNodes.get(index);
      if (y <= node.getLayoutY() + node.getPrefHeight() + PAGE_GAP / 2) {
        return index;
      }
    }
    return pageNodes.size() - 1;
  }

  /** Arrastrar el documento (fuera del sello) lo desplaza, como una mano. */
  private void installPanning() {
    double[] start = new double[4];
    canvas.setOnMousePressed(event -> {
      if (event.getButton() == MouseButton.PRIMARY || event.getButton() == MouseButton.MIDDLE) {
        start[0] = event.getSceneX();
        start[1] = event.getSceneY();
        start[2] = viewportLeft();
        start[3] = viewportTop();
        requestFocus();
      }
    });
    canvas.setOnMouseDragged(event -> {
      if (event.getButton() == MouseButton.PRIMARY || event.getButton() == MouseButton.MIDDLE) {
        canvas.setCursor(Cursor.CLOSED_HAND);
        scrollTo(
            start[2] - (event.getSceneX() - start[0]), start[3] - (event.getSceneY() - start[1]));
      }
    });
    canvas.setOnMouseReleased(event -> canvas.setCursor(Cursor.DEFAULT));
  }

  private void scrollTo(double left, double top) {
    double scrollableX = canvas.getPrefWidth() - getViewportBounds().getWidth();
    double scrollableY = canvas.getPrefHeight() - getViewportBounds().getHeight();
    setHvalue(scrollableX <= 0 ? 0 : clamp(left / scrollableX, 0, 1));
    setVvalue(scrollableY <= 0 ? 0 : clamp(top / scrollableY, 0, 1));
  }

  private double viewportLeft() {
    double scrollable = Math.max(0, canvas.getPrefWidth() - getViewportBounds().getWidth());
    return getHvalue() * scrollable;
  }

  /**
   * Desplaza la vista hasta el inicio de una página.
   *
   * @param page número de página, desde 1
   */
  void scrollToPage(int page) {
    if (page < 1 || page > pageNodes.size()) {
      return;
    }
    scrollToY(pageNodes.get(page - 1).getLayoutY() - PAGE_GAP / 2);
  }

  /** Desplaza la vista para que el sello quede centrado. */
  void scrollToStamp() {
    scrollToY(stamp.getLayoutY() + stamp.getHeight() / 2 - getViewportBounds().getHeight() / 2);
  }

  private void scrollToY(double y) {
    double scrollable = canvas.getHeight() - getViewportBounds().getHeight();
    setVvalue(scrollable <= 0 ? 0 : clamp(y / scrollable, 0, 1));
  }

  private void rebuildPages() {
    generation++;
    canvas.getChildren().removeAll(pageNodes);
    pageNodes.clear();
    pageImages.clear();
    renderedPages.clear();
    pendingPages.clear();
    failedPages.clear();
    for (int index = 0; index < model.pages().size(); index++) {
      int page = index + 1;
      ImageView image = new ImageView();
      image.setPreserveRatio(true);
      Label loading = new Label(tr("Página %d", page));
      loading.getStyleClass().add("page-loading");
      StackPane node = new StackPane(loading, image);
      node.getStyleClass().add("page-card");
      node.setAlignment(Pos.CENTER);
      node.setOnMouseClicked(event -> {
        if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
          model.placeStampCenteredAt(page, event.getX() / scale.get(), event.getY() / scale.get());
        }
      });
      pageNodes.add(node);
      pageImages.add(image);
    }
    canvas.getChildren().addAll(0, pageNodes);
    fitWidthPending = true;
    setVvalue(0);
    if (getViewportBounds().getWidth() > 0 && !pageNodes.isEmpty()) {
      fitWidth();
    }
    relayout(true);
    renderStamp();
  }

  private void relayout(boolean scaleChanged) {
    if (scaleChanged) {
      sharpen.playFromStart();
    }
    double width = getViewportBounds().getWidth();
    double y = PAGE_GAP;
    double widest = 0;
    for (int index = 0; index < pageNodes.size(); index++) {
      PageSize size = model.pages().get(index);
      double pageWidth = size.width() * scale.get();
      double pageHeight = size.height() * scale.get();
      StackPane node = pageNodes.get(index);
      node.setPrefSize(pageWidth, pageHeight);
      node.setMinSize(pageWidth, pageHeight);
      node.setMaxSize(pageWidth, pageHeight);
      node.resize(pageWidth, pageHeight);
      node.relocate(Math.max(PAGE_GAP, (width - pageWidth) / 2), y);
      pageImages.get(index).setFitWidth(pageWidth);
      y += pageHeight + PAGE_GAP;
      widest = Math.max(widest, pageWidth);
    }
    double canvasWidth = Math.max(width, widest + 2 * PAGE_GAP);
    canvas.setPrefSize(canvasWidth, y);
    canvas.setMinSize(canvasWidth, y);
    positionStamp();
    renderVisiblePages();
  }

  private void onScroll() {
    renderVisiblePages();
    int current = pageAtViewportCenter();
    if (current > 0 && current != model.currentPageProperty().get()) {
      model.currentPageProperty().set(current);
    }
  }

  private int pageAtViewportCenter() {
    if (pageNodes.isEmpty()) {
      return 0;
    }
    double top = viewportTop();
    double center = top + getViewportBounds().getHeight() / 2;
    for (int index = 0; index < pageNodes.size(); index++) {
      StackPane node = pageNodes.get(index);
      if (center <= node.getLayoutY() + node.getHeight() + PAGE_GAP / 2) {
        return index + 1;
      }
    }
    return pageNodes.size();
  }

  private double viewportTop() {
    double scrollable = Math.max(0, canvas.getHeight() - getViewportBounds().getHeight());
    return getVvalue() * scrollable;
  }

  private void renderVisiblePages() {
    if (pageNodes.isEmpty()) {
      return;
    }
    double viewport = getViewportBounds().getHeight();
    double top = viewportTop() - viewport;
    double bottom = viewportTop() + 2 * viewport;
    PdfDocument document = model.documentProperty().get();
    for (int index = 0; index < pageNodes.size(); index++) {
      StackPane node = pageNodes.get(index);
      boolean visible =
          node.getLayoutY() + node.getPrefHeight() >= top && node.getLayoutY() <= bottom;
      int page = index + 1;
      boolean far =
          node.getLayoutY() + node.getPrefHeight() < top - 2 * viewport
              || node.getLayoutY() > bottom + 2 * viewport;
      if (far && pageImages.get(index).getImage() != null) {
        // Las páginas lejos de la vista sueltan su imagen: recorrer un documento de 500 páginas
        // con zoom no acumula cientos de imágenes en memoria. Se vuelven a dibujar al acercarse.
        pageImages.get(index).setImage(null);
        renderedPages.remove(page);
      }
      boolean sharp = renderedPages.contains(page) || pageImages.get(index).getImage() != null;
      boolean zooming = sharpen.getStatus() == javafx.animation.Animation.Status.RUNNING;
      if (visible
          && document != null
          && !(zooming ? sharp : renderedPages.contains(page))
          && !pendingPages.contains(page)
          && !failedPages.contains(page)) {
        renderPage(document, page);
      }
    }
  }

  private void renderPage(PdfDocument document, int page) {
    pendingPages.add(page);
    double pixelScale = clamp(scale.get() * outputScale(), 0.1, 4.0);
    double renderedFor = scale.get();
    int requestedIn = generation;
    executor.run(
        () -> preview.renderPage(document, page, pixelScale),
        (PageImage image) -> {
          pendingPages.remove(page);
          if (requestedIn != generation || page > pageImages.size()) {
            return;
          }
          pageImages.get(page - 1).setImage(new Image(new ByteArrayInputStream(image.png())));
          if (Double.compare(renderedFor, scale.get()) == 0) {
            renderedPages.add(page);
          } else {
            renderVisiblePages();
          }
        },
        error -> {
          pendingPages.remove(page);
          if (requestedIn == generation) {
            failedPages.add(page);
          }
        });
  }

  /**
   * Escala de la pantalla donde está la ventana (no la principal): en un monitor secundario con
   * otra escala, las páginas se dibujan nítidas.
   */
  private double outputScale() {
    try {
      Window window = getScene() == null ? null : getScene().getWindow();
      double scale =
          window != null ? window.getOutputScaleX() : Screen.getPrimary().getOutputScaleX();
      return Math.max(1.0, scale);
    } catch (RuntimeException e) {
      return 1.0;
    }
  }

  private void renderStamp() {
    if (model.documentProperty().get() == null) {
      stamp.setImage(null);
      return;
    }
    executor.run(
        model.stampPreviewTask()::get,
        (RenderedStamp rendered) ->
            stamp.setImage(new Image(new ByteArrayInputStream(rendered.png()))),
        error -> stamp.setImage(null));
  }

  private void positionStamp() {
    int page = model.stampPageProperty().get();
    boolean show = model.visibleStampProperty().get() && page >= 1 && page <= pageNodes.size();
    stamp.setVisible(show);
    if (!show) {
      return;
    }
    StackPane node = pageNodes.get(page - 1);
    double width = model.stampWidthProperty().get() * scale.get();
    double height = model.stampHeight() * scale.get();
    stamp.resize(width, height);
    stamp.setPrefSize(width, height);
    stamp.relocate(
        node.getLayoutX() + model.stampXProperty().get() * scale.get(),
        node.getLayoutY() + model.stampYProperty().get() * scale.get());
    stamp.toFront();
  }

  private void installStampInteractions() {
    double[] grab = new double[2];
    stamp.setOnMousePressed(event -> {
      stamp.requestFocus();
      Point2D local = canvas.sceneToLocal(event.getSceneX(), event.getSceneY());
      grab[0] = local.getX() - stamp.getLayoutX();
      grab[1] = local.getY() - stamp.getLayoutY();
      event.consume();
    });
    stamp.setOnMouseDragged(event -> {
      Point2D local = canvas.sceneToLocal(event.getSceneX(), event.getSceneY());
      // Con Alt el sello se mueve libre, sin atraerse a las guías.
      double tolerance = event.isAltDown() ? 0 : GUIDE_PIXELS / scale.get();
      showGuides(moveStampTopLeftTo(local.getX() - grab[0], local.getY() - grab[1], tolerance));
      event.consume();
    });
    stamp.setOnMouseReleased(event -> hideGuides());
    stamp
        .resizeHandle()
        .setOnMouseDragged(event -> {
          Point2D local = canvas.sceneToLocal(event.getSceneX(), event.getSceneY());
          model.resizeStamp((local.getX() - stamp.getLayoutX()) / scale.get());
          event.consume();
        });
    stamp.resizeHandle().setOnMousePressed(javafx.event.Event::consume);
    stamp.setOnKeyPressed(event -> {
      double step = event.isShiftDown() ? 10 : 2;
      double x = model.stampXProperty().get();
      double y = model.stampYProperty().get();
      KeyCode code = event.getCode();
      switch (code) {
        case LEFT -> model.moveStamp(x - step, y);
        case RIGHT -> model.moveStamp(x + step, y);
        case UP -> model.moveStamp(x, y - step);
        case DOWN -> model.moveStamp(x, y + step);
        default -> {
          return;
        }
      }
      event.consume();
    });
  }

  /**
   * Coloca la esquina del sello en un punto del lienzo, eligiendo la página bajo su centro y
   * atrayéndolo a las guías de alineación cercanas.
   */
  private StampGuides moveStampTopLeftTo(double left, double top, double tolerance) {
    double centerY = top + stamp.getHeight() / 2;
    int target = model.stampPageProperty().get();
    double bestDistance = Double.MAX_VALUE;
    for (int index = 0; index < pageNodes.size(); index++) {
      Bounds bounds = pageNodes.get(index).getBoundsInParent();
      double distance =
          centerY < bounds.getMinY()
              ? bounds.getMinY() - centerY
              : centerY > bounds.getMaxY() ? centerY - bounds.getMaxY() : 0;
      if (distance < bestDistance) {
        bestDistance = distance;
        target = index + 1;
      }
    }
    StackPane node = pageNodes.get(target - 1);
    return model.dragStampTo(
        target,
        (left - node.getLayoutX()) / scale.get(),
        (top - node.getLayoutY()) / scale.get(),
        tolerance);
  }

  /** Dibuja sobre la página del sello las guías en las que quedó. */
  private void showGuides(StampGuides guides) {
    int page = model.stampPageProperty().get();
    if (page < 1 || page > pageNodes.size()) {
      hideGuides();
      return;
    }
    StackPane node = pageNodes.get(page - 1);
    double left = node.getLayoutX();
    double top = node.getLayoutY();
    double right = left + node.getWidth();
    double bottom = top + node.getHeight();
    guides
        .vertical()
        .ifPresentOrElse(
            x -> place(verticalGuide, left + x * scale.get(), top, left + x * scale.get(), bottom),
            () -> verticalGuide.setVisible(false));
    guides
        .horizontal()
        .ifPresentOrElse(
            y -> place(horizontalGuide, left, top + y * scale.get(), right, top + y * scale.get()),
            () -> horizontalGuide.setVisible(false));
  }

  private static void place(Line line, double startX, double startY, double endX, double endY) {
    line.setStartX(startX);
    line.setStartY(startY);
    line.setEndX(endX);
    line.setEndY(endY);
    line.setVisible(true);
    line.toFront();
  }

  private void hideGuides() {
    verticalGuide.setVisible(false);
    horizontalGuide.setVisible(false);
  }

  private static Line guideLine() {
    Line line = new Line();
    line.getStyleClass().add("stamp-guide");
    line.setManaged(false);
    line.setMouseTransparent(true);
    line.setVisible(false);
    return line;
  }

  private static double clamp(double value, double min, double max) {
    return Math.max(min, Math.min(max, value));
  }

  /** Sello sobre la página: imagen, borde punteado y tirador para cambiar el tamaño. */
  static final class StampOverlay extends StackPane {

    private final ImageView image = new ImageView();
    private final Region handle = new Region();

    StampOverlay() {
      getStyleClass().add("stamp-overlay");
      setFocusTraversable(true);
      setCursor(Cursor.MOVE);
      setAccessibleText(tr("Sello de la firma. Arrástrelo o use las flechas para moverlo."));
      // Toda el área del sello responde al ratón, también la parte transparente de la imagen.
      setPickOnBounds(true);
      image.setPreserveRatio(false);
      image.fitWidthProperty().bind(widthProperty());
      image.fitHeightProperty().bind(heightProperty());
      image.setMouseTransparent(true);
      handle.getStyleClass().add("stamp-handle");
      handle.setCursor(Cursor.SE_RESIZE);
      handle.setMinSize(14, 14);
      handle.setMaxSize(14, 14);
      StackPane.setAlignment(handle, Pos.BOTTOM_RIGHT);
      getChildren().addAll(image, handle);
      setManaged(false);
    }

    void setImage(Image value) {
      image.setImage(value);
    }

    Region resizeHandle() {
      return handle;
    }
  }
}
