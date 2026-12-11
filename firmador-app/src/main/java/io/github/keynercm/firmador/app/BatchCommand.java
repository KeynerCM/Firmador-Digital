package io.github.keynercm.firmador.app;

import io.github.keynercm.firmador.application.BatchDocuments;
import io.github.keynercm.firmador.application.BatchItemResult;
import io.github.keynercm.firmador.application.BatchSettings;
import io.github.keynercm.firmador.application.SignBatchUseCase;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.RelativeStampPosition;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.StampTemplate;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.Stream;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/** Firma varios PDF con el mismo certificado, sello y posición. */
@Command(
    name = "lote",
    mixinStandardHelpOptions = true,
    description = {
      "Firma varios PDF en nivel PAdES-BASELINE-LTA con el mismo certificado, sello y posición.",
      "Si un documento falla se sigue con el siguiente; un error de la tarjeta detiene el lote.",
      "Nunca reemplaza archivos: cada firmado se guarda como <nombre>-firmado.pdf."
    })
final class BatchCommand implements Callable<Integer> {

  /** Margen del sello respecto del borde, en puntos, para las posiciones predefinidas. */
  static final double MARGIN = 36;

  /** Página de referencia (carta) para convertir el margen en una posición relativa. */
  private static final double REFERENCE_WIDTH = 612;

  private static final double REFERENCE_HEIGHT = 792;

  /** Formas aceptadas de pedir la última página. */
  private static final Set<String> LAST_PAGE =
      Set.of("ultima", "última", "Ultima", "Última", "ULTIMA", "ÚLTIMA");

  /** Ubicación en un eje: junto al borde inicial, al centro o junto al borde final. */
  enum Edge {
    /** Izquierda o arriba. */
    START,
    /** Centro. */
    MIDDLE,
    /** Derecha o abajo. */
    END
  }

  /** Posiciones predefinidas del sello. */
  enum Corner {
    /** Abajo a la derecha. */
    ABAJO_DERECHA(Edge.END, Edge.END),
    /** Abajo a la izquierda. */
    ABAJO_IZQUIERDA(Edge.START, Edge.END),
    /** Arriba a la derecha. */
    ARRIBA_DERECHA(Edge.END, Edge.START),
    /** Arriba a la izquierda. */
    ARRIBA_IZQUIERDA(Edge.START, Edge.START),
    /** Centrado. */
    CENTRO(Edge.MIDDLE, Edge.MIDDLE);

    private final Edge x;
    private final Edge y;

    Corner(Edge x, Edge y) {
      this.x = x;
      this.y = y;
    }
  }

  private final Wiring wiring;

  @Spec picocli.CommandLine.Model.CommandSpec spec;

  @Parameters(
      paramLabel = "ENTRADA",
      arity = "1..*",
      description = "PDF a firmar, o carpetas cuyos PDF se firman (sin subcarpetas).")
  List<Path> inputs;

  @Option(
      names = {"-o", "--carpeta-salida"},
      paramLabel = "CARPETA",
      description = "Carpeta para los firmados (por defecto, junto a cada original).")
  Path outputDirectory;

  @Option(
      names = "--sello",
      paramLabel = "PLANTILLA",
      description = "Plantilla del sello (.json) o 'predeterminado'. Sin esta opción, invisible.")
  String template;

  @Option(
      names = "--posicion",
      paramLabel = "POSICION",
      defaultValue = "ABAJO_DERECHA",
      description = "Posición del sello: ${COMPLETION-CANDIDATES} (por defecto: ${DEFAULT-VALUE}).")
  Corner corner;

  @Option(
      names = "--pagina",
      paramLabel = "N",
      defaultValue = "ultima",
      description = "Página del sello: un número desde 1, o 'ultima' (por defecto).")
  String page;

  @Option(
      names = "--ancho",
      paramLabel = "PUNTOS",
      description = "Ancho del sello (por defecto, el de la plantilla).")
  Double width;

  @Option(names = "--cargo", paramLabel = "TEXTO", description = "Cargo para la variable {cargo}.")
  String jobTitle;

  @Option(names = "--motivo", paramLabel = "TEXTO", description = "Motivo de las firmas.")
  String reason;

  @Option(names = "--lugar", paramLabel = "TEXTO", description = "Lugar de las firmas.")
  String location;

  @Option(
      names = "--certificado",
      paramLabel = "ID",
      description = "Id (o inicio del id) del certificado, si hay más de uno.")
  String certificateId;

  @Option(
      names = "--pkcs11",
      paramLabel = "RUTA",
      description = "Ruta absoluta de la librería PKCS#11 (en Windows es opcional).")
  Path pkcs11Library;

  @Option(
      names = "--slot",
      paramLabel = "ID",
      description = "Id del slot PKCS#11 (solo con --pkcs11; por defecto, el primero).")
  Integer pkcs11Slot;

  @Option(names = "--depurar", description = "Muestra la traza completa si hay un error.")
  boolean debug;

  BatchCommand(Wiring wiring) {
    this.wiring = wiring;
  }

