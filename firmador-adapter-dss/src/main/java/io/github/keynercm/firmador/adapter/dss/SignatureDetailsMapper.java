package io.github.keynercm.firmador.adapter.dss;

import static io.github.keynercm.firmador.adapter.dss.Texts.translatable;
import static io.github.keynercm.firmador.adapter.dss.Texts.translate;

import eu.europa.esig.dss.diagnostic.CertificateRevocationWrapper;
import eu.europa.esig.dss.diagnostic.CertificateWrapper;
import eu.europa.esig.dss.diagnostic.DiagnosticData;
import eu.europa.esig.dss.diagnostic.SignatureWrapper;
import eu.europa.esig.dss.diagnostic.TimestampWrapper;
import eu.europa.esig.dss.diagnostic.jaxb.XmlDigestMatcher;
import eu.europa.esig.dss.diagnostic.jaxb.XmlObjectModification;
import eu.europa.esig.dss.enumerations.CertificateStatus;
import eu.europa.esig.dss.enumerations.Indication;
import eu.europa.esig.dss.enumerations.PdfObjectModificationType;
import eu.europa.esig.dss.enumerations.TimestampType;
import eu.europa.esig.dss.jaxb.object.Message;
import eu.europa.esig.dss.simplereport.SimpleReport;
import io.github.keynercm.firmador.domain.CertificateInfo;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.RevocationInfo;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.TimestampInfo;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Traduce los datos de diagnóstico de DSS de una firma al detalle del dominio. */
final class SignatureDetailsMapper {

  private static final String UNKNOWN_NAME = translatable("(desconocido)");

  private SignatureDetailsMapper() {}

  /**
   * Arma el detalle de una firma.
   *
   * @param signatureId identificador de la firma en los informes
   * @param simple informe simple
   * @param diagnostic datos de diagnóstico
   * @param trailingData si el archivo tiene datos después de su final ({@link TrailingData}), que
   *     se anotan como cambio posterior a todas las firmas
   * @return el detalle
   */
  static SignatureDetails map(
      String signatureId, SimpleReport simple, DiagnosticData diagnostic, boolean trailingData) {
    SignatureWrapper signature = diagnostic.getSignatureById(signatureId);
    EnumSet<LaterChange> trailing =
        trailingData ? EnumSet.of(LaterChange.TRAILING_DATA) : EnumSet.noneOf(LaterChange.class);
    if (signature == null) {
      return new SignatureDetails(
          List.of(),
          false,
          false,
          false,
          RevocationInfo.unknown(),
          List.of(),
          trailing,
          messages(simple.getAdESValidationErrors(signatureId)),
          messages(simple.getAdESValidationWarnings(signatureId)));
    }
    return new SignatureDetails(
        chain(signature.getCertificateChain()),
        signature.isTrustedChain(),
        signature.isSignatureIntact(),
        dataIntact(signature.getDigestMatchers()),
        revocation(diagnostic, signature.getSigningCertificate()),
        signature.getTimestampList().stream()
            .map(timestamp -> timestamp(timestamp, simple))
            .toList(),
        laterChanges(signature, signatureFields(diagnostic), trailing),
        messages(simple.getAdESValidationErrors(signatureId)),
        messages(simple.getAdESValidationWarnings(signatureId)));
  }

  static List<CertificateInfo> chain(List<CertificateWrapper> certificates) {
    List<CertificateInfo> chain = new ArrayList<>();
    for (int i = 0; i < certificates.size(); i++) {
      CertificateWrapper certificate = certificates.get(i);
      String issuer =
          i + 1 < certificates.size()
              ? nameOf(certificates.get(i + 1))
              : certificate.isSelfSigned()
                  ? nameOf(certificate)
                  : Optional.ofNullable(certificate.getCertificateIssuerDN())
                      .orElse(translate(UNKNOWN_NAME));
      chain.add(
          new CertificateInfo(
              nameOf(certificate),
              Optional.ofNullable(certificate.getSubjectSerialNumber()).filter(s -> !s.isBlank()),
              issuer,
              Optional.ofNullable(certificate.getSerialNumber()).orElse(""),
              instant(certificate.getNotBefore()),
              instant(certificate.getNotAfter())));
    }
    return chain;
  }

  private static String nameOf(CertificateWrapper certificate) {
    return Optional.ofNullable(certificate.getCommonName())
        .filter(name -> !name.isBlank())
        .orElse(translate(UNKNOWN_NAME));
  }

  private static boolean dataIntact(List<XmlDigestMatcher> matchers) {
    return !matchers.isEmpty()
        && matchers.stream().allMatch(matcher -> matcher.isDataFound() && matcher.isDataIntact());
  }

  private static RevocationInfo revocation(
      DiagnosticData diagnostic, CertificateWrapper signingCertificate) {
    if (signingCertificate == null) {
      return RevocationInfo.unknown();
    }
    CertificateRevocationWrapper latest =
        diagnostic.getLatestRevocationDataForCertificate(signingCertificate);
    if (latest == null) {
      return RevocationInfo.unknown();
    }
    CertificateStatus status = latest.getStatus();
    RevocationInfo.Status mapped =
        status == null
            ? RevocationInfo.Status.UNKNOWN
            : status.isGood()
                ? RevocationInfo.Status.GOOD
                : status.isRevoked()
                    ? RevocationInfo.Status.REVOKED
                    : RevocationInfo.Status.UNKNOWN;
    return new RevocationInfo(
        mapped,
        Optional.ofNullable(latest.getRevocationType()).map(Enum::name),
        Optional.ofNullable(latest.getProductionDate()).map(Date::toInstant),
        Optional.ofNullable(latest.getRevocationDate()).map(Date::toInstant));
  }

