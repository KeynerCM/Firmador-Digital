package io.github.keynercm.firmador.ui.viewmodel;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.ui.Settings;
import io.github.keynercm.firmador.ui.UiExecutor;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SettingsViewModelTest {

  private static final Path FOLDER = Path.of("firmados").toAbsolutePath();

  private final FakeUi fake = new FakeUi();

  private SettingsViewModel model() {
    return new SettingsViewModel(fake.services(), UiExecutor.direct());
  }

  @Test
  void showsTheSavedSettingsWithNothingToSave() {
    SettingsViewModel model = model();

    assertThat(model.besideOriginalProperty().get()).isTrue();
    assertThat(model.suffixProperty().get()).isEqualTo("-firmado");
    assertThat(model.sinpeTimestampsProperty().get()).isTrue();
    assertThat(model.themeProperty().get()).isEqualTo(Settings.Theme.SYSTEM);
    assertThat(model.exampleBinding().get()).isEqualTo("contrato.pdf  →  contrato-firmado.pdf");
    assertThat(model.dirtyBinding().get()).isFalse();
    assertThat(model.canSaveBinding().get()).isFalse();
  }

  @Test
  void savesAFolderSuffixTsaAndTheme() {
    SettingsViewModel model = model();
    model.besideOriginalProperty().set(false);
    model.outputFolderProperty().set(FOLDER);
    model.suffixProperty().set("_firmado");
    model.sinpeTimestampsProperty().set(false);
    model.customTimestampAuthorityProperty().set(" https://tsa.example.org/tsr ");
    model.themeProperty().set(Settings.Theme.DARK);

    assertThat(model.exampleBinding().get()).isEqualTo("contrato.pdf  →  contrato_firmado.pdf");
    assertThat(model.canSaveBinding().get()).isTrue();
    model.save();

    Settings expected =
        new Settings(
            Optional.of(FOLDER),
            "_firmado",
            URI.create("https://tsa.example.org/tsr"),
            Settings.Theme.DARK);
    assertThat(fake.savedSettings).containsExactly(expected);
    assertThat(model.savedProperty().get()).isEqualTo(expected);
    assertThat(model.dirtyBinding().get()).isFalse();
    assertThat(model.statusProperty().get().kind()).isEqualTo(Status.Kind.SUCCESS);
  }

  @Test
  void blocksSavingWhileAValueIsInvalid() {
    SettingsViewModel model = model();

    model.suffixProperty().set("../fuera");
    assertThat(model.suffixProblemBinding().get()).isNotEmpty();
    assertThat(model.exampleBinding().get()).endsWith("contrato….pdf");
    assertThat(model.canSaveBinding().get()).isFalse();

    model.suffixProperty().set("-firmado");
    model.besideOriginalProperty().set(false);
    assertThat(model.folderProblemBinding().get()).isNotEmpty();
    assertThat(model.canSaveBinding().get()).isFalse();

    model.besideOriginalProperty().set(true);
    model.sinpeTimestampsProperty().set(false);
    model.customTimestampAuthorityProperty().set("ftp://tsa.example.org");
    assertThat(model.timestampProblemBinding().get()).isNotEmpty();
    assertThat(model.canSaveBinding().get()).isFalse();

    model.save();
    assertThat(fake.savedSettings).isEmpty();
  }

  @Test
  void discardGoesBackToTheSavedSettings() {
    SettingsViewModel model = model();
    model.suffixProperty().set("-otro");
    model.themeProperty().set(Settings.Theme.LIGHT);

    model.discard();

    assertThat(model.suffixProperty().get()).isEqualTo("-firmado");
    assertThat(model.themeProperty().get()).isEqualTo(Settings.Theme.SYSTEM);
    assertThat(model.dirtyBinding().get()).isFalse();
  }

  @Test
  void restoringDefaultsNeedsASaveToApply() {
    fake.settings =
        new Settings(Optional.of(FOLDER), "_f", Settings.SINPE_TSA, Settings.Theme.DARK);
    SettingsViewModel model = model();

    model.restoreDefaults();

    assertThat(model.besideOriginalProperty().get()).isTrue();
    assertThat(model.dirtyBinding().get()).isTrue();
    assertThat(fake.savedSettings).isEmpty();
    model.save();
    assertThat(fake.savedSettings).containsExactly(Settings.defaults());
  }

  @Test
  void keepsTheDraftWhenSavingFails() {
    fake.settingsFailure = new IOException("Acceso denegado");
    SettingsViewModel model = model();
    model.suffixProperty().set("-otro");

    model.save();

    assertThat(model.statusProperty().get().kind()).isEqualTo(Status.Kind.ERROR);
    assertThat(model.statusProperty().get().message()).contains("Acceso denegado");
    assertThat(model.suffixProperty().get()).isEqualTo("-otro");
    assertThat(model.savedProperty().get()).isEqualTo(Settings.defaults());
    assertThat(model.dirtyBinding().get()).isTrue();
  }

  @Test
  void signingUsesTheSavedSuffixAndFolder() {
    SettingsViewModel settings = model();
    settings.besideOriginalProperty().set(false);
    settings.outputFolderProperty().set(FOLDER);
    settings.save();

    SignViewModel sign = new SignViewModel(fake.services(), UiExecutor.direct());
    sign.openDocument(FakeUi.INPUT);

    assertThat(sign.suggestedSignedPath()).isEqualTo(FOLDER.resolve("constancia-firmado.pdf"));
  }

  @Test
  void theProxyIsOffUntilTheUserTurnsItOnWithAValidServer() {
    SettingsViewModel model = model();
    assertThat(model.useProxyProperty().get()).isFalse();
    assertThat(model.proxyProblemBinding().get()).isEmpty();

    model.useProxyProperty().set(true);
    assertThat(model.proxyProblemBinding().get()).isNotEmpty();
    assertThat(model.canSaveBinding().get()).isFalse();
    assertThat(model.draft()).isEmpty();

    model.proxyHostProperty().set(" proxy.empresa.cr ");
    model.proxyPortProperty().set("99999");
    assertThat(model.canSaveBinding().get()).isFalse();

    model.proxyPortProperty().set("8080");
    assertThat(model.proxyProblemBinding().get()).isEmpty();
    assertThat(model.canSaveBinding().get()).isTrue();
    model.save();

    assertThat(fake.savedSettings)
        .last()
        .extracting(Settings::proxy)
        .isEqualTo(Optional.of(new Settings.Proxy("proxy.empresa.cr", 8080)));
    assertThat(model.proxyHostProperty().get()).isEqualTo("proxy.empresa.cr");
  }

  @Test
  void turningTheProxyOffIgnoresWhatWasTypedInIt() {
    SettingsViewModel model = model();
    model.useProxyProperty().set(true);
    model.proxyHostProperty().set("no es un servidor");

    model.useProxyProperty().set(false);

    assertThat(model.proxyProblemBinding().get()).isEmpty();
    assertThat(model.draft()).map(Settings::proxy).contains(Optional.empty());
  }
}
