package io.github.keynercm.firmador.adapter.pdfbox;

import static io.github.keynercm.firmador.adapter.pdfbox.Texts.tr;

import io.github.keynercm.firmador.domain.CertificateInfo;
import io.github.keynercm.firmador.domain.DocumentValidation;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.TimestampInfo;
import io.github.keynercm.firmador.domain.ValidationReportExporter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

/**
 * Informe de validación en PDF, legible por cualquier persona: datos del documento, veredicto de
 * cada firma y el detalle que también muestra GAUDI (firmante, hora certificada, nivel, revocación,
 * integridad y cambios posteriores).
 *
 * <p>Los textos que vienen del documento (nombres, mensajes del motor de validación) se recortan y
 * se limpian de caracteres de control antes de escribirlos.
 */
public final class PdfValidationReportExporter implements ValidationReportExporter {

  /** Largo máximo de un texto que viene del documento validado. */
  static final int MAX_TEXT = 300;

  /** Cantidad máxima de mensajes del motor de validación por firma y tipo. */
  static final int MAX_MESSAGES = 15;

  private static final float MARGIN = 50;
  private static final float LABEL_WIDTH = 118;
  private static final float BODY_SIZE = 9.5f;
  private static final float LINE = 13.5f;

  private static final float[] PRIMARY = {0.10f, 0.32f, 0.62f};
  private static final float[] OK = {0.11f, 0.53f, 0.29f};
  private static final float[] WARN = {0.72f, 0.45f, 0.02f};
  private static final float[] ERROR = {0.75f, 0.15f, 0.15f};
  private static final float[] TEXT = {0.13f, 0.13f, 0.15f};
  private static final float[] MUTED = {0.40f, 0.42f, 0.46f};
  private static final float[] RULE = {0.85f, 0.87f, 0.90f};

  private final ZoneId zone;
  private final String generator;

  /**
   * Crea el exportador.
   *
   * @param zone zona horaria con la que se muestran las horas
   * @param generator nombre y versión de la aplicación, para el pie del informe
   */
  public PdfValidationReportExporter(ZoneId zone, String generator) {
    this.zone = Objects.requireNonNull(zone, "zone");
    this.generator = Objects.requireNonNull(generator, "generator");
  }

  /** Fecha y hora con la zona, en el formato del idioma actual. */
  private String dateTime(Instant instant) {
    return DateTimeFormatter.ofPattern(tr("dd/MM/yyyy HH:mm:ss '(UTC'xxx')'"), Locale.ROOT)
        .withZone(zone)
        .format(instant);
  }

  @Override
  public ReportFormat format() {
    return ReportFormat.PDF;
  }

