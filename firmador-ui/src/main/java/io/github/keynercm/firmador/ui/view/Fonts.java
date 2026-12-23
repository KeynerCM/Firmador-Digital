package io.github.keynercm.firmador.ui.view;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.text.Font;

/**
 * Carga la tipografía Outfit (SIL Open Font License 1.1, ver {@code fonts/OFL.txt}) que usa la hoja
 * de estilos.
 *
 * <p>Cada peso es un archivo propio: JavaFX no maneja bien las fuentes variables. Los pesos 300,
 * 500 y 600 se registran como familias aparte («Outfit Light», «Outfit Medium» y «Outfit
 * SemiBold»), así que la hoja de estilos los pide por su nombre; el 400 y el 700 son la familia
 * «Outfit». Si un archivo no se puede cargar se avisa en el registro y JavaFX usa la fuente del
 * sistema.
 */
public final class Fonts {

  /** Familia del texto normal y en negrita. */
  public static final String FAMILY = "Outfit";

  /** Archivos de cada peso, en {@code fonts/} junto a la hoja de estilos. */
  static final List<String> FILES =
      List.of(
          "Outfit-Light.ttf",
          "Outfit-Regular.ttf",
          "Outfit-Medium.ttf",
          "Outfit-SemiBold.ttf",
          "Outfit-Bold.ttf");

  private static final String FOLDER = "/io/github/keynercm/firmador/ui/fonts/";
  private static final System.Logger LOG = System.getLogger(Fonts.class.getName());

  private Fonts() {}

  /**
   * Carga los pesos de Outfit una sola vez, antes de crear la primera escena.
   *
   * @return el nombre de cada fuente cargada; falta el de la que no se pudo cargar
   */
  public static List<String> load() {
    return Loaded.NAMES;
  }

  /** La JVM inicializa esta clase una sola vez, la primera vez que se pide. */
  private static final class Loaded {
    static final List<String> NAMES = loadAll();
  }

  private static List<String> loadAll() {
    List<String> names = new ArrayList<>();
    for (String file : FILES) {
      Font font = loadFile(file);
      if (font == null) {
        LOG.log(
            System.Logger.Level.WARNING,
            "No se pudo cargar la fuente {0}; se usa la del sistema",
            file);
      } else {
        names.add(font.getName());
      }
    }
    return List.copyOf(names);
  }

  private static Font loadFile(String file) {
    try (InputStream in = Fonts.class.getResourceAsStream(FOLDER + file)) {
      return in == null ? null : Font.loadFont(in, Font.getDefault().getSize());
    } catch (IOException e) {
      return null;
    }
  }
}
