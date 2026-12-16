package io.github.keynercm.firmador.ui;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * Ejecuta trabajo lento (tarjeta, red, PDF) fuera del hilo de la interfaz y entrega el resultado en
 * él. En las pruebas se usa una implementación síncrona.
 */
public interface UiExecutor {

  /**
   * Ejecuta el trabajo.
   *
   * @param work trabajo a ejecutar en segundo plano
   * @param onSuccess recibe el resultado en el hilo de la interfaz
   * @param onError recibe el error en el hilo de la interfaz
   * @param <T> tipo del resultado
   */
  <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError);

  /**
   * Ejecuta trabajo de fondo que no debe demorar lo que pide el usuario, como revisar los archivos
   * del historial o dibujar miniaturas. Por omisión, igual que {@link #run}.
   *
   * @param work trabajo a ejecutar en segundo plano
   * @param onSuccess recibe el resultado en el hilo de la interfaz
   * @param onError recibe el error en el hilo de la interfaz
   * @param <T> tipo del resultado
   */
  default <T> void runInBackground(
      Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
    run(work, onSuccess, onError);
  }

  /**
   * Ejecuta una acción en el hilo de la interfaz, por ejemplo para informar el avance de un trabajo
   * largo desde el hilo de fondo.
   *
   * @param action acción a ejecutar
   */
  void onUi(Runnable action);

  /**
   * Ejecutor que corre todo en el hilo actual, para pruebas.
   *
   * @return el ejecutor síncrono
   */
  static UiExecutor direct() {
    return new UiExecutor() {
      @Override
      public <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        T result;
        try {
          result = work.call();
        } catch (Exception e) {
          onError.accept(e);
          return;
        }
        onSuccess.accept(result);
      }

      @Override
      public void onUi(Runnable action) {
        action.run();
      }
    };
  }
}
