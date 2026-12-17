package io.github.keynercm.firmador.ui.viewmodel;

import static io.github.keynercm.firmador.ui.i18n.Texts.tr;
import static io.github.keynercm.firmador.ui.i18n.Texts.translatable;
import static io.github.keynercm.firmador.ui.i18n.Texts.translate;

import io.github.keynercm.firmador.domain.RenderedStamp;
import io.github.keynercm.firmador.domain.StampBox;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampPlacement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.domain.StampValues;
import io.github.keynercm.firmador.domain.VisibleStamp;
import io.github.keynercm.firmador.ui.UiExecutor;
import io.github.keynercm.firmador.ui.UiServices;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * Editor visual de plantillas de sello (RF-03): crear, editar, duplicar, borrar, importar y
 * exportar, con vista previa usando datos de ejemplo.
 *
 * <p>La plantilla se edita como una copia mutable ({@link ElementModel}); al guardar se construye
 * un {@link StampTemplate}, que valida medidas, colores y variables.
 */
public final class TemplateEditorViewModel {

  /** Medida de un sello nuevo, en puntos. */
  static final double NEW_WIDTH = 220;

  static final double NEW_HEIGHT = 70;

  /** Tipo de elemento de la plantilla. */
  public enum Kind {
    /** Texto con variables. */
    TEXT(translatable("Texto")),
    /** Imagen PNG o JPEG. */
    IMAGE(translatable("Imagen")),
    /** Línea o rectángulo de color. */
    RULE(translatable("Línea"));

    private final String description;

    Kind(String description) {
      this.description = description;
    }

    /** {@return nombre para el usuario} */
    public String description() {
      return translate(description);
    }
  }

  /** Elemento editable de la plantilla. */
  public static final class ElementModel {
    private final Kind kind;
    private final DoubleProperty x = new SimpleDoubleProperty();
    private final DoubleProperty y = new SimpleDoubleProperty();
    private final DoubleProperty width = new SimpleDoubleProperty();
    private final DoubleProperty height = new SimpleDoubleProperty();
    private final StringProperty text = new SimpleStringProperty("");
    private final DoubleProperty fontSize = new SimpleDoubleProperty(8);
    private final BooleanProperty bold = new SimpleBooleanProperty(false);
    private final StringProperty color = new SimpleStringProperty("#222222");
    private final ObjectProperty<byte[]> image = new SimpleObjectProperty<>();

    ElementModel(Kind kind) {
      this.kind = kind;
    }

    static ElementModel of(StampElement element) {
      ElementModel model =
          switch (element) {
            case StampElement.Text text -> {
              ElementModel created = new ElementModel(Kind.TEXT);
              created.text.set(text.template());
              created.fontSize.set(text.fontSize());
              created.bold.set(text.bold());
              created.color.set(text.color());
              yield created;
            }
            case StampElement.Image picture -> {
              ElementModel created = new ElementModel(Kind.IMAGE);
              created.image.set(picture.content());
              yield created;
            }
            case StampElement.Rule rule -> {
              ElementModel created = new ElementModel(Kind.RULE);
              created.color.set(rule.color());
              yield created;
            }
          };
      StampBox box = element.box();
      model.x.set(box.x());
      model.y.set(box.y());
      model.width.set(box.width());
      model.height.set(box.height());
      return model;
    }

    StampElement toElement() {
      StampBox box = new StampBox(x.get(), y.get(), width.get(), height.get());
      return switch (kind) {
        case TEXT ->
            new StampElement.Text(box, text.get(), fontSize.get(), bold.get(), color.get());
        case IMAGE -> new StampElement.Image(box, image.get() == null ? new byte[0] : image.get());
        case RULE -> new StampElement.Rule(box, color.get());
      };
    }

    ElementModel copy() {
      ElementModel copy = new ElementModel(kind);
      copy.x.set(x.get());
      copy.y.set(y.get());
      copy.width.set(width.get());
      copy.height.set(height.get());
      copy.text.set(text.get());
      copy.fontSize.set(fontSize.get());
      copy.bold.set(bold.get());
      copy.color.set(color.get());
      copy.image.set(image.get());
      return copy;
    }

    /** {@return descripción corta para la lista de elementos} */
    public String label() {
      return switch (kind) {
        case TEXT -> tr("Texto: %s", text.get());
        case IMAGE -> tr("Imagen");
        case RULE -> tr("Línea %s", color.get());
      };
    }

    /** {@return tipo de elemento} */
    public Kind kind() {
      return kind;
    }

    /** {@return distancia al borde izquierdo del sello, en puntos} */
    public DoubleProperty xProperty() {
      return x;
    }

