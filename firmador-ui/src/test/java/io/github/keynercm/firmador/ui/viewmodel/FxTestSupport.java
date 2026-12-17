package io.github.keynercm.firmador.ui.viewmodel;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import javafx.application.Platform;

/** Inicia JavaFX una sola vez y ejecuta código en su hilo para las pruebas de interfaz. */
final class FxTestSupport {

  private static boolean started;

  private FxTestSupport() {}

  static synchronized void start() throws InterruptedException {
    if (started) {
      return;
    }
    CountDownLatch latch = new CountDownLatch(1);
    try {
      Platform.startup(latch::countDown);
    } catch (IllegalStateException alreadyStarted) {
      // Otra clase de pruebas ya inició JavaFX en esta JVM.
      latch.countDown();
    }
    Platform.setImplicitExit(false);
    if (!latch.await(20, TimeUnit.SECONDS)) {
      throw new IllegalStateException("JavaFX no inició");
    }
    started = true;
  }

  static <T> T onFxThread(Supplier<T> work)
      throws InterruptedException, ExecutionException, TimeoutException {
    CompletableFuture<T> result = new CompletableFuture<>();
    Platform.runLater(() -> {
      try {
        result.complete(work.get());
      } catch (RuntimeException e) {
        result.completeExceptionally(e);
      }
    });
    return result.get(30, TimeUnit.SECONDS);
  }

  /** Espera a que se procesen los eventos pendientes del hilo de JavaFX. */
  static void settle() throws InterruptedException, ExecutionException, TimeoutException {
    for (int i = 0; i < 3; i++) {
      onFxThread(() -> null);
    }
  }
}
