package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.PageImage;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.viewmodel.SignViewModel;
import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Miniaturas de las páginas; un clic lleva a la página y una marca indica dónde está el sello. */
final class PageThumbnails extends ListView<Integer> {

  private static final double THUMB_WIDTH = 112;

  private final SignViewModel model;
  private final PdfPreview preview;
  private final UiExecutor executor;

  /** Miniaturas que se guardan como máximo; las usadas hace más tiempo se descartan. */
  static final int MAX_CACHED = 80;

  private final Map<Integer, Image> cache = new RecentlyUsed<>(MAX_CACHED);

  /** Páginas que se están dibujando, para no pedirlas dos veces. */
  private final Set<Integer> pending = new HashSet<>();

  /** Páginas que no se pudieron dibujar, para no reintentar en cada desplazamiento. */
  private final Set<Integer> failed = new HashSet<>();

  /**
   * Celdas creadas por la lista. Una celda se recicla para otra página mientras la suya se dibuja:
   * al terminar se actualiza cualquier celda que muestre esa página, no solo la que la pidió.
   */
  private final Set<ThumbnailCell> cells = Collections.newSetFromMap(new WeakHashMap<>());

  private final ObservableList<Integer> pageNumbers = FXCollections.observableArrayList();
  private boolean syncing;
  private int generation;

  PageThumbnails(
      SignViewModel model, PdfPreview preview, UiExecutor executor, IntConsumer onSelect) {
    this.model = model;
    this.preview = preview;
    this.executor = executor;
    getStyleClass().add("thumbnails");
    setItems(pageNumbers);
    setPrefWidth(170);
    setMinWidth(170);
    setCellFactory(list -> {
      ThumbnailCell cell = new ThumbnailCell();
      cells.add(cell);
      return cell;
    });

    model
        .pages()
        .addListener((ListChangeListener.Change<?> change) -> {
          generation++;
          cache.clear();
          pending.clear();
          failed.clear();
          pageNumbers.setAll(IntStream.rangeClosed(1, model.pages().size()).boxed().toList());
          syncing = true;
          getSelectionModel().select(Integer.valueOf(model.currentPageProperty().get()));
          syncing = false;
        });
    getSelectionModel()
        .selectedItemProperty()
        .addListener((observable, previous, page) -> {
          if (page != null && !syncing) {
            onSelect.accept(page);
          }
        });
    model
        .currentPageProperty()
        .addListener((observable, previous, page) -> {
          syncing = true;
          getSelectionModel().select(Integer.valueOf(page.intValue()));
          scrollTo(Math.max(0, page.intValue() - 2));
          syncing = false;
        });
    model.stampPageProperty().addListener(observable -> refresh());
    model.visibleStampProperty().addListener(observable -> refresh());
  }

  /** Mapa que descarta lo usado hace más tiempo cuando pasa de un máximo. */
  static final class RecentlyUsed<K, V> extends LinkedHashMap<K, V> {
    private static final long serialVersionUID = 1L;
    private final int maximum;

    RecentlyUsed(int maximum) {
      super(16, 0.75f, true);
      this.maximum = maximum;
    }

    @Override
    protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
      return size() > maximum;
    }

    /** {@return una copia con el mismo máximo y el mismo orden de uso} */
    @Override
    @SuppressWarnings("unchecked")
    public RecentlyUsed<K, V> clone() {
      return (RecentlyUsed<K, V>) super.clone();
    }
  }

  /** Celda con la miniatura, el número de página y la marca del sello. */
  private final class ThumbnailCell extends ListCell<Integer> {
    private final ImageView image = new ImageView();
    private final Label number = new Label();
    private final Label stampBadge = new Label(tr("Sello"));
    private final StackPane frame = new StackPane(image, stampBadge);
    private final VBox content = new VBox(6, frame, number);

    ThumbnailCell() {
      image.setPreserveRatio(true);
      image.setFitWidth(THUMB_WIDTH);
      frame.getStyleClass().add("thumb-frame");
      stampBadge.getStyleClass().add("thumb-badge");
      StackPane.setAlignment(stampBadge, Pos.BOTTOM_RIGHT);
      number.getStyleClass().add("thumb-number");
      content.setAlignment(Pos.CENTER);
      setGraphic(null);
    }

    @Override
    protected void updateItem(Integer page, boolean empty) {
      super.updateItem(page, empty);
      if (empty || page == null) {
        setGraphic(null);
        return;
      }
      number.setText(String.valueOf(page));
      stampBadge.setVisible(
          model.visibleStampProperty().get() && model.stampPageProperty().get() == page);
      double ratio = model.pages().get(page - 1).height() / model.pages().get(page - 1).width();
      frame.setMinHeight(THUMB_WIDTH * ratio);
      image.setImage(cache.get(page));
      if (!cache.containsKey(page) && !pending.contains(page) && !failed.contains(page)) {
        load(page);
      }
      setGraphic(content);
      setAccessibleText(tr("Página %d", page));
    }
  }

  private void load(int page) {
    PdfDocument document = model.documentProperty().get();
    if (document == null) {
      return;
    }
    int requestedIn = generation;
    pending.add(page);
    executor.runInBackground(
        () -> preview.renderPage(document, page, 0.3),
        (PageImage rendered) -> {
          if (requestedIn == generation) {
            pending.remove(page);
            cache.put(page, new Image(new ByteArrayInputStream(rendered.png())));
            for (ThumbnailCell cell : List.copyOf(cells)) {
              if (cell.getItem() != null && cell.getItem() == page) {
                cell.updateItem(page, false);
              }
            }
          }
        },
        error -> {
          if (requestedIn == generation) {
            pending.remove(page);
            failed.add(page);
          }
        });
  }
}
