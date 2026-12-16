package io.github.keynercm.firmador.domain;

import io.github.keynercm.firmador.domain.i18n.Translator;
import java.util.Locale;
import java.util.ResourceBundle;

/** Textos del dominio para el usuario, en el idioma actual (ver {@link Translator}). */
final class Texts {

  private static final Translator TRANSLATOR =
      Translator.of(() ->
          ResourceBundle.getBundle("io.github.keynercm.firmador.domain.messages", Locale.ENGLISH));

  private Texts() {}

  /**
   * Traduce un texto escrito en el código.
   *
   * @param spanish texto en español; debe ser un literal, para que la prueba de traducciones lo vea
   * @param args datos del texto
   * @return el texto traducido
   */
  static String tr(String spanish, Object... args) {
    return TRANSLATOR.translate(spanish, args);
  }

  /**
   * Marca un texto para traducir más tarde con {@link #translate(String, Object...)}, por ejemplo
   * el de una constante de un enum.
   *
   * @param spanish texto en español; debe ser un literal
   * @return el mismo texto
   */
  static String translatable(String spanish) {
    return spanish;
  }

  /**
   * Traduce un texto marcado con {@link #translatable(String)}.
   *
   * @param spanish texto marcado
   * @param args datos del texto
   * @return el texto traducido
   */
  static String translate(String spanish, Object... args) {
    return TRANSLATOR.translate(spanish, args);
  }
}
