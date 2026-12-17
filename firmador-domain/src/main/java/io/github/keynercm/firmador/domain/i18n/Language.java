package io.github.keynercm.firmador.domain.i18n;

import java.util.Locale;
import java.util.Objects;

/** Idioma de los textos para el usuario. */
public enum Language {
  /** Español, el idioma original de los textos y el predeterminado. */
  SPANISH(Locale.of("es")),
  /** Inglés. */
  ENGLISH(Locale.ENGLISH);

  private final Locale locale;

  Language(Locale locale) {
    this.locale = locale;
  }

  /** {@return la configuración regional para dar formato a números y fechas} */
  public Locale locale() {
    return locale;
  }

  /**
   * Idioma que corresponde a la configuración regional del sistema: español si el sistema está en
   * español, inglés en cualquier otro caso.
   *
   * @param system configuración regional del sistema
   * @return el idioma
   */
  public static Language of(Locale system) {
    Objects.requireNonNull(system, "system");
    return system.getLanguage().equals("es") ? SPANISH : ENGLISH;
  }
}
