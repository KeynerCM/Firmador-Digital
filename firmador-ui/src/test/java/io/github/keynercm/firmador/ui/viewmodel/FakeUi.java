package io.github.keynercm.firmador.ui.viewmodel;

import io.github.keynercm.firmador.application.ExtendToLongTermUseCase;
import io.github.keynercm.firmador.application.ListSigningKeysUseCase;
import io.github.keynercm.firmador.application.SignBatchUseCase;
import io.github.keynercm.firmador.application.SignDocumentUseCase;
import io.github.keynercm.firmador.application.ValidateDocumentUseCase;
import io.github.keynercm.firmador.domain.DigestAlgorithm;
import io.github.keynercm.firmador.domain.EncodedCertificate;
import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.PageImage;
import io.github.keynercm.firmador.domain.PageSize;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.domain.PdfSigner;
import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.StampBox;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.domain.ValidationReport;
import io.github.keynercm.firmador.domain.ValidationReportExporter;
import io.github.keynercm.firmador.domain.ValidationReportExporter.ReportFormat;
import io.github.keynercm.firmador.ui.DocumentFiles;
import io.github.keynercm.firmador.ui.Settings;
import io.github.keynercm.firmador.ui.SettingsStore;
import io.github.keynercm.firmador.ui.TemplateCatalog;
import io.github.keynercm.firmador.ui.UiServices;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Dobles de prueba de todos los servicios de la interfaz. */
final class FakeUi {

