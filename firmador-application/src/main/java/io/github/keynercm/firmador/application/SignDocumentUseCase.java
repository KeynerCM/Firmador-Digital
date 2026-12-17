package io.github.keynercm.firmador.application;

import static io.github.keynercm.firmador.application.Texts.tr;

import io.github.keynercm.firmador.domain.Indication;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.PdfSigner;
import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureLevel;
import io.github.keynercm.firmador.domain.SignatureRequest;
import io.github.keynercm.firmador.domain.SignatureToken;
import io.github.keynercm.firmador.domain.SignatureValidator;
import io.github.keynercm.firmador.domain.SigningException;
import io.github.keynercm.firmador.domain.SigningKey;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampRenderer;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.domain.ValidationReport;
import io.github.keynercm.firmador.domain.VisibleStamp;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Firma un documento en el nivel mínimo aceptado y verifica el resultado antes de entregarlo.
 *
 * <p>Aplica la ADR 0003: la firma debe ser PAdES-BASELINE-LTA y válida; si no, el resultado se
 * descarta y se informa el motivo. Nunca se entrega un documento con una firma de nivel inferior.
 *
 * <p>Si la solicitud trae un sello visible, se completa con los datos del certificado, la hora
 * local y el cargo, y se dibuja antes de firmar.
 */
public final class SignDocumentUseCase {

  private final PdfSigner signer;
  private final SignatureValidator validator;
  private final StampRenderer renderer;
  private final Clock clock;

  /**
   * Crea el caso de uso.
   *
   * @param signer puerto que produce la firma
   * @param validator puerto que valida el resultado
   * @param renderer puerto que dibuja el sello visible
   * @param clock reloj para comprobar la vigencia del certificado y fechar el sello; su zona
   *     horaria es la que se muestra en {@code {fecha}}
   */
  public SignDocumentUseCase(
      PdfSigner signer, SignatureValidator validator, StampRenderer renderer, Clock clock) {
    this.signer = Objects.requireNonNull(signer, "signer");
    this.validator = Objects.requireNonNull(validator, "validator");
    this.renderer = Objects.requireNonNull(renderer, "renderer");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /**
   * Firma el documento de la solicitud.
   *
   * @param request documento, llave, motivo y lugar
   * @param token dispositivo que guarda la llave
   * @return documento firmado y verificado
   * @throws SigningException si la llave no sirve para firmar o la firma no alcanza el nivel mínimo
   */
  public PdfDocument sign(SignatureRequest request, SignatureToken token) {
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(token, "token");
    requireUsableKey(request.key());
    Optional<RenderedStamp> appearance = request.stamp().map(stamp -> render(stamp, request));

    ValidationReport before = validator.validate(request.document());
    PdfDocument signed = signer.sign(request, appearance, token, SignatureLevel.MINIMUM_ACCEPTED);
    ValidationReport after = validator.validate(signed);

    requireValidNewSignature(after.signaturesNotIn(before));
    requirePreviousSignaturesKept(before, after);
    return signed;
  }

  /**
   * Cofirmar no puede dañar las firmas que ya tenía el documento: todas siguen ahí, ninguna empeora
   * su resultado (de válida a indeterminada o inválida, o de indeterminada a inválida; por ejemplo,
   * porque una certificación no admitía más firmas) y ninguna suma cambios sospechosos por la firma
   * nueva.
   */
  private static void requirePreviousSignaturesKept(
      ValidationReport before, ValidationReport after) {
    Map<String, SignatureCheck> afterById = new HashMap<>();
    after.signatures().forEach(check -> afterById.put(check.id(), check));
    for (SignatureCheck previous : before.signatures()) {
      SignatureCheck now = afterById.get(previous.id());
      if (now == null) {
        throw new SigningException(
            tr(
                "La firma nueva hizo desaparecer la firma de %s. El documento no se guardó.",
                previous.signerName()));
      }
      if (previous.indication() == Indication.TOTAL_PASSED
          && now.indication() == Indication.INDETERMINATE
          && suspicious(now).equals(suspicious(previous))) {
        throw new SigningException(
            tr(
                "Después de firmar ya no se pudo comprobar la firma de %s (resultado: %s%s). Puede"
                    + " ser un problema de conexión: inténtelo de nuevo. El documento no se"
                    + " guardó.",
                previous.signerName(),
                now.indication(),
                now.subIndication().map(sub -> " / " + sub).orElse("")));
      }
      if (rank(now.indication()) < rank(previous.indication())
          || suspicious(now).stream().anyMatch(change -> !suspicious(previous).contains(change))) {
        throw new SigningException(
            tr(
                "La firma nueva alteraría la firma de %s (por ejemplo, porque el documento está"
                    + " certificado y no admite más firmas). El documento no se guardó.",
                previous.signerName()));
      }
    }
  }

  /** Orden de los resultados, de peor a mejor. */
  private static int rank(Indication indication) {
    return switch (indication) {
      case TOTAL_FAILED -> 0;
      case INDETERMINATE -> 1;
      case TOTAL_PASSED -> 2;
    };
  }

  private static Set<LaterChange> suspicious(SignatureCheck check) {
    return check.details().stream()
        .flatMap(details -> details.laterChanges().stream())
        .filter(LaterChange::isSuspicious)
        .collect(Collectors.toSet());
  }

  private RenderedStamp render(VisibleStamp stamp, SignatureRequest request) {
    for (StampElement element : stamp.template().elements()) {
      if (element instanceof StampElement.Text text) {
        StampValues.requireKnownVariables(text.template());
      }
    }
    SigningKey key = request.key();
    StampValues values =
        new StampValues(
            StampValues.displayName(key.subjectName()),
            key.holderId().map(StampValues::displayId),
            ZonedDateTime.now(clock),
            stamp.position(),
            request.reason(),
            request.location());
    return renderer.render(stamp, values);
  }

  private void requireUsableKey(SigningKey key) {
    if (!key.nonRepudiation()) {
      throw new SigningException(
          tr(
              "El certificado seleccionado es de autenticación, no de firma. Elija el"
                  + " certificado de firma."));
    }
    if (!key.isValidAt(clock.instant())) {
      throw new SigningException(
          tr(
              "El certificado de firma no está vigente (válido del %s al %s).",
              key.notBefore(), key.notAfter()));
    }
  }

  private static void requireValidNewSignature(List<SignatureCheck> added) {
    if (added.size() != 1) {
      throw new SigningException(
          tr(
              "No se pudo identificar la firma nueva en el documento firmado (%d firmas nuevas)."
                  + " El documento no se guardó.",
              added.size()));
    }
    SignatureCheck check = added.getFirst();
    if (!check.isValidLongTerm()) {
      throw new SigningException(
          tr(
              "La firma generada no alcanzó el nivel exigido PAdES-BASELINE-LTA (nivel: %s,"
                  + " resultado: %s%s). El documento no se guardó.",
              check.level().map(Enum::name).orElse(tr("desconocido")),
              check.indication(),
              check.subIndication().map(sub -> " / " + sub).orElse("")));
    }
  }
}
