package io.github.keynercm.firmador.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.TokenException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.PasswordField;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** La espera del PIN, con un diálogo simulado (auditoría v2, V2-M1). */
@Timeout(120)
class PinPromptTest {

  private static final Duration LONG = Duration.ofSeconds(20);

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
  void returnsThePinTypedInTheDialog() {
    char[] pin = PinPrompt.ask(() -> Optional.of("1234".toCharArray()), LONG);

    assertThat(pin).containsExactly('1', '2', '3', '4');
  }

  @Test
  void aCancelledDialogStopsTheSigning() {
    assertThatThrownBy(() -> PinPrompt.ask(Optional::empty, LONG))
        .isInstanceOf(TokenException.class)
        .hasMessageContaining("canceló");
  }

  @Test
  void anErrorInTheDialogEndsTheWaitInsteadOfHanging() {
    assertThatThrownBy(() ->
            PinPrompt.ask(
                () -> {
                  throw new IllegalStateException("falla del diálogo");
                },
                LONG))
        .isInstanceOf(TokenException.class)
        .hasMessageContaining("No se pudo pedir el PIN");
  }

  @Test
  void aPinThatArrivesAfterTheWaitEndedIsWiped()
      throws InterruptedException, ExecutionException, TimeoutException {
    AtomicReference<char[]> late = new AtomicReference<>();
    CountDownLatch answered = new CountDownLatch(1);

    assertThatThrownBy(() ->
            PinPrompt.ask(
                () -> {
                  sleep(300);
                  char[] pin = "9876".toCharArray();
                  late.set(pin);
                  answered.countDown();
                  return Optional.of(pin);
                },
                Duration.ofMillis(50)))
        .isInstanceOf(TokenException.class);

    assertThat(answered.await(30, TimeUnit.SECONDS)).isTrue();
    onFxThread(() -> null);
    assertThat(late.get()).containsOnly('\0');
  }

  @Test
  void theCancelButtonIsTranslatedLikeTheRest()
      throws InterruptedException, ExecutionException, TimeoutException {
    List<ButtonType> buttons =
        onFxThread(() -> PinPrompt.dialog(new PasswordField()).getDialogPane().getButtonTypes());

    assertThat(buttons).hasSize(2);
    assertThat(buttons.get(1).getButtonData()).isEqualTo(ButtonBar.ButtonData.CANCEL_CLOSE);
    assertThat(buttons.get(1)).isNotSameAs(ButtonType.CANCEL);
    assertThat(buttons.get(1).getText()).isEqualTo("Cancelar");
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static <T> T onFxThread(java.util.function.Supplier<T> work)
      throws InterruptedException, ExecutionException, TimeoutException {
    CompletableFuture<T> result = new CompletableFuture<>();
    Platform.runLater(() -> result.complete(work.get()));
    // Holgado: con todos los módulos probándose a la vez, JavaFX puede tardar en responder.
    return result.get(30, TimeUnit.SECONDS);
  }
}