    /** {@return distancia al borde superior del sello, en puntos} */
    public DoubleProperty yProperty() {
      return y;
    }

    /** {@return ancho en puntos} */
    public DoubleProperty widthProperty() {
      return width;
    }

    /** {@return alto en puntos} */
    public DoubleProperty heightProperty() {
      return height;
    }

    /** {@return texto, con variables como {nombre}} */
    public StringProperty textProperty() {
      return text;
    }

    /** {@return tamaño de letra en puntos} */
    public DoubleProperty fontSizeProperty() {
      return fontSize;
    }

    /** {@return si el texto va en negrita} */
    public BooleanProperty boldProperty() {
      return bold;
    }

    /** {@return color en formato #RRGGBB} */
    public StringProperty colorProperty() {
      return color;
    }

    /** {@return contenido de la imagen} */
    public ObjectProperty<byte[]> imageProperty() {
      return image;
    }
  }

  private final UiServices services;
  private final UiExecutor executor;
  private final ObservableList<StampTemplate> saved = FXCollections.observableArrayList();
  private final StringProperty name = new SimpleStringProperty("");
  private final DoubleProperty width = new SimpleDoubleProperty(NEW_WIDTH);
  private final DoubleProperty height = new SimpleDoubleProperty(NEW_HEIGHT);
  private final ObservableList<ElementModel> elements = FXCollections.observableArrayList();
  private final ObjectProperty<ElementModel> selected = new SimpleObjectProperty<>();
  private final ObjectProperty<String> editingSavedName = new SimpleObjectProperty<>();
  private final BooleanProperty dirty = new SimpleBooleanProperty(false);
  private final BooleanProperty busy = new SimpleBooleanProperty(false);
  private final ObjectProperty<Status> status =
      new SimpleObjectProperty<>(
          new Status(Status.Kind.IDLE, tr("Cree una plantilla o elija una para editarla.")));
  private final BooleanBinding canSave;

  /**
   * Crea el ViewModel.
   *
   * @param services casos de uso y servicios
   * @param executor ejecutor del trabajo en segundo plano
   */
  public TemplateEditorViewModel(UiServices services, UiExecutor executor) {
    this.services = Objects.requireNonNull(services, "services");
    this.executor = Objects.requireNonNull(executor, "executor");
    this.canSave =
        Bindings.createBooleanBinding(
            () -> !busy.get() && !name.get().isBlank() && !elements.isEmpty(),
            busy,
            name,
            elements);
    edit(services.templates().defaultTemplate());
    editingSavedName.set(null);
    name.set(tr("Mi sello"));
    dirty.set(false);
  }

  /** Lee las plantillas guardadas. */
  public void refresh() {
    executor.run(
        () -> services.templates().saved(),
        saved::setAll,
        error -> status.set(Status.error(Status.messageOf(error))));
  }

  /** Empieza una plantilla nueva a partir de la predeterminada. */
  public void newTemplate() {
    edit(services.templates().defaultTemplate());
    editingSavedName.set(null);
    name.set(tr("Nueva plantilla"));
    status.set(Status.info(tr("Plantilla nueva. Cambie los elementos y guárdela.")));
  }

  /**
   * Carga una plantilla en el editor.
   *
   * @param template plantilla a editar
   */
  public void edit(StampTemplate template) {
    name.set(template.name());
    width.set(template.width());
    height.set(template.height());
    elements.setAll(template.elements().stream().map(ElementModel::of).toList());
    selected.set(elements.isEmpty() ? null : elements.getFirst());
    editingSavedName.set(template.name());
    dirty.set(false);
  }

  /**
   * Copia una plantilla guardada con otro nombre para modificarla.
   *
   * @param template plantilla original
   */
  public void duplicate(StampTemplate template) {
    edit(template);
    editingSavedName.set(null);
    name.set(uniqueName(tr("%s (copia)", template.name())));
    dirty.set(true);
    status.set(Status.info(tr("Copia lista para editar. Guárdela para conservarla.")));
  }

  /**
   * Borra una plantilla guardada.
   *
   * @param template plantilla
   */
  public void delete(StampTemplate template) {
    run(
        () -> {
          services.templates().delete(template.name());
          return services.templates().saved();
        },
        list -> {
          saved.setAll(list);
          if (template.name().equals(editingSavedName.get())) {
            editingSavedName.set(null);
          }
          status.set(Status.success(tr("Plantilla borrada: %s", template.name())));
        });
  }

  /** Agrega un texto con el nombre del firmante. */
  public void addText() {
    ElementModel text = new ElementModel(Kind.TEXT);
    text.text.set("{nombre}");
    text.fontSize.set(9);
    place(text, Math.min(width.get(), 160), 12);
  }

