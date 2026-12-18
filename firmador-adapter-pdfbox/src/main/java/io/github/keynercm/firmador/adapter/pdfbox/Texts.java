package io.github.keynercm.firmador.adapter.pdfbox;

import io.github.keynercm.firmador.domain.i18n.Translator;
import java.util.Locale;
import java.util.ResourceBundle;

/** Textos del módulo para el usuario, en el idioma actual (ver {@link Translator}). */
final class Texts {

  private static final Translator TRANSLATOR =
      Translator.of(() ->
          ResourceBundle.getBundle(
              "io.github.keynercm.firmador.adapter.pdfbox.messages", Locale.ENGLISH));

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
}
