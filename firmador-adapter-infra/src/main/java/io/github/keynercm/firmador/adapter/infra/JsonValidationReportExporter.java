package io.github.keynercm.firmador.adapter.infra;

import io.github.keynercm.firmador.domain.CertificateInfo;
import io.github.keynercm.firmador.domain.DocumentValidation;
import io.github.keynercm.firmador.domain.LaterChange;
import io.github.keynercm.firmador.domain.RevocationInfo;
import io.github.keynercm.firmador.domain.SignatureCheck;
import io.github.keynercm.firmador.domain.SignatureDetails;
import io.github.keynercm.firmador.domain.TimestampInfo;
import io.github.keynercm.firmador.domain.ValidationReportExporter;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Informe de validación en JSON ({@value #FORMAT}, versión {@value #VERSION}), para archivarlo o
 * procesarlo en otros sistemas. Las horas van en UTC con formato ISO 8601.
 */
public final class JsonValidationReportExporter implements ValidationReportExporter {

  /** Identificador del formato. */
  public static final String FORMAT = "firmador-informe-validacion";

  /** Versión del formato. */
  public static final int VERSION = 1;

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  private final String generator;

  /**
   * Crea el exportador.
   *
   * @param generator nombre y versión de la aplicación que genera el informe
   */
  public JsonValidationReportExporter(String generator) {
    this.generator = Objects.requireNonNull(generator, "generator");
  }

  @Override
  public ReportFormat format() {
    return ReportFormat.JSON;
  }

  @Override
  public byte[] export(DocumentValidation validation) {
    Objects.requireNonNull(validation, "validation");
    ObjectNode root = MAPPER.createObjectNode();
    root.put("formato", FORMAT);
    root.put("version", VERSION);
    root.put("generador", generator);
    root.put("validadoEl", validation.validatedAt().toString());

    ObjectNode document = root.putObject("documento");
    document.put("nombre", validation.documentName());
    document.put("sha256", validation.sha256());
    document.put("tamano", validation.size());

    root.put("todasValidasLargoPlazo", validation.allValidLongTerm());
    ArrayNode signatures = root.putArray("firmas");
    for (SignatureCheck check : validation.report().signatures()) {
      signature(signatures.addObject(), check);
    }
    return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(root);
  }

  private static void signature(ObjectNode node, SignatureCheck check) {
    node.put("id", check.id());
    node.put("firmante", check.signerName());
    node.put("veredicto", check.verdict().name());
    node.put("descripcion", check.verdict().description());
    node.put("indicacion", check.indication().name());
    putOptional(node, "subindicacion", check.subIndication());
    putOptional(
        node, "nivel", check.level().map(level -> "PAdES-BASELINE-" + level.name().substring(2)));
    putOptional(node, "horaDeclarada", check.signingTime().map(Instant::toString));
    node.put("validaLargoPlazo", check.isValidLongTerm());
    check.details().ifPresent(details -> details(node, details));
  }

  private static void details(ObjectNode node, SignatureDetails details) {
    putOptional(node, "horaCertificada", details.certifiedTime().map(Instant::toString));
    ArrayNode chain = node.putArray("cadena");
    for (CertificateInfo certificate : details.certificateChain()) {
      ObjectNode item = chain.addObject();
      item.put("nombre", certificate.commonName());
      putOptional(item, "identificacion", certificate.holderId());
      item.put("emisor", certificate.issuerName());
      item.put("serie", certificate.serialNumber());
      item.put("vigenteDesde", certificate.notBefore().toString());
      item.put("vigenteHasta", certificate.notAfter().toString());
    }
    node.put("cadenaConfiable", details.chainTrusted());

    ObjectNode integrity = node.putObject("integridad");
    integrity.put("firmaIntacta", details.signatureIntact());
    integrity.put("contenidoIntacto", details.signedDataIntact());

    RevocationInfo revocation = details.revocation();
    ObjectNode revocationNode = node.putObject("revocacion");
    revocationNode.put("estado", revocation.status().name());
    putOptional(revocationNode, "fuente", revocation.source());
    putOptional(revocationNode, "emitidaEl", revocation.producedAt().map(Instant::toString));
    putOptional(revocationNode, "revocadoEl", revocation.revokedAt().map(Instant::toString));

    ArrayNode timestamps = node.putArray("sellosDeTiempo");
    for (TimestampInfo timestamp : details.timestamps()) {
      ObjectNode item = timestamps.addObject();
      item.put("tipo", timestamp.kind().name());
      item.put("hora", timestamp.productionTime().toString());
      item.put("autoridad", timestamp.producer());
      item.put("valido", timestamp.valid());
    }

    ArrayNode changes = node.putArray("cambiosPosteriores");
    for (LaterChange change : details.laterChanges()) {
      changes.add(change.name());
    }
    ArrayNode errors = node.putArray("errores");
    details.errors().forEach(errors::add);
    ArrayNode warnings = node.putArray("advertencias");
    details.warnings().forEach(warnings::add);
  }

  private static void putOptional(ObjectNode node, String field, Optional<String> value) {
    value.ifPresent(text -> node.put(field, text));
  }
}
