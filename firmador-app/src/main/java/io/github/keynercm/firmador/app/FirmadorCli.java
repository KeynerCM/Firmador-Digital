package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import io.github.keynercm.firmador.domain.i18n.Language;
import io.github.keynercm.firmador.domain.i18n.Translator;
import io.github.keynercm.firmador.ui.FirmadorDesktop;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.function.Supplier;
import picocli.CommandLine;

/** Punto de entrada: la interfaz gráfica sin argumentos, o la línea de comandos con ellos. */
public final class FirmadorCli {

  private FirmadorCli() {}

  /**
   * Ejecuta la aplicación.
   *
   * @param args argumentos de la línea de comandos
   */
  public static void main(String[] args) {
    // Los avisos técnicos de DSS (por ejemplo, CRL emitidas antes de la hora de la firma) no
    // cambian el resultado; solo se muestran con --depurar.
    boolean debug = Arrays.asList(args).contains("--depurar");
    System.setProperty("org.slf4j.simpleLogger.defaultLogLevel", debug ? "warn" : "error");
    // PDFBox registra como error que no puede liberar memoria mapeada con JPMS; es inofensivo.
    System.setProperty("org.slf4j.simpleLogger.log.org.apache.pdfbox.io.IOUtils", "off");
    // La línea de comandos habla el idioma del sistema; la ventana, el elegido en Ajustes.
    Translator.setLanguage(Language.of(Locale.getDefault()));
    if (args.length == 0) {
      // Sin argumentos se abre la interfaz gráfica; con argumentos, la línea de comandos.
      FirmadorDesktop.launch(Wiring.production().desktop());
      return;
    }
    System.exit(run(args, writerFor(System.out), writerFor(System.err)));
  }

  /** Usa la codificación de la consola para que las tildes se muestren bien en cada sistema. */
  private static PrintWriter writerFor(PrintStream stream) {
    return new PrintWriter(new OutputStreamWriter(stream, stream.charset()), true);
  }

  static int run(String[] args, PrintWriter out, PrintWriter err) {
    return commandLine(out, err).execute(args);
  }

  /** Arma la línea de comandos con la ayuda en el idioma actual. */
  static CommandLine commandLine(PrintWriter out, PrintWriter err) {
    return commandLine(out, err, Wiring::production);
  }

  /**
   * Arma la línea de comandos con unos servicios que se crean recién cuando un comando los usa:
   * {@code --help}, {@code --version} y {@code sello} no cargan DSS, PDFBox ni la red.
   */
  static CommandLine commandLine(PrintWriter out, PrintWriter err, Supplier<Wiring> wiring) {
    CommandLine commandLine = new CommandLine(new RootCommand(), new Factory(once(wiring)));
    commandLine.setOut(out);
    commandLine.setErr(err);
    commandLine.setExecutionExceptionHandler(new ErrorHandler());
    // En español, las descripciones son las de las anotaciones y el archivo solo trae los títulos;
    // en inglés, todo sale del archivo.
    commandLine.setResourceBundle(
        ResourceBundle.getBundle(
            "io.github.keynercm.firmador.app.cli", Translator.language().locale()));
    return commandLine;
  }

  /** Devuelve siempre los mismos servicios, creados la primera vez que se piden. */
  static Supplier<Wiring> once(Supplier<Wiring> create) {
    return new Supplier<>() {
      private boolean done;
      private Wiring created;

      @Override
      public synchronized Wiring get() {
        if (!done) {
          created = create.get();
          done = true;
        }
        return created;
      }
    };
  }

  /** Crea los comandos con las dependencias de producción. */
  private static final class Factory implements CommandLine.IFactory {
    private final CommandLine.IFactory fallback = CommandLine.defaultFactory();
    private final Supplier<Wiring> wiring;

    Factory(Supplier<Wiring> wiring) {
      this.wiring = wiring;
    }

    @Override
    public <K> K create(Class<K> type) throws Exception {
      if (type == ListCertificatesCommand.class) {
        return type.cast(new ListCertificatesCommand(wiring));
      }
      if (type == SignCommand.class) {
        return type.cast(new SignCommand(wiring));
      }
      if (type == ValidateCommand.class) {
        return type.cast(new ValidateCommand(wiring));
      }
      if (type == ExtendCommand.class) {
        return type.cast(new ExtendCommand(wiring));
      }
      if (type == BatchCommand.class) {
        return type.cast(new BatchCommand(wiring));
      }
      return fallback.create(type);
    }
  }

  /** Muestra errores al usuario sin trazas; con {@code --depurar} agrega la cadena de causas. */
  private static final class ErrorHandler implements CommandLine.IExecutionExceptionHandler {
    @Override
    public int handleExecutionException(
        Exception exception, CommandLine commandLine, CommandLine.ParseResult parseResult) {
      PrintWriter err = commandLine.getErr();
      err.println(tr("Error: %s", exception.getMessage()));
      if (parseResult.originalArgs().contains("--depurar")) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
          err.println(tr("  causa: %s: %s", cause.getClass().getName(), cause.getMessage()));
        }
      }
      return 1;
    }
  }
}
