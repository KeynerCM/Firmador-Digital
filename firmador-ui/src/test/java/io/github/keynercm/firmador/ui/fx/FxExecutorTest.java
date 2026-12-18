package io.github.keynercm.firmador.ui.fx;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Trabajos en segundo plano y su respuesta en el hilo de JavaFX. */
@Timeout(120)
class FxExecutorTest {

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
  void theResultArrivesOnTheJavaFxThread()
      throws InterruptedException, ExecutionException, TimeoutException {
    try (FxExecutor executor = new FxExecutor()) {
      CompletableFuture<String> thread = new CompletableFuture<>();
      CompletableFuture<Boolean> onFx = new CompletableFuture<>();

      executor.run(
          () -> Thread.currentThread().getName(),
          name -> {
            thread.complete(name);
            onFx.complete(Platform.isFxApplicationThread());
          },
          thread::completeExceptionally);

      assertThat(thread.get(30, TimeUnit.SECONDS)).isEqualTo("firmador-trabajo");
      assertThat(onFx.get(30, TimeUnit.SECONDS)).isTrue();
    }
  }

  @Test
  void backgroundChecksRunOnTheirOwnThread()
      throws InterruptedException, ExecutionException, TimeoutException {
    try (FxExecutor executor = new FxExecutor()) {
      CompletableFuture<String> thread = new CompletableFuture<>();

      executor.runInBackground(
          () -> Thread.currentThread().getName(), thread::complete, thread::completeExceptionally);

      assertThat(thread.get(30, TimeUnit.SECONDS)).isEqualTo("firmador-revision");
    }
  }

  @Test
  void aFailureReachesTheWindowAndTheNextTaskStillRuns()
      throws InterruptedException, ExecutionException, TimeoutException {
    try (FxExecutor executor = new FxExecutor()) {
      CompletableFuture<Throwable> exception = new CompletableFuture<>();
      CompletableFuture<Throwable> error = new CompletableFuture<>();
      CompletableFuture<String> after = new CompletableFuture<>();

      executor.run(
          () -> {
            throw new java.io.IOException("sin acceso");
          },
          ignored -> exception.complete(null),
          exception::complete);
      executor.run(
          () -> {
            throw new AssertionError("falla grave");
          },
          ignored -> error.complete(null),
          error::complete);
      executor.run(() -> "sigue", after::complete, after::completeExceptionally);

      assertThat(exception.get(30, TimeUnit.SECONDS)).hasMessage("sin acceso");
      assertThat(error.get(30, TimeUnit.SECONDS)).isInstanceOf(AssertionError.class);
      assertThat(after.get(30, TimeUnit.SECONDS)).isEqualTo("sigue");
    }
  }

  @Test
  void closingLetsTheCurrentTaskFinish() throws InterruptedException {
    AtomicBoolean finished = new AtomicBoolean();
    CountDownLatch started = new CountDownLatch(1);
    FxExecutor executor = new FxExecutor();
    executor.run(
        () -> {
          started.countDown();
          Thread.sleep(300);
          finished.set(true);
          return null;
        },
        ignored -> {},
        ignored -> {});

    assertThat(started.await(30, TimeUnit.SECONDS)).isTrue();
    executor.close();

    assertThat(finished).isTrue();
  }
}
