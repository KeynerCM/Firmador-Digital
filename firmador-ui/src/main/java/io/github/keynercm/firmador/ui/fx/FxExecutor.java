package io.github.keynercm.firmador.ui.fx;

import io.github.keynercm.firmador.ui.UiExecutor;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javafx.application.Platform;

/** Ejecuta el trabajo en un hilo de fondo y entrega el resultado en el hilo de JavaFX. */
final class FxExecutor implements UiExecutor, AutoCloseable {

  /** Lo que pide el usuario: abrir, leer la tarjeta, firmar, validar. */
  private final ExecutorService interactive = thread("firmador-trabajo");

  /**
   * Revisiones que pueden esperar (historial, miniaturas): en su propio hilo, para que revisar mil
   * archivos del historial nunca demore la firma.
   */
  private final ExecutorService background = thread("firmador-revision");

  private static ExecutorService thread(String name) {
    return Executors.newSingleThreadExecutor(runnable -> {
      Thread thread = new Thread(runnable, name);
      thread.setDaemon(true);
      return thread;
    });
  }

  @Override
  public <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
    submit(interactive, work, onSuccess, onError);
  }

  @Override
  public <T> void runInBackground(
      Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
    submit(background, work, onSuccess, onError);
  }

  private static <T> void submit(
      ExecutorService service,
      Callable<T> work,
      Consumer<T> onSuccess,
      Consumer<Throwable> onError) {
    service.execute(() -> {
      T result;
      try {
        result = work.call();
      } catch (Exception e) {
        Platform.runLater(() -> onError.accept(e));
        return;
      } catch (Error e) {
        // La ventana se entera (si no, quedaría «ocupada» para siempre), pero un error grave como
        // falta de memoria no se esconde: sigue hasta el hilo, que lo registra.
        Platform.runLater(() -> onError.accept(e));
        throw e;
      }
      Platform.runLater(() -> onSuccess.accept(result));
    });
  }

  @Override
  public void onUi(Runnable action) {
    Platform.runLater(action);
  }

  /**
   * Deja terminar unos segundos lo que el usuario pidió (por ejemplo, escribir el documento
   * firmado) antes de cortarlo; las revisiones de fondo se cortan enseguida.
   */
  @Override
  public void close() {
    background.shutdownNow();
    interactive.shutdown();
    try {
      if (!interactive.awaitTermination(CLOSE_WAIT_SECONDS, TimeUnit.SECONDS)) {
        interactive.shutdownNow();
      }
    } catch (InterruptedException e) {
      interactive.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }

  /** Segundos que se espera al trabajo en curso al cerrar. */
  private static final long CLOSE_WAIT_SECONDS = 5;
}
