package io.github.keynercm.firmador.ui.view;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.stage.Window;

/**
 * Pregunta antes de cerrar la ventana si hay una firma, un lote o una plantilla en curso: cerrar en
 * ese momento los interrumpe (auditoría, §5).
 */
public final class CloseConfirmation {

  private CloseConfirmation() {}

  /**
   * Pregunta si cerrar igual.
   *
   * @param owner ventana principal
   * @return si el usuario eligió cerrar
   */
  public static boolean confirm(Window owner) {
    Dialog<ButtonType> dialog = dialog(owner);
    return dialog.showAndWait().map(close(dialog)::equals).orElse(false);
  }

  /**
   * Arma el diálogo. Su botón predeterminado es seguir esperando, para que Enter no cierre.
   *
   * @param owner ventana principal, o {@code null}
   * @return el diálogo; su primer botón es el de cerrar
   */
  static Dialog<ButtonType> dialog(Window owner) {
    Label message =
        new Label(
            tr(
                "Firmador todavía está trabajando en una firma, un lote o una plantilla. Si"
                    + " cierra ahora, ese trabajo se interrumpe y puede quedar sin guardar."));
    message.setWrapText(true);
    message.setMaxWidth(380);

    Dialog<ButtonType> dialog = new Dialog<>();
    dialog.setTitle(tr("¿Cerrar Firmador?"));
    dialog.setHeaderText(null);
    ButtonType close = new ButtonType(tr("Cerrar de todos modos"), ButtonBar.ButtonData.OTHER);
    ButtonType wait = new ButtonType(tr("Seguir esperando"), ButtonBar.ButtonData.CANCEL_CLOSE);
    dialog.getDialogPane().getButtonTypes().addAll(close, wait);
    dialog.getDialogPane().setContent(message);
    ((Button) dialog.getDialogPane().lookupButton(close)).setDefaultButton(false);
    ((Button) dialog.getDialogPane().lookupButton(wait)).setDefaultButton(true);
    if (owner != null) {
      dialog.initOwner(owner);
      // Mismos estilos y tema que la ventana principal.
      dialog.getDialogPane().getStylesheets().setAll(owner.getScene().getStylesheets());
      dialog.getDialogPane().getStyleClass().addAll(owner.getScene().getRoot().getStyleClass());
    }
    return dialog;
  }

  private static ButtonType close(Dialog<ButtonType> dialog) {
    return dialog.getDialogPane().getButtonTypes().getFirst();
  }
}