  @Override
  public byte[] export(DocumentValidation validation) {
    Objects.requireNonNull(validation, "validation");
    try (PDDocument document = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      PDType0Font regular = loadFont(document, "fonts/NotoSans-Regular.ttf");
      PDType0Font bold = loadFont(document, "fonts/NotoSans-Bold.ttf");
      try (Layout layout = new Layout(document, regular, bold)) {
        write(layout, validation);
        layout.finish(footer(validation));
      }
      describe(document, validation);
      document.save(out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new SigningException(tr("No se pudo generar el informe PDF."), e);
    }
  }

  private void write(Layout layout, DocumentValidation validation) throws IOException {
    layout.title(tr("Informe de validación de firmas"));
    layout.paragraph(
        tr("Validación PAdES con EU DSS contra la raíz nacional de Costa Rica."), MUTED, BODY_SIZE);
    layout.space(10);

    layout.heading(tr("Documento"), PRIMARY);
    layout.field(tr("Nombre"), clean(validation.documentName()));
    layout.field("SHA-256", validation.sha256());
    layout.field(
        tr("Tamaño"), String.format(Locale.ROOT, "%,d bytes", validation.size()).replace(',', ' '));
    layout.field(tr("Validado el"), dateTime(validation.validatedAt()));
    layout.space(8);

    List<SignatureCheck> signatures = validation.report().signatures();
    long longTerm = signatures.stream().filter(SignatureCheck::isValidLongTerm).count();
    if (signatures.isEmpty()) {
      layout.banner(tr("El documento no tiene firmas."), MUTED);
    } else if (longTerm == signatures.size()) {
      layout.banner(
          signatures.size() == 1
              ? tr("La firma es válida a largo plazo.")
              : tr("Las %d firmas son válidas a largo plazo.", signatures.size()),
          OK);
    } else {
      layout.banner(
          tr("%d de %d firmas son válidas a largo plazo.", longTerm, signatures.size()), WARN);
    }

    for (int i = 0; i < signatures.size(); i++) {
      layout.space(12);
      writeSignature(layout, signatures.get(i), i + 1, signatures.size());
    }

    layout.space(16);
    layout.paragraph(
        tr(
            "Este informe resume la validación técnica hecha por Firmador Digital en el momento"
                + " indicado. Los mensajes del motor de validación se muestran como los entrega EU"
                + " DSS (en inglés). Para efectos oficiales, el documento también puede verificarse"
                + " en el validador del Banco Central de Costa Rica."),
        MUTED,
        8.5f);
  }

  private void writeSignature(Layout layout, SignatureCheck check, int number, int total)
      throws IOException {
    float[] tone =
        switch (check.verdict()) {
          case VALID_LONG_TERM -> OK;
          case VALID_SHORT_TERM, INDETERMINATE -> WARN;
          case INVALID -> ERROR;
        };
    layout.heading(tr("Firma %d de %d · %s", number, total, check.verdict().description()), tone);
    Optional<SignatureDetails> details = check.details();
    Optional<CertificateInfo> signer = details.flatMap(SignatureDetails::signer);

    if (details.map(SignatureDetails::hasSuspiciousChanges).orElse(false)) {
      layout.field(
          tr("Atención"),
          tr(
              "El documento tuvo cambios después de esta firma que pueden alterar lo que se ve."
                  + " Revise los cambios posteriores."));
    }
    layout.field(tr("Firmante"), clean(check.signerName()));
    signer
        .flatMap(CertificateInfo::holderId)
        .ifPresent(id -> layout.field(tr("Identificación"), clean(id)));
    layout.field(
        tr("Nivel"),
        check
            .level()
            .map(level -> "PAdES-BASELINE-" + level.name().substring(2))
            .orElse(tr("No corresponde a un nivel PAdES Baseline")));
    layout.field(
        tr("Resultado técnico"),
        check.indication().name() + check.subIndication().map(sub -> " / " + sub).orElse(""));
    layout.field(
        tr("Hora declarada"),
        check.signingTime().map(this::dateTime).orElse(tr("No declarada por el firmante")));
    layout.field(
        tr("Hora certificada"),
        details
            .flatMap(SignatureDetails::certifiedTime)
            .map(this::dateTime)
            .orElse(
                details
                        .map(SignatureDetails::timestamps)
                        .filter(list -> !list.isEmpty())
                        .isPresent()
                    ? tr(
                        "Ningún sello de tiempo es válido: no hay prueba confiable de cuándo se firmó")
                    : tr("Sin sello de tiempo: no hay prueba de cuándo se firmó")));

    if (details.isEmpty()) {
      return;
    }
    SignatureDetails detail = details.get();
    signer.ifPresent(certificate ->
        layout.field(
            tr("Certificado"),
            tr(
                "Emitido por %s · serie %s · vigente del %s al %s",
                clean(certificate.issuerName()),
                clean(certificate.serialNumber()),
                date(certificate.notBefore()),
                date(certificate.notAfter()))));
    layout.field(
        tr("Cadena de confianza"),
        detail.chainTrusted()
            ? tr("Llega a una raíz de confianza")
            : tr("No llega a una raíz de confianza"));
    layout.field(tr("Integridad"), integrity(detail));
    layout.field(
        tr("Revocación"),
        detail.revocation().status().description()
            + detail
                .revocation()
                .source()
                .map(source -> tr(" · según %s", clean(source)))
                .orElse("")
            + detail.revocation().producedAt().map(at -> tr(" del %s", dateTime(at))).orElse("")
            + detail
                .revocation()
                .revokedAt()
                .map(at -> tr(" · revocado el %s", dateTime(at)))
                .orElse(""));
    layout.field(
        tr("Sellos de tiempo"),
        detail.timestamps().isEmpty() ? List.of(tr("Ninguno")) : timestamps(detail.timestamps()));
    layout.field(
        tr("Cambios posteriores"),
        detail.laterChanges().isEmpty()
            ? List.of(tr("Ninguno: el documento no cambió después de esta firma"))
            : detail.laterChanges().stream().map(LaterChange::description).toList());
    if (!detail.errors().isEmpty()) {
      layout.field(tr("Errores (DSS)"), messages(detail.errors()));
    }
    if (!detail.warnings().isEmpty()) {
      layout.field(tr("Advertencias (DSS)"), messages(detail.warnings()));
    }
  }

  private static String integrity(SignatureDetails detail) {
    if (detail.signatureIntact() && detail.signedDataIntact()) {
      return tr("La firma y el contenido firmado están intactos");
    }
    if (!detail.signedDataIntact()) {
      return tr("El contenido firmado fue alterado o no se encontró");
    }
    return tr("El valor de la firma no corresponde al certificado");
  }

  private List<String> timestamps(List<TimestampInfo> timestamps) {
    return timestamps.stream()
        .map(timestamp ->
            timestamp.kind().description()
                + " · "
                + dateTime(timestamp.productionTime())
                + " · "
                + clean(timestamp.producer())
                + (timestamp.valid() ? tr(" · válido") : tr(" · no válido")))
        .toList();
  }

  private static List<String> messages(List<String> messages) {
    List<String> shown = new ArrayList<>();
    messages.stream()
        .limit(MAX_MESSAGES)
        .map(PdfValidationReportExporter::clean)
        .forEach(shown::add);
    if (messages.size() > MAX_MESSAGES) {
      shown.add(tr("… y %d más", messages.size() - MAX_MESSAGES));
    }
    return shown;
  }

  private String footer(DocumentValidation validation) {
    return generator + " · " + clean(validation.documentName());
  }

  private String date(Instant instant) {
    return DateTimeFormatter.ofPattern(tr("dd/MM/yyyy"), Locale.ROOT)
        .withZone(zone)
        .format(instant);
  }

  private void describe(PDDocument document, DocumentValidation validation) {
    PDDocumentInformation info = document.getDocumentInformation();
    info.setTitle(tr("Informe de validación: %s", clean(validation.documentName())));
    info.setCreator(generator);
    info.setProducer(generator);
    Calendar created = GregorianCalendar.from(validation.validatedAt().atZone(zone));
    info.setCreationDate(created);
  }

  /**
   * Limpia y recorta un texto que viene del documento validado (firmante, emisor, TSA). Se aplica a
   * cada dato por separado, antes de componer la línea: así recortar un nombre muy largo nunca se
   * lleva lo que va detrás, como «· no válido» o la fecha de revocación.
   */
  static String clean(String text) {
    String cleaned = visibleText(text);
    return cleaned.length() > MAX_TEXT ? cleaned.substring(0, MAX_TEXT) + "…" : cleaned;
  }

  /**
   * Cambia por espacios los caracteres de control, los de formato (entre ellos los que invierten la
   * dirección del texto, U+202A–U+202E y U+2066–U+2069, con los que un nombre puede aparentar otro)
   * y los separadores de línea y párrafo.
   */
  static String visibleText(String text) {
    StringBuilder builder = new StringBuilder();
    text.codePoints()
        .map(codePoint -> visible(codePoint) ? codePoint : ' ')
        .forEach(builder::appendCodePoint);
    return builder.toString().strip();
  }

  private static boolean visible(int codePoint) {
    int type = Character.getType(codePoint);
    return !Character.isISOControl(codePoint)
        && type != Character.FORMAT
        && type != Character.LINE_SEPARATOR
        && type != Character.PARAGRAPH_SEPARATOR;
  }

  private static PDType0Font loadFont(PDDocument document, String resource) throws IOException {
    try (InputStream in = PdfValidationReportExporter.class.getResourceAsStream(resource)) {
      if (in == null) {
        throw new IOException("Falta la fuente incluida: " + resource);
      }
      return PDType0Font.load(document, in, true);
    }
  }

  /** Composición de páginas A4 con texto ajustado al ancho y saltos de página automáticos. */
  private static final class Layout implements AutoCloseable {

    private final PDDocument document;
    private final PDType0Font regular;
    private final PDType0Font bold;
    private final float width = PDRectangle.A4.getWidth() - 2 * MARGIN;
    private PDPageContentStream content;
    private float y;

    Layout(PDDocument document, PDType0Font regular, PDType0Font bold) throws IOException {
      this.document = document;
      this.regular = regular;
      this.bold = bold;
      newPage();
    }

    void title(String text) throws IOException {
      ensure(30);
      text(text, bold, 18, MARGIN, PRIMARY);
      y -= 22;
    }

    void heading(String text, float[] color) throws IOException {
      List<String> lines = wrap(text, bold, 11.5f, width - 12);
      ensure(lines.size() * 15 + 10);
      fill(MARGIN, y - lines.size() * 15 + 9, 4, lines.size() * 15 + 2, color);
      for (String line : lines) {
        text(line, bold, 11.5f, MARGIN + 12, color);
        y -= 15;
      }
      y -= 4;
    }

    void banner(String text, float[] color) throws IOException {
      List<String> lines = wrap(text, bold, 11, width - 24);
      float height = lines.size() * 15 + 14;
      ensure(height + 4);
      fill(MARGIN, y - height + 12, width, height, tint(color));
      fill(MARGIN, y - height + 12, 4, height, color);
      y -= 7;
      for (String line : lines) {
        text(line, bold, 11, MARGIN + 14, color);
        y -= 15;
      }
      y -= 4;
    }

    void field(String label, String value) {
      field(label, List.of(value));
    }

    void field(String label, List<String> values) {
      try {
        List<List<String>> wrapped = new ArrayList<>();
        int lines = 0;
        for (String value : values) {
          // Sin recortar: cada dato externo ya se recortó al componer la línea.
          List<String> valueLines =
              wrap(visibleText(value), regular, BODY_SIZE, width - LABEL_WIDTH);
          wrapped.add(valueLines);
          lines += valueLines.size();
        }
        ensure(Math.min(lines, 4) * LINE);
        text(label, bold, BODY_SIZE, MARGIN, MUTED);
        for (List<String> valueLines : wrapped) {
          for (String line : valueLines) {
            ensure(LINE);
            text(line, regular, BODY_SIZE, MARGIN + LABEL_WIDTH, TEXT);
            y -= LINE;
          }
        }
        stroke(MARGIN, y + LINE - 10, width);
        y -= 3;
      } catch (IOException e) {
        throw new SigningException(tr("No se pudo generar el informe PDF."), e);
      }
    }

    void paragraph(String text, float[] color, float size) throws IOException {
      List<String> lines = wrap(text, regular, size, width);
      ensure(lines.size() * (size + 4.5f));
      for (String line : lines) {
        text(line, regular, size, MARGIN, color);
        y -= size + 4.5f;
      }
    }

    void space(float amount) {
      y -= amount;
    }

    /** Cierra la última página y escribe el pie con el número de página en todas. */
    void finish(String footer) throws IOException {
      closeContent();
      int total = document.getNumberOfPages();
      for (int i = 0; i < total; i++) {
        PDPage page = document.getPage(i);
        try (PDPageContentStream stream =
            new PDPageContentStream(
                document, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
          content = stream;
          stroke(MARGIN, 42, width);
          String left = fit(footer, regular, 7.5f, width - 80);
          text(left, regular, 7.5f, MARGIN, MUTED, 30);
          String right = tr("Página %d de %d", i + 1, total);
          float rightWidth = regular.getStringWidth(right) / 1000 * 7.5f;
          text(right, regular, 7.5f, MARGIN + width - rightWidth, MUTED, 30);
        } finally {
          content = null;
        }
      }
    }

    /** Cierra la página en curso si quedó abierta, por ejemplo tras un error. */
    @Override
    public void close() throws IOException {
      closeContent();
    }

    private void closeContent() throws IOException {
      if (content != null) {
        PDPageContentStream open = content;
        content = null;
        open.close();
      }
    }

    private void ensure(float needed) throws IOException {
      if (y - needed < 60) {
        closeContent();
        newPage();
      }
    }

    private void newPage() throws IOException {
      PDPage page = new PDPage(PDRectangle.A4);
      document.addPage(page);
      content = new PDPageContentStream(document, page);
      y = PDRectangle.A4.getHeight() - MARGIN - 10;
    }

    private void text(String text, PDType0Font font, float size, float x, float[] color)
        throws IOException {
      text(text, font, size, x, color, y);
    }

    private void text(String text, PDType0Font font, float size, float x, float[] color, float at)
        throws IOException {
      content.beginText();
      content.setFont(font, size);
      content.setNonStrokingColor(color[0], color[1], color[2]);
      content.newLineAtOffset(x, at);
      content.showText(printable(text, font));
      content.endText();
    }

    private void fill(float x, float bottom, float w, float h, float[] color) throws IOException {
      content.setNonStrokingColor(color[0], color[1], color[2]);
      content.addRect(x, bottom, w, h);
      content.fill();
    }

    private void stroke(float x, float at, float w) throws IOException {
      content.setStrokingColor(RULE[0], RULE[1], RULE[2]);
      content.setLineWidth(0.5f);
      content.moveTo(x, at);
      content.lineTo(x + w, at);
      content.stroke();
    }

    private static float[] tint(float[] color) {
      return new float[] {
        0.88f + color[0] * 0.12f, 0.88f + color[1] * 0.12f, 0.88f + color[2] * 0.12f
      };
    }

    /**
     * Parte el texto en líneas que caben en el ancho; corta palabras demasiado largas. Mide cada
     * carácter distinto una sola vez, así que el tiempo crece en proporción al largo del texto.
     */
    private static List<String> wrap(String text, PDType0Font font, float size, float maxWidth)
        throws IOException {
      Measure measure = new Measure(font, size);
      float space = measure.of(' ');
      List<String> lines = new ArrayList<>();
      StringBuilder line = new StringBuilder();
      float lineWidth = 0;
      for (String word : text.split(" ", -1)) {
        float wordWidth = measure.of(word);
        float candidate = line.isEmpty() ? wordWidth : lineWidth + space + wordWidth;
        if (candidate <= maxWidth) {
          if (!line.isEmpty()) {
            line.append(' ');
          }
          line.append(word);
          lineWidth = candidate;
          continue;
        }
        if (!line.isEmpty()) {
          lines.add(line.toString());
          line.setLength(0);
        }
        int start = 0;
        float partWidth = 0;
        for (int i = 0; i < word.length(); ) {
          int codePoint = word.codePointAt(i);
          float characterWidth = measure.of(codePoint);
          if (partWidth + characterWidth > maxWidth && i > start) {
            lines.add(word.substring(start, i));
            start = i;
            partWidth = 0;
          }
          partWidth += characterWidth;
          i += Character.charCount(codePoint);
        }
        line.append(word, start, word.length());
        lineWidth = partWidth;
      }
      if (!line.isEmpty() || lines.isEmpty()) {
        lines.add(line.toString());
      }
      return lines;
    }

    /** Recorta el texto con «…» para que quepa en el ancho. */
    private static String fit(String text, PDType0Font font, float size, float maxWidth)
        throws IOException {
      Measure measure = new Measure(font, size);
      if (measure.of(text) <= maxWidth) {
        return text;
      }
      float ellipsis = measure.of('…');
      float used = 0;
      int end = 0;
      while (end < text.length()) {
        int codePoint = text.codePointAt(end);
        float characterWidth = measure.of(codePoint);
        if (used + characterWidth + ellipsis > maxWidth) {
          break;
        }
        used += characterWidth;
        end += Character.charCount(codePoint);
      }
      return text.substring(0, end) + "…";
    }

    /** Ancho de los caracteres en una fuente y un tamaño, medido una vez por carácter. */
    private static final class Measure {
      private final PDType0Font font;
      private final float size;
      private final Map<Integer, Float> widths = new HashMap<>();

      Measure(PDType0Font font, float size) {
        this.font = font;
        this.size = size;
      }

      float of(String text) throws IOException {
        float total = 0;
        for (int i = 0; i < text.length(); ) {
          int codePoint = text.codePointAt(i);
          total += of(codePoint);
          i += Character.charCount(codePoint);
        }
        return total;
      }

      float of(int codePoint) throws IOException {
        Float known = widths.get(codePoint);
        if (known != null) {
          return known;
        }
        float measured = width(new String(Character.toChars(codePoint)), font, size);
        widths.put(codePoint, measured);
        return measured;
      }
    }

    private static float width(String text, PDType0Font font, float size) throws IOException {
      return font.getStringWidth(printable(text, font)) / 1000 * size;
    }

    /** Reemplaza por «?» los caracteres que la fuente no puede dibujar. */
    private static String printable(String text, PDType0Font font) {
      StringBuilder builder = new StringBuilder();
      text.codePoints()
          .forEach(codePoint -> {
            String character = new String(Character.toChars(codePoint));
            try {
              font.encode(character);
              builder.append(character);
            } catch (IOException | IllegalArgumentException e) {
              builder.append('?');
            }
          });
      return builder.toString();
    }
  }
}
