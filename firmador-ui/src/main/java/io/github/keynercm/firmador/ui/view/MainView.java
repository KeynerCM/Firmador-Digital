package io.github.keynercm.firmador.ui.view;

import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.ui.TemplateCatalog;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.viewmodel.SignViewModel;
import io.github.keynercm.firmador.ui.viewmodel.ValidationViewModel;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/** Ventana principal: encabezado y pestañas de firma y validación. */
public final class MainView extends BorderPane {

  /**
   * Crea la ventana principal.
   *
   * @param sign ViewModel de firma
   * @param validation ViewModel de validación
   * @param preview vista previa de páginas
   * @param templates plantillas de sello
   * @param executor ejecutor de trabajo en segundo plano
   * @param openUri abre un archivo o carpeta con la aplicación del sistema
   */
  public MainView(
      SignViewModel sign,
      ValidationViewModel validation,
      PdfPreview preview,
      TemplateCatalog templates,
      UiExecutor executor,
      Consumer<String> openUri) {
    getStyleClass().add("main");

    Label title = new Label("Firmador Digital");
    title.getStyleClass().add("app-title");
    Label subtitle = new Label("Firma digital de Costa Rica · PAdES-BASELINE-LTA");
    subtitle.getStyleClass().add("app-subtitle");
    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    Label card = new Label();
    card.getStyleClass().add("card-chip");
    card.textProperty().bind(sign.cardSummary());
    HBox header = new HBox(12, title, subtitle, spacer, card);
    header.setAlignment(Pos.CENTER_LEFT);
    header.setPadding(new Insets(14, 20, 14, 20));
    header.getStyleClass().add("app-header");

    Tab signTab = new Tab("Firmar", new SignView(sign, preview, templates, executor, openUri));
    Tab validateTab = new Tab("Validar", new ValidateView(validation));
    signTab.setClosable(false);
    validateTab.setClosable(false);
    TabPane tabs = new TabPane(signTab, validateTab);

    setTop(header);
    setCenter(tabs);
  }
}
