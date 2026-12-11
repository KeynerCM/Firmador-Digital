package io.github.keynercm.firmador.ui.fx;

import io.github.keynercm.firmador.ui.UiExecutor;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javafx.application.Platform;

/** Ejecuta el trabajo en un hilo de fondo y entrega el resultado en el hilo de JavaFX. */
final class FxExecutor implements UiExecutor, AutoCloseable {

  private final ExecutorService background =
      Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "firmador-trabajo");
        thread.setDaemon(true);
        return thread;
      });

  @Override
  public <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
    background.execute(() -> {
      try {
        T result = work.call();
        Platform.runLater(() -> onSuccess.accept(result));
      } catch (Exception | Error e) {
        Platform.runLater(() -> onError.accept(e));
      }
    });
  }

  @Override
  public void onUi(Runnable action) {
    Platform.runLater(action);
  }

  @Override
  public void close() {
    background.shutdownNow();
  }
}
