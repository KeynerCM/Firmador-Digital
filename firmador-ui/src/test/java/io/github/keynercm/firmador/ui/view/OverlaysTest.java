package io.github.keynercm.firmador.ui.view;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.ui.viewmodel.Status;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Capas de la ventana: foco y teclado (auditoría §4.3). */
class OverlaysTest {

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
  void escapeClosesAClosableOverlay()
      throws InterruptedException, ExecutionException, TimeoutException {
    AtomicBoolean closed = new AtomicBoolean();

    onFxThread(() -> {
      StackPane overlay = new StackPane();
      Overlays.trapFocus(overlay, () -> overlay, () -> closed.set(true));
      Event.fireEvent(overlay, key(KeyCode.ESCAPE));
      return null;
    });

    assertThat(closed).isTrue();
  }

  @Test
  void anOverlayInAHiddenSectionIsNotShown()
      throws InterruptedException, ExecutionException, TimeoutException {
    boolean[] shown =
        onFxThread(() -> {
          StackPane overlay = new StackPane();
          StackPane section = new StackPane(overlay);
          new Scene(new StackPane(section));
          boolean visible = Overlays.shown(overlay);
          section.setVisible(false);
          return new boolean[] {visible, Overlays.shown(overlay)};
        });

    assertThat(shown).containsExactly(true, false);
  }

  @Test
  void theBusyOverlayTakesTheFocusAndReadsTheCurrentWork()
      throws InterruptedException, ExecutionException, TimeoutException {
    StackPane overlay =
        onFxThread(() ->
            Overlays.busy(
                new SimpleBooleanProperty(true),
                new SimpleObjectProperty<>(new Status(Status.Kind.WORKING, "Firmando…"))));

    assertThat(overlay.isFocusTraversable()).isTrue();
    assertThat(overlay.getAccessibleText()).isEqualTo("Firmando…");
  }

  private static KeyEvent key(KeyCode code) {
    return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
  }

  private static <T> T onFxThread(Supplier<T> work)
      throws InterruptedException, ExecutionException, TimeoutException {
    CompletableFuture<T> result = new CompletableFuture<>();
    Platform.runLater(() -> {
      try {
        result.complete(work.get());
      } catch (RuntimeException e) {
        result.completeExceptionally(e);
      }
    });
    return result.get(10, TimeUnit.SECONDS);
  }
}