  static final Instant NOW = Instant.parse("2026-12-10T15:00:00Z");
  static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("America/Costa_Rica"));
  static final Path INPUT = Path.of("docs", "constancia.pdf");
  static final PageSize LETTER = new PageSize(612, 792);

  final List<SigningKey> keysOnCard = new ArrayList<>(List.of(key("firma-1", "ANA PÉREZ (FIRMA)")));

  /** Si la tarjeta simula el almacén de Windows, que se puede conservar abierto. */
  boolean reusableCard;

  /** Veces que se abrió, se leyó y se cerró la tarjeta. */
  int cardOpens;

  int cardReads;
  int cardCloses;
  final Map<Path, PdfDocument> written = new HashMap<>();
  final List<SignatureRequest> signRequests = new ArrayList<>();
  final List<StampValues> renderedValues = new ArrayList<>();
  final List<io.github.keynercm.firmador.domain.StampPlacement> stampPlacements = new ArrayList<>();
  List<PageSize> pages = List.of(LETTER, LETTER);
  RuntimeException signerFailure;
  final Map<String, RuntimeException> failingDocuments = new HashMap<>();
  ValidationReport validationReport = new ValidationReport(List.of());
  ValidationReport extendedReport = new ValidationReport(List.of());
  final Map<Path, byte[]> reports = new HashMap<>();
  final Map<String, StampTemplate> savedTemplates = new java.util.TreeMap<>();
  final Map<Path, StampTemplate> exportedTemplates = new HashMap<>();
  String rememberedTemplate;
  java.util.Set<io.github.keynercm.firmador.domain.ActiveContent> activeContent =
      java.util.Set.of();
  Settings settings = Settings.defaults();
  final List<Settings> savedSettings = new ArrayList<>();
  final List<io.github.keynercm.firmador.domain.SigningRecord> history = new ArrayList<>();
  java.io.IOException historyFailure;
  final java.util.Set<Path> missingFiles = new java.util.HashSet<>();
  java.io.IOException settingsFailure;

  static SigningKey key(String id, String name) {
    return new SigningKey(
        id,
        name,
        NOW.minusSeconds(3600),
        NOW.plusSeconds(3600),
        true,
        List.of(EncodedCertificate.ofDer(new byte[] {1})),
        Optional.of("CPF-01-0234-0567"));
  }

  /** Llave que venció hace un minuto. */
  static SigningKey expiredKey(String id, String name) {
    return new SigningKey(
        id,
        name,
        NOW.minusSeconds(7200),
        NOW.minusSeconds(60),
        true,
        List.of(EncodedCertificate.ofDer(new byte[] {1})),
        Optional.of("CPF-01-0234-0567"));
  }

  static StampTemplate template(String name, double width, double height) {
    return new StampTemplate(
        name,
        width,
        height,
        List.of(
            new StampElement.Text(new StampBox(0, 0, width, 10), "{nombre}", 8, false, "#000000")));
  }

  static PdfDocument pdf(String name) {
    return PdfDocument.of(name, ("%PDF-1.7 " + name).getBytes(StandardCharsets.US_ASCII));
  }

  static SignatureCheck check(String id, Indication indication, SignatureLevel level) {
    return new SignatureCheck(
        id,
        "ANA PÉREZ (FIRMA)",
        indication,
        Optional.empty(),
        Optional.of(level),
        Optional.of(NOW));
  }

  static SignatureCheck check(String id, boolean valid) {
    return new SignatureCheck(
        id,
        "ANA PÉREZ (FIRMA)",
        valid ? Indication.TOTAL_PASSED : Indication.INDETERMINATE,
        Optional.empty(),
        Optional.of(SignatureLevel.B_LTA),
        Optional.of(NOW));
  }

  UiServices services() {
    PdfSigner signer =
        (request, appearance, token, level) -> {
          if (signerFailure != null) {
            throw signerFailure;
          }
          RuntimeException failure = failingDocuments.get(request.document().name());
          if (failure != null) {
            throw failure;
          }
          signRequests.add(request);
          return pdf("firmado");
        };
    ValidationReport afterSigning = new ValidationReport(List.of(check("nueva", true)));
    io.github.keynercm.firmador.domain.SignatureValidator validator =
        document ->
            document.name().equals("firmado")
                ? afterSigning
                : document.name().equals("validar.pdf")
                    ? validationReport
                    : document.name().equals("validar-lta.pdf")
                        ? extendedReport
                        : new ValidationReport(List.of());
    PdfPreview preview =
        new PdfPreview() {
          @Override
          public List<PageSize> pageSizes(PdfDocument document) {
            return pages;
          }

          @Override
          public PageImage renderPage(PdfDocument document, int page, double scale) {
            int width = (int) Math.round(LETTER.width() * scale);
            int height = (int) Math.round(LETTER.height() * scale);
            return new PageImage(blankPage(width, height), width, height);
          }
        };
    DocumentFiles files =
        new DocumentFiles() {
          @Override
          public PdfDocument read(Path path) throws java.io.IOException {
            if (missingFiles.contains(path)) {
              throw new java.nio.file.NoSuchFileException(path.toString());
            }
            PdfDocument saved = written.get(path);
            return saved != null ? saved : pdf(String.valueOf(path.getFileName()));
          }

          @Override
          public Path signedPathFor(Path original) {
            String name = String.valueOf(original.getFileName());
            String signed = name.replace(".pdf", "") + settings.signedSuffix() + ".pdf";
            return settings
                .outputFolder()
                .map(folder -> folder.resolve(signed))
                .orElse(original.resolveSibling(signed));
          }

          @Override
          public Path signedPathIn(Path folder, Path original) {
            String name = String.valueOf(original.getFileName());
            return folder.resolve(name.replace(".pdf", "") + settings.signedSuffix() + ".pdf");
          }

          @Override
          public void writeChosen(Path path, PdfDocument document) {
            written.put(path, document);
          }

          @Override
          public Path extendedPathFor(Path original) {
            String name = String.valueOf(original.getFileName());
            return original.resolveSibling(name.replace(".pdf", "") + "-lta.pdf");
          }

          @Override
          public void writeReport(Path path, byte[] content) {
            reports.put(path, content.clone());
          }

          @Override
          public void writeNew(Path path, PdfDocument document) {
            written.put(path, document);
          }
        };
    TemplateCatalog templates =
        new TemplateCatalog() {
          @Override
          public StampTemplate defaultTemplate() {
            return template("Predeterminado", 220, 70);
          }

          @Override
          public StampTemplate load(Path path) {
            return template("Cargada", 100, 50);
          }

          @Override
          public List<StampTemplate> saved() {
            return savedTemplates.values().stream()
                .sorted(java.util.Comparator.comparing(StampTemplate::name))
                .toList();
          }

          @Override
          public void save(StampTemplate template) {
            savedTemplates.put(template.name(), template);
          }

          @Override
          public void delete(String name) {
            savedTemplates.remove(name);
          }

          @Override
          public void export(StampTemplate template, Path path) {
            exportedTemplates.put(path, template);
          }

          @Override
          public Optional<String> lastUsed() {
            return Optional.ofNullable(rememberedTemplate);
          }

          @Override
          public void rememberLastUsed(String name) {
            rememberedTemplate = name;
          }

          @Override
          public byte[] readImage(Path path) {
            return png(
                new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_ARGB));
          }
        };
    SignDocumentUseCase signDocument =
        new SignDocumentUseCase(
            signer,
            validator,
            (stamp, values) -> {
              renderedValues.add(values);
              stampPlacements.add(stamp.placement());
              return new RenderedStamp(new byte[] {1}, stamp.placement(), 10);
            },
            CLOCK);
    return new UiServices(
        signDocument,
        new ListSigningKeysUseCase(CLOCK),
        new ValidateDocumentUseCase(validator, CLOCK),
        new ExtendToLongTermUseCase((document, level) -> pdf("validar-lta.pdf"), validator),
        new SignBatchUseCase(signDocument, preview),
        List.of(exporter(ReportFormat.PDF, "%PDF-informe"), exporter(ReportFormat.JSON, "{}")),
        preview,
        document -> activeContent,
        (stamp, values) -> {
          renderedValues.add(values);
          return new RenderedStamp(
              stampImage(values.holderName()),
              stamp.placement(),
              stamp.placement().heightFor(stamp.template()));
        },
        () -> {
          cardOpens++;
          return new CardToken();
        },
        files,
        templates,
        new SettingsStore() {
          @Override
          public Settings current() {
            return settings;
          }

          @Override
          public void save(Settings next) throws java.io.IOException {
            if (settingsFailure != null) {
              throw settingsFailure;
            }
            savedSettings.add(next);
            settings = next;
          }
        },
        new io.github.keynercm.firmador.domain.SigningHistory() {
          @Override
          public List<io.github.keynercm.firmador.domain.SigningRecord> entries()
              throws java.io.IOException {
            if (historyFailure != null) {
              throw historyFailure;
            }
            return List.copyOf(history);
          }

          @Override
          public void add(io.github.keynercm.firmador.domain.SigningRecord record)
              throws java.io.IOException {
            if (historyFailure != null) {
              throw historyFailure;
            }
            history.addFirst(record);
          }

          @Override
          public void remove(io.github.keynercm.firmador.domain.SigningRecord record) {
            history.remove(record);
          }

          @Override
          public void clear() {
            history.clear();
          }
        },
        CLOCK);
  }

  private static ValidationReportExporter exporter(ReportFormat format, String content) {
    return new ValidationReportExporter() {
      @Override
      public ReportFormat format() {
        return format;
      }

      @Override
      public byte[] export(io.github.keynercm.firmador.domain.DocumentValidation validation) {
        return (content + " " + validation.documentName()).getBytes(StandardCharsets.UTF_8);
      }
    };
  }

  /** Página blanca con unas líneas grises que imitan texto. */
  static byte[] blankPage(int width, int height) {
    java.awt.image.BufferedImage image =
        new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
    java.awt.Graphics2D graphics = image.createGraphics();
    graphics.setColor(java.awt.Color.WHITE);
    graphics.fillRect(0, 0, width, height);
    graphics.setColor(new java.awt.Color(0xD5D9DE));
    for (int y = height / 8; y < height * 3 / 5; y += Math.max(12, height / 40)) {
      graphics.fillRect(width / 9, y, width * 7 / 9, Math.max(3, height / 160));
    }
    graphics.dispose();
    return png(image);
  }

  /** Sello sencillo: barra azul y nombre. */
  static byte[] stampImage(String name) {
    java.awt.image.BufferedImage image =
        new java.awt.image.BufferedImage(880, 280, java.awt.image.BufferedImage.TYPE_INT_ARGB);
    java.awt.Graphics2D graphics = image.createGraphics();
    graphics.setRenderingHint(
        java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
        java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    graphics.setColor(new java.awt.Color(0x2E75B6));
    graphics.fillRect(0, 16, 8, 248);
    graphics.setColor(new java.awt.Color(0x555555));
    graphics.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.PLAIN, 30));
    graphics.drawString("Firmado digitalmente por", 40, 70);
    graphics.setColor(new java.awt.Color(0x222222));
    graphics.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 46));
    graphics.drawString(name, 40, 140);
    graphics.dispose();
    return png(image);
  }

  static byte[] png(java.awt.image.BufferedImage image) {
    try (java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
      javax.imageio.ImageIO.write(image, "png", out);
      return out.toByteArray();
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }

  /** Tarjeta en memoria. */
  private final class CardToken implements SignatureToken {
    @Override
    public List<SigningKey> signingKeys() {
      cardReads++;
      if (keysOnCard.isEmpty()) {
        throw new SigningException("No hay tarjeta");
      }
      return List.copyOf(keysOnCard);
    }

    @Override
    public byte[] sign(SigningKey key, byte[] dataToSign, DigestAlgorithm digestAlgorithm) {
      return new byte[] {1};
    }

    @Override
    public boolean reusable() {
      return reusableCard;
    }

    @Override
    public void close() {
      cardCloses++;
    }
  }
}
