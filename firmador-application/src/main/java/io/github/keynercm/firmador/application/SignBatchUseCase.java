package io.github.keynercm.firmador.application;

import static io.github.keynercm.firmador.application.Texts.tr;

import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.TokenException;
import io.github.keynercm.firmador.domain.VisibleStamp;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * Firma varios documentos con la misma llave, plantilla y posición relativa del sello (RF-07).
 *
 * <p>Cada documento pasa por {@link SignDocumentUseCase}, así que cada firma se verifica en nivel
 * LTA. Si un documento falla, se anota el motivo y se sigue con el siguiente; el lote se puede
 * cancelar entre un documento y otro.
 *
 * <p>Un error de la tarjeta ({@link TokenException}) detiene el lote: seguir intentando con un PIN
 * incorrecto descontaría intentos hasta bloquear la tarjeta. Los documentos restantes se informan
 * como no firmados.
 */
public final class SignBatchUseCase {

  /** Cantidad máxima de documentos por lote. */
  public static final int MAX_DOCUMENTS = 200;

  private final SignDocumentUseCase signDocument;
  private final PdfPreview pages;

  /**
   * Crea el caso de uso.
   *
   * @param signDocument firma de un documento con autoverificación
   * @param pages lectura del tamaño de las páginas, para ubicar el sello
   */
  public SignBatchUseCase(SignDocumentUseCase signDocument, PdfPreview pages) {
    this.signDocument = Objects.requireNonNull(signDocument, "signDocument");
    this.pages = Objects.requireNonNull(pages, "pages");
  }

  /** Recibe el avance del lote. */
  @FunctionalInterface
  public interface Progress {
    /**
     * Informa que un documento terminó.
     *
     * @param done documentos terminados, contando este
     * @param total documentos del lote
     * @param result resultado de este documento
     */
    void finished(int done, int total, BatchItemResult result);
  }

  /**
   * Firma los documentos.
   *
   * @param items documentos del lote, en orden
   * @param documents lectura y escritura de los documentos
   * @param settings llave, sello y detalles comunes
   * @param token dispositivo con la llave, ya abierto
   * @param progress avance, documento por documento
   * @param cancelled se consulta antes de cada documento; si devuelve {@code true}, el lote se
   *     detiene y los documentos restantes no se firman
   * @param <I> identificador de cada documento
   * @return resultado de cada documento procesado
   */
  public <I> List<BatchItemResult> signAll(
      List<I> items,
      BatchDocuments<I> documents,
      BatchSettings settings,
      SignatureToken token,
      Progress progress,
      BooleanSupplier cancelled) {
    Objects.requireNonNull(items, "items");
    Objects.requireNonNull(documents, "documents");
    Objects.requireNonNull(settings, "settings");
    Objects.requireNonNull(token, "token");
    Objects.requireNonNull(progress, "progress");
    Objects.requireNonNull(cancelled, "cancelled");
    if (items.isEmpty()) {
      throw new IllegalArgumentException(tr("El lote no tiene documentos"));
    }
    if (items.size() > MAX_DOCUMENTS) {
      throw new IllegalArgumentException(
          tr("El lote admite hasta %d documentos a la vez", MAX_DOCUMENTS));
    }

    List<BatchItemResult> results = new ArrayList<>();
    Optional<String> stoppedBy = Optional.empty();
    for (I item : items) {
      BatchItemResult result;
      if (stoppedBy.isPresent()) {
        result = BatchItemResult.failedByCard(documents.name(item), stoppedBy.get());
      } else if (cancelled.getAsBoolean()) {
        break;
      } else {
        try {
          result = signOne(item, documents, settings, token);
        } catch (TokenException e) {
          result = BatchItemResult.failedByCard(documents.name(item), message(e));
          stoppedBy =
              Optional.of(
                  tr(
                      "No se firmó: el lote se detuvo por un problema con la tarjeta (%s)",
                      message(e)));
        }
      }
      results.add(result);
      progress.finished(results.size(), items.size(), result);
    }
    return List.copyOf(results);
  }

  private <I> BatchItemResult signOne(
      I item, BatchDocuments<I> documents, BatchSettings settings, SignatureToken token) {
    String name = documents.name(item);
    try {
      PdfDocument document = documents.read(item);
      SignatureRequest request =
          new SignatureRequest(
              document,
              settings.key(),
              settings.reason(),
              settings.location(),
              stampFor(document, settings));
      PdfDocument signed = signDocument.sign(request, token);
      return BatchItemResult.signed(name, documents.write(item, signed));
    } catch (TokenException e) {
      throw e;
    } catch (IOException | RuntimeException e) {
      return BatchItemResult.failed(name, message(e));
    }
  }

  private Optional<VisibleStamp> stampFor(PdfDocument document, BatchSettings settings) {
    if (settings.template().isEmpty()) {
      return Optional.empty();
    }
    StampTemplate template = settings.template().get();
    StampPlacement placement = settings.position().placementIn(pages.pageSizes(document), template);
    return Optional.of(new VisibleStamp(template, placement, settings.jobTitle()));
  }

  private static String message(Exception e) {
    String message = e.getMessage();
    return message == null || message.isBlank() ? tr("Error inesperado.") : message;
  }
}
