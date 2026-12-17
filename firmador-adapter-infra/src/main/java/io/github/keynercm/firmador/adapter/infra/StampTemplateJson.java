package io.github.keynercm.firmador.adapter.infra;

import static io.github.keynercm.firmador.adapter.infra.Texts.tr;

import io.github.keynercm.firmador.domain.StampBox;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.StampValues;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Formato JSON versionado de las plantillas de sello ({@code "formato": "firmador-sello"}).
 *
 * <p>Se lee como árbol y se valida campo por campo, sin enlazar clases por reflexión, para evitar
 * los ataques de deserialización. Las imágenes van incrustadas en Base64 para que una plantilla sea
 * un solo archivo portátil. Ver {@code docs/formato-plantilla-sello.md}.
 */
public final class StampTemplateJson {

  /** Identificador del formato. */
  public static final String FORMAT = "firmador-sello";

  /** Versión del formato que lee y escribe esta clase. */
  public static final int VERSION = 1;

  /** Tamaño máximo de un archivo de plantilla (8 MiB). */
  public static final int MAX_BYTES = 8 * 1024 * 1024;

  /** Una clave repetida es un error: si no, cada lector podría quedarse con un valor distinto. */
  private static final JsonMapper MAPPER =
      JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();

  private static final Set<String> ROOT_FIELDS =
      Set.of("formato", "version", "nombre", "ancho", "alto", "elementos");
  private static final Set<String> BOX_FIELDS = Set.of("tipo", "x", "y", "ancho", "alto");
  private static final Set<String> TEXT_FIELDS =
      union(BOX_FIELDS, "texto", "tamano", "negrita", "color");
  private static final Set<String> IMAGE_FIELDS = union(BOX_FIELDS, "datos");
  private static final Set<String> RULE_FIELDS = union(BOX_FIELDS, "color");

  private StampTemplateJson() {}

  /**
   * Lee una plantilla.
   *
   * @param json contenido del archivo
   * @return la plantilla validada
   * @throws IllegalArgumentException si el archivo no es una plantilla válida
   */
  public static StampTemplate read(byte[] json) {
    if (json.length > MAX_BYTES) {
      throw new IllegalArgumentException(tr("La plantilla supera el tamaño máximo de 8 MiB"));
    }
    JsonNode root;
    try {
      root = MAPPER.readTree(json);
    } catch (JacksonException e) {
      throw new IllegalArgumentException(
          tr("La plantilla no es un JSON válido: %s", e.getOriginalMessage()), e);
    }
    requireObject(root, tr("la plantilla"), ROOT_FIELDS);
    if (!FORMAT.equals(string(root, "formato"))) {
      throw new IllegalArgumentException(
          tr("El archivo no es una plantilla de sello (formato distinto de \"%s\")", FORMAT));
    }
    JsonNode version = root.path("version");
    if (!version.isIntegralNumber() || version.asInt() != VERSION) {
      throw new IllegalArgumentException(
          tr("Versión de plantilla no admitida: %s (se admite %d)", root.path("version"), VERSION));
    }
    JsonNode elements = root.path("elementos");
    if (!elements.isArray()) {
      throw new IllegalArgumentException(tr("Falta la lista \"elementos\""));
    }
    // Antes de decodificar imágenes: una lista enorme no debe costar nada.
    if (elements.size() > StampTemplate.MAX_ELEMENTS) {
      throw new IllegalArgumentException(
          tr("La plantilla tiene más de %d elementos", StampTemplate.MAX_ELEMENTS));
    }
    List<StampElement> parsed = new ArrayList<>();
    for (JsonNode element : elements) {
      parsed.add(element(element));
    }
    return new StampTemplate(
        string(root, "nombre"), number(root, "ancho"), number(root, "alto"), parsed);
  }

