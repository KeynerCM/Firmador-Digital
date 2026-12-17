package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.domain.i18n.Language;
import io.github.keynercm.firmador.domain.i18n.Translator;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;
import picocli.CommandLine.Model.ArgSpec;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Model.OptionSpec;
import picocli.CommandLine.Model.PositionalParamSpec;

/** Ayuda de la línea de comandos en los dos idiomas. */
class CliHelpTest {

  private static final Set<String> HEADINGS =
      Set.of(
          "usage.synopsisHeading",
          "usage.commandListHeading",
          "usage.optionListHeading",
          "selloVisible.heading",
          "mixinStandardHelpOptions.help",
          "mixinStandardHelpOptions.version");

  @AfterEach
  void backToSpanish() {
    Translator.setLanguage(Language.SPANISH);
  }

  @Test
  void spanishHelpHasSpanishHeadings() {
    String help = commandLine().getSubcommands().get("firmar").getUsageMessage();

    assertThat(help).contains("Uso:", "PDF a firmar.", "Sello visible:", "Muestra esta ayuda");
  }

  @Test
  void everyDescriptionHasItsEnglishTranslation() {
    CommandLine spanish = commandLine();
    Translator.setLanguage(Language.ENGLISH);
    CommandLine english = commandLine();

    List<String> untranslated = new ArrayList<>();
    compare(spanish.getCommandSpec(), english.getCommandSpec(), untranslated);

    assertThat(untranslated).isEmpty();
    assertThat(english.getSubcommands().get("firmar").getUsageMessage())
        .contains("Usage:", "PDF to sign.", "Visible stamp:", "Show this help message");
  }

  @Test
  void messagesFollowTheLanguage() {
    Translator.setLanguage(Language.ENGLISH);
    StringWriter out = new StringWriter();
    StringWriter err = new StringWriter();

    int code =
        FirmadorCli.run(
            new String[] {"certificados", "--slot", "3"},
            new PrintWriter(out, true),
            new PrintWriter(err, true));

    assertThat(code).isEqualTo(1);
    assertThat(err.toString())
        .contains("Error: The --slot option only applies together with --pkcs11.");
  }

  @Test
  void theEnglishFileHasNoUnusedKeys() {
    Set<String> expected = new TreeSet<>(HEADINGS);
    keys(commandLine().getCommandSpec(), expected);
    ResourceBundle english =
        ResourceBundle.getBundle("io.github.keynercm.firmador.app.cli", Locale.ENGLISH);

    Set<String> unused = new TreeSet<>(english.keySet());
    unused.removeAll(expected);

    assertThat(unused).isEmpty();
  }

  private static void compare(CommandSpec spanish, CommandSpec english, List<String> untranslated) {
    String name = english.qualifiedName(" ");
    check(
        name,
        spanish.usageMessage().description(),
        english.usageMessage().description(),
        untranslated);
    for (OptionSpec option : english.options()) {
      check(
          name + " " + option.longestName(),
          spanish.findOption(option.longestName()).description(),
          option.description(),
          untranslated);
    }
    for (int i = 0; i < english.positionalParameters().size(); i++) {
      PositionalParamSpec parameter = english.positionalParameters().get(i);
      check(
          name + " " + parameter.paramLabel(),
          spanish.positionalParameters().get(i).description(),
          parameter.description(),
          untranslated);
    }
    for (String sub : english.subcommands().keySet()) {
      compare(
          spanish.subcommands().get(sub).getCommandSpec(),
          english.subcommands().get(sub).getCommandSpec(),
          untranslated);
    }
  }

  private static void check(
      String where, String[] spanish, String[] english, List<String> untranslated) {
    if (english.length == 0 || String.join(" ", spanish).equals(String.join(" ", english))) {
      untranslated.add(where);
    }
  }

  private static void keys(CommandSpec spec, Set<String> keys) {
    String prefix = spec.qualifiedName(".");
    keys.add(prefix + ".usage.description");
    for (ArgSpec arg : spec.args()) {
      if (arg instanceof OptionSpec option) {
        keys.add(prefix + "." + option.longestName().replaceFirst("^-+", ""));
      } else if (arg instanceof PositionalParamSpec parameter) {
        keys.add(prefix + "." + parameter.paramLabel() + "[" + parameter.index() + "]");
      }
    }
    spec.subcommands().values().forEach(sub -> keys(sub.getCommandSpec(), keys));
  }

  private static CommandLine commandLine() {
    StringWriter text = new StringWriter();
    return FirmadorCli.commandLine(new PrintWriter(text), new PrintWriter(text));
  }
}