  /** Agrega una línea vertical de color. */
  public void addRule() {
    ElementModel rule = new ElementModel(Kind.RULE);
    rule.color.set("#2E75B6");
    place(rule, 2, Math.min(height.get(), 50));
  }

  /**
   * Agrega una imagen (logo o firma escaneada).
   *
   * @param file archivo PNG o JPEG
   */
  public void addImage(Path file) {
    run(
        () -> services.templates().readImage(file),
        content -> {
          ElementModel image = new ElementModel(Kind.IMAGE);
          image.image.set(content);
          double side = Math.min(height.get(), 48);
          place(image, side, side);
          try {
            image.toElement();
          } catch (IllegalArgumentException e) {
            elements.remove(image);
            status.set(Status.error(e.getMessage()));
          }
        });
  }

  /** Quita el elemento elegido. */
  public void removeSelected() {
    ElementModel current = selected.get();
    if (current != null) {
      int index = elements.indexOf(current);
      elements.remove(current);
      selected.set(elements.isEmpty() ? null : elements.get(Math.max(0, index - 1)));
      dirty.set(true);
    }
  }

  /** Duplica el elemento elegido, un poco desplazado. */
  public void duplicateSelected() {
    ElementModel current = selected.get();
    if (current != null) {
      ElementModel copy = current.copy();
      copy.x.set(Math.min(current.x.get() + 6, Math.max(0, width.get() - copy.width.get())));
      copy.y.set(Math.min(current.y.get() + 6, Math.max(0, height.get() - copy.height.get())));
      elements.add(copy);
      selected.set(copy);
      dirty.set(true);
    }
  }

  /**
   * Mueve un elemento dentro del sello, sin dejar que se salga.
   *
   * @param element elemento
   * @param x distancia al borde izquierdo, en puntos
   * @param y distancia al borde superior, en puntos
   */
  public void moveElement(ElementModel element, double x, double y) {
    element.x.set(clamp(x, 0, Math.max(0, width.get() - element.width.get())));
    element.y.set(clamp(y, 0, Math.max(0, height.get() - element.height.get())));
    dirty.set(true);
  }

  /**
   * Cambia el tamaño de un elemento sin que se salga del sello.
   *
   * @param element elemento
   * @param newWidth ancho deseado
   * @param newHeight alto deseado
   */
  public void resizeElement(ElementModel element, double newWidth, double newHeight) {
    element.width.set(clamp(newWidth, 1, width.get() - element.x.get()));
    element.height.set(clamp(newHeight, 1, height.get() - element.y.get()));
    dirty.set(true);
  }

  /**
   * Construye la plantilla con los valores actuales.
   *
   * @return la plantilla, validada
   * @throws IllegalArgumentException si algún valor no es válido, con el motivo
   */
  public StampTemplate toTemplate() {
    List<StampElement> built = new ArrayList<>();
    for (ElementModel element : elements) {
      StampElement value = element.toElement();
      if (value instanceof StampElement.Text text) {
        StampValues.requireKnownVariables(text.template());
      }
      built.add(value);
    }
    return new StampTemplate(name.get().strip(), width.get(), height.get(), built);
  }

  /** Guarda la plantilla en la carpeta del usuario. */
  public void save() {
    StampTemplate template;
    try {
      template = toTemplate();
    } catch (IllegalArgumentException e) {
      status.set(Status.error(tr("No se puede guardar: %s", e.getMessage())));
      return;
    }
    String previous = editingSavedName.get();
    run(
        () -> {
          services.templates().save(template);
          if (previous != null && !previous.equals(template.name())) {
            services.templates().delete(previous);
          }
          return services.templates().saved();
        },
        list -> {
          saved.setAll(list);
          editingSavedName.set(template.name());
          dirty.set(false);
          status.set(Status.success(tr("Plantilla guardada: %s", template.name())));
        });
  }

  /**
   * Exporta la plantilla a un archivo para compartirla.
   *
   * @param target archivo {@code .json} elegido por el usuario
   */
  public void exportTo(Path target) {
    StampTemplate template;
    try {
      template = toTemplate();
    } catch (IllegalArgumentException e) {
      status.set(Status.error(tr("No se puede exportar: %s", e.getMessage())));
      return;
    }
    run(
        () -> {
          services.templates().export(template, target);
          return target;
        },
        path -> status.set(Status.success(tr("Plantilla exportada: %s", path.getFileName()))));
  }

