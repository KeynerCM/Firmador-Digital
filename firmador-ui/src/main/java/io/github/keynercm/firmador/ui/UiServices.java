package io.github.keynercm.firmador.ui;

import io.github.keynercm.firmador.application.ExtendToLongTermUseCase;
import io.github.keynercm.firmador.application.ListSigningKeysUseCase;
import io.github.keynercm.firmador.application.SignBatchUseCase;
import io.github.keynercm.firmador.application.SignDocumentUseCase;
import io.github.keynercm.firmador.application.ValidateDocumentUseCase;
import io.github.keynercm.firmador.domain.PdfContentInspector;
import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.domain.SigningHistory;
import io.github.keynercm.firmador.domain.StampRenderer;
import io.github.keynercm.firmador.domain.ValidationReportExporter;
import java.time.Clock;
import java.util.List;
import java.util.Objects;

/**
 * Piezas que la raíz de composición entrega a la interfaz.
 *
 * @param signDocument caso de uso de firma
 * @param listSigningKeys caso de uso para listar llaves de firma
 * @param validateDocument caso de uso de validación
 * @param extendToLongTerm caso de uso para ampliar firmas a LTA
 * @param signBatch caso de uso de firma por lotes
 * @param reportExporters exportadores del informe de validación, uno por formato
 * @param preview vista previa de páginas
 * @param contentInspector revisión de contenido activo antes de firmar
 * @param stampRenderer dibujo del sello, para previsualizarlo sobre la página
 * @param tokens apertura de la tarjeta
 * @param files lectura y escritura de documentos
 * @param templates plantillas de sello
 * @param settings ajustes del usuario
 * @param history historial local de firmas
 * @param clock reloj, para la fecha de la vista previa del sello
 */
public record UiServices(
    SignDocumentUseCase signDocument,
    ListSigningKeysUseCase listSigningKeys,
    ValidateDocumentUseCase validateDocument,
    ExtendToLongTermUseCase extendToLongTerm,
    SignBatchUseCase signBatch,
    List<ValidationReportExporter> reportExporters,
    PdfPreview preview,
    PdfContentInspector contentInspector,
    StampRenderer stampRenderer,
    TokenProvider tokens,
    DocumentFiles files,
    TemplateCatalog templates,
    SettingsStore settings,
    SigningHistory history,
    Clock clock) {

  /** Valida que no falte ninguna pieza y copia la lista de exportadores. */
  public UiServices {
    Objects.requireNonNull(signDocument, "signDocument");
    Objects.requireNonNull(listSigningKeys, "listSigningKeys");
    Objects.requireNonNull(validateDocument, "validateDocument");
    Objects.requireNonNull(extendToLongTerm, "extendToLongTerm");
    Objects.requireNonNull(signBatch, "signBatch");
    reportExporters = List.copyOf(reportExporters);
    Objects.requireNonNull(preview, "preview");
    Objects.requireNonNull(contentInspector, "contentInspector");
    Objects.requireNonNull(stampRenderer, "stampRenderer");
    Objects.requireNonNull(tokens, "tokens");
    Objects.requireNonNull(files, "files");
    Objects.requireNonNull(templates, "templates");
    Objects.requireNonNull(settings, "settings");
    Objects.requireNonNull(history, "history");
    Objects.requireNonNull(clock, "clock");
  }
}
