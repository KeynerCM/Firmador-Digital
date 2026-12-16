package io.github.keynercm.firmador.ui;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;

import io.github.keynercm.firmador.domain.TokenException;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import javafx.application.Platform;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * Pide el PIN de la tarjeta en una ventana, para firmar con PKCS#11 desde la interfaz (Linux, macOS
 * o Windows con una librería elegida en Ajustes).
 *
 * <p>Lo llama el hilo de fondo que abre la tarjeta; la ventana se muestra en el hilo de JavaFX y el
 * hilo de fondo espera la respuesta. El PIN se copia del campo carácter por carácter, sin pasar por
 * un {@code String}, y el campo se vacía enseguida; el arreglo devuelto lo borra el token apenas la
 * tarjeta inicia sesión (amenaza T4). El texto interno de JavaFX no se puede llenar de ceros: es el
 * límite de pedir el PIN en una ventana propia en lugar de en la del controlador.
 */
public final class PinPrompt {

  private PinPrompt() {}

  /**
   * Pide el PIN y espera la respuesta. No se puede llamar desde el hilo de JavaFX.
   *
   * @return el PIN; pasa a ser de quien lo pidió, que debe borrarlo
   * @throws TokenException si la persona cancela
   */
  public static char[] ask() {
    if (Platform.isFxApplicationThread()) {
      throw new IllegalStateException("El PIN se pide desde un hilo de fondo");
    }
    CompletableFuture<Optional<char[]>> answer = new CompletableFuture<>();
    Platform.runLater(() -> {
      try {
        answer.complete(show());
      } catch (RuntimeException e) {
        answer.completeExceptionally(e);
      }
    });
    Optional<char[]> pin;
    try {
      pin = answer.get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw cancelled();
    } catch (ExecutionException e) {
      throw new TokenException(tr("No se pudo pedir el PIN."), e.getCause());
    }
    return pin.orElseThrow(PinPrompt::cancelled);
  }

  private static TokenException cancelled() {
    return new TokenException(tr("Se canceló el ingreso del PIN; no se firmó."), null);
  }

  private static Optional<char[]> show() {
    PasswordField field = new PasswordField();
    field.setAccessibleText(tr("PIN de la tarjeta"));
    Label warning =
        new Label(
            tr(
                "Escriba el PIN de su tarjeta de firma digital. Tras varios intentos fallidos la"
                    + " tarjeta se bloquea."));
    warning.setWrapText(true);
    warning.setMaxWidth(360);

    Dialog<ButtonType> dialog = new Dialog<>();
    dialog.setTitle(tr("PIN de la tarjeta"));
    dialog.setHeaderText(null);
    ButtonType sign = new ButtonType(tr("Continuar"), ButtonBar.ButtonData.OK_DONE);
    dialog.getDialogPane().getButtonTypes().addAll(sign, ButtonType.CANCEL);
    dialog.getDialogPane().setContent(new VBox(10, warning, field));
    owner()
        .ifPresent(window -> {
          dialog.initOwner(window);
          // Mismos estilos y tema que la ventana principal.
          dialog.getDialogPane().getStylesheets().setAll(window.getScene().getStylesheets());
          dialog
              .getDialogPane()
              .getStyleClass()
              .addAll(window.getScene().getRoot().getStyleClass());
        });
    dialog.setOnShown(event -> field.requestFocus());

    boolean accepted = dialog.showAndWait().filter(sign::equals).isPresent();
    try {
      if (!accepted || field.getCharacters().length() == 0) {
        return Optional.empty();
      }
      CharSequence typed = field.getCharacters();
      char[] pin = new char[typed.length()];
      for (int index = 0; index < pin.length; index++) {
        pin[index] = typed.charAt(index);
      }
      return Optional.of(pin);
    } finally {
      field.clear();
    }
  }

  private static Optional<Window> owner() {
    return Window.getWindows().stream()
        .filter(Window::isShowing)
        .filter(window -> window.getScene() != null)
        .filter(window -> Objects.nonNull(window.getScene().getRoot()))
        .findFirst();
  }
}