  @Override
  public Integer call() throws IOException {
    PrintWriter out = spec.commandLine().getOut();
    List<Path> files = expand(inputs);
    if (outputDirectory != null && !Files.isDirectory(outputDirectory)) {
      throw new IllegalArgumentException("La carpeta de salida no existe: " + outputDirectory);
    }
    // Se valida el sello antes de abrir la tarjeta, para no pedir el PIN si la plantilla falla.
    Optional<StampTemplate> stampTemplate =
        template == null ? Optional.empty() : Optional.of(StampOptions.loadTemplate(template));
    double stampWidth =
        width != null ? width : stampTemplate.map(StampTemplate::width).orElse(200.0);
    RelativeStampPosition position = position(stampTemplate, stampWidth);

    List<BatchItemResult> results;
    try (SignatureToken token =
        Wiring.openToken(
            Optional.ofNullable(pkcs11Library),
            pkcs11Slot == null ? OptionalInt.empty() : OptionalInt.of(pkcs11Slot))) {
      SigningKey key =
          KeySelection.choose(wiring.listSigningKeys().usableKeys(token), certificateId);
      out.println("Firmando " + files.size() + " documentos con: " + key.subjectName());
      BatchSettings settings =
          new BatchSettings(
              key,
              Optional.ofNullable(reason),
              Optional.ofNullable(location),
              stampTemplate,
              position,
              Optional.ofNullable(jobTitle));
      results =
          wiring
              .signBatch()
              .signAll(
                  files,
                  new DiskBatch(outputDirectory),
                  settings,
                  token,
                  (done, total, result) ->
                      out.printf(
                          "[%d/%d] %s: %s%n",
                          done,
                          total,
                          result.name(),
                          result
                              .output()
                              .map(path -> "firmado → " + path)
                              .orElseGet(() -> "NO firmado. " + result.error().orElse(""))),
                  () -> false);
    }
    long signed = results.stream().filter(BatchItemResult::isSigned).count();
    out.printf("%nFirmados: %d de %d.%n", signed, files.size());
    return signed == files.size() ? 0 : 1;
  }

  private RelativeStampPosition position(Optional<StampTemplate> stampTemplate, double stampWidth) {
    int pageNumber;
    boolean fromEnd;
    String normalized = page.strip();
    if (LAST_PAGE.contains(normalized)) {
      pageNumber = 1;
      fromEnd = true;
    } else {
      try {
        pageNumber = Integer.parseInt(normalized);
      } catch (NumberFormatException e) {
        throw new IllegalArgumentException("--pagina debe ser un número o 'ultima': " + page, e);
      }
      fromEnd = false;
    }
    double height = stampTemplate.map(t -> stampWidth / t.aspectRatio()).orElse(stampWidth / 3);
    return new RelativeStampPosition(
        pageNumber,
        fromEnd,
        ratio(corner.x, REFERENCE_WIDTH - stampWidth),
        ratio(corner.y, REFERENCE_HEIGHT - height),
        stampWidth);
  }

  /** Lleva una ubicación a una proporción que deja el margen en una hoja carta. */
  static double ratio(Edge edge, double free) {
    if (edge == Edge.MIDDLE) {
      return 0.5;
    }
    double margin = free <= 2 * MARGIN ? 0 : MARGIN / free;
    return edge == Edge.START ? margin : 1 - margin;
  }

  static List<Path> expand(List<Path> inputs) throws IOException {
    List<Path> files = new ArrayList<>();
    for (Path input : inputs) {
      if (Files.isDirectory(input)) {
        try (Stream<Path> children = Files.list(input)) {
          children
              .filter(Files::isRegularFile)
              .filter(path -> isPdf(path) && !isOwnOutput(path))
              .sorted()
              .forEach(files::add);
        }
      } else {
        files.add(input);
      }
    }
    if (files.isEmpty()) {
      throw new IllegalArgumentException("No se encontraron documentos PDF para firmar.");
    }
    if (files.size() > SignBatchUseCase.MAX_DOCUMENTS) {
      throw new IllegalArgumentException(
          "El lote admite hasta " + SignBatchUseCase.MAX_DOCUMENTS + " documentos a la vez.");
    }
    return files;
  }

  private static boolean isPdf(Path path) {
    return String.valueOf(path.getFileName()).toLowerCase(Locale.ROOT).endsWith(".pdf");
  }

  /** Evita volver a firmar los resultados de un lote anterior en la misma carpeta. */
  private static boolean isOwnOutput(Path path) {
    return OutputFiles.baseName(path).toLowerCase(Locale.ROOT).matches(".*-firmado( \\(\\d+\\))?");
  }

  /** Lee los PDF del disco y guarda cada firmado sin reemplazar archivos. */
  record DiskBatch(Path outputDirectory) implements BatchDocuments<Path> {

    @Override
    public String name(Path item) {
      return String.valueOf(item.getFileName());
    }

    @Override
    public PdfDocument read(Path item) throws IOException {
      if (Files.size(item) > PdfDocument.MAX_SIZE_BYTES) {
        throw new IOException("El documento supera el tamaño máximo de 100 MiB");
      }
      return PdfDocument.of(name(item), Files.readAllBytes(item));
    }

    @Override
    public String write(Path item, PdfDocument signed) throws IOException {
      Path next = OutputFiles.defaultOutput(item);
      Path target =
          OutputFiles.freePath(
              outputDirectory == null ? next : outputDirectory.resolve(next.getFileName()));
      OutputFiles.writeAtomically(target, signed.content(), false);
      return target.toString();
    }
  }
}
