package io.github.keynercm.firmador.app;

import io.github.keynercm.firmador.ui.FirmadorDesktop;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.util.Arrays;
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
    CommandLine commandLine = new CommandLine(new RootCommand(), new Factory());
    commandLine.setOut(out);
    commandLine.setErr(err);
    commandLine.setExecutionExceptionHandler(new ErrorHandler());
    return commandLine.execute(args);
  }

  /** Crea los comandos con las dependencias de producción. */
  private static final class Factory implements CommandLine.IFactory {
    private final CommandLine.IFactory fallback = CommandLine.defaultFactory();
    private final Wiring wiring = Wiring.production();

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
      err.println("Error: " + exception.getMessage());
      if (parseResult.originalArgs().contains("--depurar")) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
          err.println("  causa: " + cause.getClass().getName() + ": " + cause.getMessage());
        }
      }
      return 1;
    }
  }
}
