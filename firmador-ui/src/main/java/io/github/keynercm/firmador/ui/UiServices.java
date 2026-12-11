package io.github.keynercm.firmador.ui;

import io.github.keynercm.firmador.application.ListSigningKeysUseCase;
import io.github.keynercm.firmador.application.SignDocumentUseCase;
import io.github.keynercm.firmador.application.ValidateDocumentUseCase;
import io.github.keynercm.firmador.domain.PdfPreview;
import io.github.keynercm.firmador.domain.StampRenderer;
import java.time.Clock;
import java.util.Objects;

/**
 * Piezas que la raíz de composición entrega a la interfaz.
 *
 * @param signDocument caso de uso de firma
 * @param listSigningKeys caso de uso para listar llaves de firma
 * @param validateDocument caso de uso de validación
 * @param preview vista previa de páginas
 * @param stampRenderer dibujo del sello, para previsualizarlo sobre la página
 * @param tokens apertura de la tarjeta
 * @param files lectura y escritura de documentos
 * @param templates plantillas de sello
 * @param clock reloj, para la fecha de la vista previa del sello
 */
public record UiServices(
    SignDocumentUseCase signDocument,
    ListSigningKeysUseCase listSigningKeys,
    ValidateDocumentUseCase validateDocument,
    PdfPreview preview,
    StampRenderer stampRenderer,
    TokenProvider tokens,
    DocumentFiles files,
    TemplateCatalog templates,
    Clock clock) {

  /** Valida que no falte ninguna pieza. */
  public UiServices {
    Objects.requireNonNull(signDocument, "signDocument");
    Objects.requireNonNull(listSigningKeys, "listSigningKeys");
    Objects.requireNonNull(validateDocument, "validateDocument");
    Objects.requireNonNull(preview, "preview");
    Objects.requireNonNull(stampRenderer, "stampRenderer");
    Objects.requireNonNull(tokens, "tokens");
    Objects.requireNonNull(files, "files");
    Objects.requireNonNull(templates, "templates");
    Objects.requireNonNull(clock, "clock");
  }
}
