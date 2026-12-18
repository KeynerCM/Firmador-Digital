package io.github.keynercm.firmador.ui.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Aviso al cerrar la ventana con trabajo en curso (auditoría, §5). */
class CloseConfirmationTest {

  @BeforeAll
  static void startJavaFx() throws InterruptedException {
    CountDownLatch latch = new CountDownLatch(1);
    try {
      Platform.startup(latch::countDown);
    } catch (IllegalStateException alreadyStarted) {
      latch.countDown();
    }
    Platform.setImplicitExit(false);
    assertThat(latch.await(20, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  void enterKeepsWaitingAndClosingNeedsItsOwnButton()
      throws InterruptedException, ExecutionException, TimeoutException {
    CompletableFuture<List<Object>> result = new CompletableFuture<>();
    Platform.runLater(() -> {
      Dialog<ButtonType> dialog = CloseConfirmation.dialog(null);
      List<ButtonType> buttons = dialog.getDialogPane().getButtonTypes();
      Button close = (Button) dialog.getDialogPane().lookupButton(buttons.get(0));
      Button wait = (Button) dialog.getDialogPane().lookupButton(buttons.get(1));
      result.complete(
          List.of(
              buttons.size(),
              close.getText(),
              close.isDefaultButton(),
              wait.getText(),
              wait.isDefaultButton(),
              buttons.get(1).getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE));
    });

    assertThat(result.get(20, TimeUnit.SECONDS))
        .containsExactly(2, "Cerrar de todos modos", false, "Seguir esperando", true, true);
  }
}
