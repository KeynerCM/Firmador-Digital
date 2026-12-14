package io.github.keynercm.firmador.domain.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.LaterChange;
import java.util.ListResourceBundle;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TranslatorTest {

  private final AtomicInteger loads = new AtomicInteger();

  private final Translator translator =
      Translator.of(() -> {
        loads.incrementAndGet();
        return new ListResourceBundle() {
          @Override
          protected Object[][] getContents() {
            return new Object[][] {
              {"Firmar", "Sign"},
              {"%d páginas de %s", "%d pages of %s"},
            };
          }
        };
      });

  @AfterEach
  void backToSpanish() {
    Translator.setLanguage(Language.SPANISH);
  }

  @Test
  void spanishIsTheDefaultAndUsesTheTextAsWritten() {
    assertThat(Translator.language()).isEqualTo(Language.SPANISH);
    assertThat(translator.translate("Firmar")).isEqualTo("Firmar");
    assertThat(translator.translate("%d páginas de %s", 1500, "acta.pdf"))
        .isEqualTo("1500 páginas de acta.pdf");
    assertThat(loads).hasValue(0);
  }

  @Test
  void englishLooksUpTheTranslationOnce() {
    Translator.setLanguage(Language.ENGLISH);

    assertThat(translator.translate("Firmar")).isEqualTo("Sign");
    assertThat(translator.translate("%d páginas de %s", 3, "acta.pdf"))
        .isEqualTo("3 pages of acta.pdf");
    assertThat(loads).hasValue(1);
  }

  @Test
  void aMissingTranslationShowsTheSpanishText() {
    Translator.setLanguage(Language.ENGLISH);

    assertThat(translator.translate("Validar")).isEqualTo("Validar");
  }

  @Test
  void aTextWithoutDataIsNotFormatted() {
    assertThat(translator.translate("Zoom al 100 %")).isEqualTo("Zoom al 100 %");
  }

  @Test
  void theSystemLanguageIsSpanishOnlyForSpanish() {
    assertThat(Language.of(Locale.of("es", "CR"))).isEqualTo(Language.SPANISH);
    assertThat(Language.of(Locale.US)).isEqualTo(Language.ENGLISH);
    assertThat(Language.of(Locale.FRENCH)).isEqualTo(Language.ENGLISH);
  }

  @Test
  void domainTextsFollowTheLanguage() {
    assertThat(LaterChange.OTHER_SIGNATURES.description())
        .isEqualTo("Se agregaron otras firmas después de esta firma.");

    Translator.setLanguage(Language.ENGLISH);

    assertThat(LaterChange.OTHER_SIGNATURES.description())
        .isEqualTo("Other signatures were added after this signature.");
    assertThat(
            ResourceBundle.getBundle("io.github.keynercm.firmador.domain.messages", Locale.ENGLISH))
        .isNotNull();
  }
}