  /**
   * Importa una plantilla de un archivo y la guarda en la carpeta del usuario.
   *
   * @param file archivo {@code .json}
   */
  public void importFrom(Path file) {
    run(
        () -> {
          StampTemplate template = services.templates().load(file);
          services.templates().save(template);
          return new Imported(template, services.templates().saved());
        },
        imported -> {
          saved.setAll(imported.saved());
          edit(imported.template());
          status.set(Status.success(tr("Plantilla importada: %s", imported.template().name())));
        });
  }

  /**
   * Dibuja la plantilla actual con datos de ejemplo, para la vista previa.
   *
   * @return el sello dibujado, o vacío si la plantilla todavía no es válida
   */
  public Optional<RenderedStamp> renderPreview() {
    try {
      StampTemplate template = toTemplate();
      VisibleStamp stamp =
          new VisibleStamp(
              template,
              new StampPlacement(1, 0, 0, template.width()),
              Optional.of(tr("Cargo de ejemplo")));
      StampValues values =
          new StampValues(
              tr("Nombre del firmante"),
              Optional.of("0-0000-0000"),
              ZonedDateTime.now(services.clock()),
              Optional.of(tr("Cargo de ejemplo")),
              Optional.of(tr("Motivo de ejemplo")),
              Optional.of(tr("San José")));
      return Optional.of(services.stampRenderer().render(stamp, values));
    } catch (RuntimeException e) {
      return Optional.empty();
    }
  }

  /**
   * Mensaje de validación de la plantilla actual.
   *
   * @return el problema, o vacío si la plantilla es válida
   */
  public Optional<String> validationProblem() {
    try {
      toTemplate();
      return Optional.empty();
    } catch (IllegalArgumentException e) {
      return Optional.of(e.getMessage());
    }
  }

  /** Marca la plantilla como modificada (lo usan los campos de la vista). */
  public void markDirty() {
    dirty.set(true);
  }

  private void place(ElementModel element, double elementWidth, double elementHeight) {
    element.width.set(Math.min(elementWidth, width.get()));
    element.height.set(Math.min(elementHeight, height.get()));
    element.x.set(Math.max(0, (width.get() - element.width.get()) / 2));
    element.y.set(Math.max(0, (height.get() - element.height.get()) / 2));
    if (elements.size() >= StampTemplate.MAX_ELEMENTS) {
      status.set(Status.error(tr("La plantilla admite hasta 20 elementos.")));
      return;
    }
    elements.add(element);
    selected.set(element);
    dirty.set(true);
  }

  private String uniqueName(String base) {
    String candidate = base.length() > 80 ? base.substring(0, 80) : base;
    int index = 2;
    while (exists(candidate)) {
      candidate = base + " " + index++;
    }
    return candidate;
  }

  private boolean exists(String candidate) {
    return saved.stream().anyMatch(template -> template.name().equals(candidate));
  }

  /** Una operación a la vez: mientras guarda, importa o borra, no empieza otra. */
  private <T> void run(java.util.concurrent.Callable<T> work, java.util.function.Consumer<T> done) {
    if (busy.get()) {
      return;
    }
    busy.set(true);
    executor.run(
        work,
        result -> {
          busy.set(false);
          done.accept(result);
        },
        error -> {
          busy.set(false);
          status.set(Status.error(Status.messageOf(error)));
        });
  }

  private static double clamp(double value, double min, double max) {
    return Math.max(min, Math.min(max, value));
  }

  private record Imported(StampTemplate template, List<StampTemplate> saved) {}

  /** {@return plantillas guardadas por el usuario} */
  public ObservableList<StampTemplate> saved() {
    return saved;
  }

  /** {@return nombre de la plantilla} */
  public StringProperty nameProperty() {
    return name;
  }

  /** {@return ancho del sello en puntos} */
  public DoubleProperty widthProperty() {
    return width;
  }

  /** {@return alto del sello en puntos} */
  public DoubleProperty heightProperty() {
    return height;
  }

  /** {@return elementos, del fondo al frente} */
  public ObservableList<ElementModel> elements() {
    return elements;
  }

  /** {@return elemento elegido} */
  public ObjectProperty<ElementModel> selectedProperty() {
    return selected;
  }

  /** {@return si hay cambios sin guardar} */
  public BooleanProperty dirtyProperty() {
    return dirty;
  }

  /** {@return si hay trabajo en curso} */
  public BooleanProperty busyProperty() {
    return busy;
  }

  /** {@return mensaje de estado} */
  public ObjectProperty<Status> statusProperty() {
    return status;
  }

  /** {@return si se puede guardar} */
  public BooleanBinding canSaveBinding() {
    return canSave;
  }
}