  /**
   * Un sello de tiempo es válido si su firma y su huella están intactas, encadena a la raíz y,
   * cuando DSS lo evaluó, su resultado es aprobado: así un sello de una TSA revocada o vencida no
   * se muestra como hora certificada.
   */
  static TimestampInfo timestamp(TimestampWrapper timestamp, SimpleReport simple) {
    CertificateWrapper tsa = timestamp.getSigningCertificate();
    Indication indication = simple.getIndication(timestamp.getId());
    boolean valid =
        timestamp.isSignatureIntact()
            && timestamp.isMessageImprintDataFound()
            && timestamp.isMessageImprintDataIntact()
            && timestamp.isTrustedChain()
            && (indication == null
                || indication == Indication.PASSED
                || indication == Indication.TOTAL_PASSED);
    return new TimestampInfo(
        kind(timestamp.getType()),
        instant(timestamp.getProductionTime()),
        tsa == null ? translate(UNKNOWN_NAME) : nameOf(tsa),
        valid);
  }

  static TimestampInfo.Kind kind(TimestampType type) {
    if (type == null) {
      return TimestampInfo.Kind.OTHER;
    }
    if (type.isDocumentTimestamp() || type.isArchivalTimestamp()) {
      return TimestampInfo.Kind.DOCUMENT;
    }
    if (type.isSignatureTimestamp()) {
      return TimestampInfo.Kind.SIGNATURE;
    }
    if (type.isContentTimestamp()) {
      return TimestampInfo.Kind.CONTENT;
    }
    return TimestampInfo.Kind.OTHER;
  }

  /** Nombres de los campos de todas las firmas y sellos de tiempo de documento del PDF. */
  static Set<String> signatureFields(DiagnosticData diagnostic) {
    Set<String> fields = new HashSet<>();
    diagnostic
        .getSignatures()
        .forEach(signature -> fields.addAll(signature.getSignatureFieldNames()));
    diagnostic
        .getTimestampList()
        .forEach(timestamp -> fields.addAll(timestamp.getSignatureFieldNames()));
    return fields;
  }

  /**
   * Separa lo que DSS agrupa como «firmas o formularios»: crear el campo de una firma o de un sello
   * de tiempo que está en el documento es cofirmar; cualquier otro cambio de campos es llenar el
   * formulario. Los objetos nuevos sin campo acompañan al cambio principal; solos, cuentan como
   * formulario, para que nunca quede un cambio sin informar.
   */
  static Set<LaterChange> signatureOrFormFill(
      List<XmlObjectModification> modifications, Set<String> signatureFields) {
    EnumSet<LaterChange> changes = EnumSet.noneOf(LaterChange.class);
    boolean accessories = false;
    for (XmlObjectModification modification : modifications) {
      boolean created = modification.getAction() == PdfObjectModificationType.CREATION;
      String field = modification.getFieldName();
      if (created && field == null) {
        // Objetos nuevos sin campo, como el perfil de color (/OutputIntents) que acompaña al sello
        // de una firma visible: van con el cambio principal.
        accessories = true;
      } else if (created && signatureFields.contains(field)) {
        changes.add(LaterChange.OTHER_SIGNATURES);
      } else {
        changes.add(LaterChange.FORM_FILL);
      }
    }
    if (accessories && changes.isEmpty()) {
      changes.add(LaterChange.FORM_FILL);
    }
    return changes;
  }

  private static Set<LaterChange> laterChanges(
      SignatureWrapper signature, Set<String> signatureFields, EnumSet<LaterChange> trailing) {
    EnumSet<LaterChange> changes = EnumSet.copyOf(trailing);
    List<XmlObjectModification> signatureOrFormFill = signature.getPdfSignatureOrFormFillChanges();
    if (signatureOrFormFill != null) {
      changes.addAll(signatureOrFormFill(signatureOrFormFill, signatureFields));
    }
    if (notEmpty(signature.getPdfAnnotationChanges())
        || notEmpty(signature.getPdfAnnotationsOverlapConcernedPages())) {
      changes.add(LaterChange.ANNOTATIONS);
    }
    if (notEmpty(signature.getPdfUndefinedChanges())) {
      changes.add(LaterChange.UNDEFINED);
    }
    if (notEmpty(signature.getPdfVisualDifferenceConcernedPages())
        || notEmpty(signature.getPdfPageDifferenceConcernedPages())) {
      changes.add(LaterChange.VISUAL_DIFFERENCE);
    }
    return changes;
  }

  private static boolean notEmpty(Collection<?> values) {
    return values != null && !values.isEmpty();
  }

  private static List<String> messages(List<Message> messages) {
    return messages == null
        ? List.of()
        : messages.stream()
            .map(Message::getValue)
            .filter(text -> text != null && !text.isBlank())
            .distinct()
            .toList();
  }

  private static Instant instant(Date date) {
    return date == null ? Instant.EPOCH : date.toInstant();
  }
}