  /**
   * Escribe una plantilla en el formato actual.
   *
   * @param template plantilla
   * @return contenido JSON con sangría
   */
  public static byte[] write(StampTemplate template) {
    ObjectNode root = MAPPER.createObjectNode();
    root.put("formato", FORMAT);
    root.put("version", VERSION);
    root.put("nombre", template.name());
    root.put("ancho", template.width());
    root.put("alto", template.height());
    ArrayNode elements = root.putArray("elementos");
    for (StampElement element : template.elements()) {
      ObjectNode node = elements.addObject();
      switch (element) {
        case StampElement.Text text -> {
          box(node.put("tipo", "texto"), text.box());
          node.put("texto", text.template());
          node.put("tamano", text.fontSize());
          node.put("negrita", text.bold());
          node.put("color", text.color());
        }
        case StampElement.Image image -> {
          box(node.put("tipo", "imagen"), image.box());
          node.put("datos", Base64.getEncoder().encodeToString(image.content()));
        }
        case StampElement.Rule rule -> {
          box(node.put("tipo", "linea"), rule.box());
          node.put("color", rule.color());
        }
      }
    }
    byte[] json = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(root);
    if (json.length > MAX_BYTES) {
      // No se guarda lo que después no se podría volver a abrir.
      throw new IllegalArgumentException(tr("La plantilla supera el tamaño máximo de 8 MiB"));
    }
    return json;
  }

  /**
   * Plantilla predeterminada incluida en la aplicación: solo textos y una barra.
   *
   * @return la plantilla
   */
  public static StampTemplate defaultTemplate() {
    try (InputStream in =
        StampTemplateJson.class.getResourceAsStream("sello-predeterminado.json")) {
      if (in == null) {
        throw new IllegalStateException("Falta la plantilla predeterminada");
      }
      return read(in.readAllBytes());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static StampElement element(JsonNode node) {
    String type = node.isObject() ? string(node, "tipo") : "";
    return switch (type) {
      case "texto" -> {
        requireObject(node, tr("un texto"), TEXT_FIELDS);
        String text = string(node, "texto");
        StampValues.requireKnownVariables(text);
        yield new StampElement.Text(
            box(node), text, number(node, "tamano"), bool(node, "negrita"), string(node, "color"));
      }
      case "imagen" -> {
        requireObject(node, tr("una imagen"), IMAGE_FIELDS);
        byte[] content;
        try {
          content = Base64.getDecoder().decode(string(node, "datos"));
        } catch (IllegalArgumentException e) {
          throw new IllegalArgumentException(
              tr("La imagen no está codificada en Base64 válido"), e);
        }
        yield new StampElement.Image(box(node), content);
      }
      case "linea" -> {
        requireObject(node, tr("una línea"), RULE_FIELDS);
        yield new StampElement.Rule(box(node), string(node, "color"));
      }
      default ->
          throw new IllegalArgumentException(tr("Tipo de elemento desconocido: \"%s\"", type));
    };
  }

  private static StampBox box(JsonNode node) {
    return new StampBox(
        number(node, "x"), number(node, "y"), number(node, "ancho"), number(node, "alto"));
  }

  private static void box(ObjectNode node, StampBox box) {
    node.put("x", box.x());
    node.put("y", box.y());
    node.put("ancho", box.width());
    node.put("alto", box.height());
  }

  private static void requireObject(JsonNode node, String what, Set<String> allowed) {
    if (!node.isObject()) {
      throw new IllegalArgumentException(tr("Se esperaba un objeto para %s", what));
    }
    for (String name : node.propertyNames()) {
      if (!allowed.contains(name)) {
        throw new IllegalArgumentException(tr("Campo desconocido en %s: \"%s\"", what, name));
      }
    }
  }

  private static String string(JsonNode node, String field) {
    JsonNode value = node.get(field);
    if (value == null || !value.isString()) {
      throw new IllegalArgumentException(tr("El campo \"%s\" debe ser un texto", field));
    }
    return value.stringValue();
  }

  private static double number(JsonNode node, String field) {
    JsonNode value = node.get(field);
    if (value == null || !value.isNumber()) {
      throw new IllegalArgumentException(tr("El campo \"%s\" debe ser un número", field));
    }
    return value.doubleValue();
  }

  private static boolean bool(JsonNode node, String field) {
    JsonNode value = node.get(field);
    if (value == null || !value.isBoolean()) {
      throw new IllegalArgumentException(tr("El campo \"%s\" debe ser true o false", field));
    }
    return value.booleanValue();
  }

  private static Set<String> union(Set<String> base, String... extra) {
    java.util.Set<String> result = new java.util.HashSet<>(base);
    result.addAll(List.of(extra));
    return Set.copyOf(result);
  }
}
