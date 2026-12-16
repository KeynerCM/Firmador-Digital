package io.github.keynercm.firmador.domain.i18n;

import java.util.MissingResourceException;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.function.Supplier;

/**
 * Traduce los textos de un módulo al idioma actual.
 *
 * <p>Los textos se escriben en español en el código y ese texto es la clave de la traducción, como
 * en gettext: en español se usa tal cual y en inglés se busca en el {@code messages_en.properties}
 * del módulo. Si falta la traducción se muestra el español; una prueba revisa que no falte ninguna.
 * Los textos con datos usan el formato de {@link String#format}, con la configuración regional del
 * idioma.
 *
 * <p>Cada módulo carga su propio archivo: en un módulo con nombre, {@link ResourceBundle} solo
 * encuentra los archivos del módulo que lo llama.
 */
public final class Translator {

  private static volatile Language current = Language.SPANISH;

  private final Supplier<ResourceBundle> englishLoader;
  private volatile ResourceBundle english;

  private Translator(Supplier<ResourceBundle> englishLoader) {
    this.englishLoader = englishLoader;
  }

  /**
   * Crea el traductor de un módulo.
   *
   * @param englishLoader carga las traducciones al inglés del módulo; debe llamar a {@link
   *     ResourceBundle#getBundle(String, java.util.Locale)} desde el propio módulo
   * @return el traductor
   */
  public static Translator of(Supplier<ResourceBundle> englishLoader) {
    return new Translator(Objects.requireNonNull(englishLoader, "englishLoader"));
  }

  /** {@return el idioma actual} */
  public static Language language() {
    return current;
  }

  /**
   * Cambia el idioma de los textos que se creen desde ahora.
   *
   * @param language idioma nuevo
   */
  public static void setLanguage(Language language) {
    current = Objects.requireNonNull(language, "language");
  }

  /**
   * Traduce un texto al idioma actual.
   *
   * @param spanish texto en español, que también es la clave
   * @param args datos del texto, para {@link String#format}; sin datos, el texto se usa tal cual
   * @return el texto traducido
   */
  public String translate(String spanish, Object... args) {
    Objects.requireNonNull(spanish, "spanish");
    Language language = current;
    String pattern = language == Language.SPANISH ? spanish : english(spanish);
    return args.length == 0 ? pattern : String.format(language.locale(), pattern, args);
  }

  private String english(String spanish) {
    ResourceBundle bundle = english;
    if (bundle == null) {
      bundle = englishLoader.get();
      english = bundle;
    }
    try {
      return bundle.getString(spanish);
    } catch (MissingResourceException e) {
      return spanish;
    }
  }
}
