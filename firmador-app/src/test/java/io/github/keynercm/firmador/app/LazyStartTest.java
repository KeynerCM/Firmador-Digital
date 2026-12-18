package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** La ayuda, la versión y el sello de ejemplo no arman DSS, PDFBox ni la red (auditoría §5). */
class LazyStartTest {

  private final AtomicInteger created = new AtomicInteger();
  private final StringWriter text = new StringWriter();

  /** Servicios que cuentan cuántas veces se piden y fallan: ninguna de estas órdenes los usa. */
  private Wiring services() {
    created.incrementAndGet();
    throw new IllegalStateException("sin servicios");
  }

  private int run(String... args) {
    PrintWriter writer = new PrintWriter(text, true);
    return FirmadorCli.commandLine(writer, writer, this::services).execute(args);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "--help",
        "--version",
        "certificados --help",
        "firmar --help",
        "validar --help",
        "ampliar --help",
        "lote --help",
        "sello --help"
      })
  void helpAndVersionDoNotStartTheServices(String args) {
    assertThat(run(args.split(" "))).isZero();
    assertThat(created).hasValue(0);
  }

  @Test
  void aCommandStartsTheServicesWhenItRuns() {
    assertThat(run("validar", "no-existe.pdf")).isEqualTo(1);

    assertThat(created).hasValue(1);
    assertThat(text.toString()).contains("sin servicios");
  }

  @Test
  void theServicesAreCreatedOnlyOnce() {
    AtomicInteger calls = new AtomicInteger();
    Supplier<Wiring> once =
        FirmadorCli.once(() -> {
          calls.incrementAndGet();
          return null;
        });

    assertThat(once.get()).isNull();
    assertThat(once.get()).isNull();

    assertThat(calls).hasValue(1);
  }
}
