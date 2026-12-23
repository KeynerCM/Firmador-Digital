package io.github.keynercm.firmador.app;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.keynercm.firmador.adapter.dss.DssTrustServices;
import io.github.keynercm.firmador.ui.Settings;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** Ajustes en disco y su efecto sobre dónde se guardan los firmados. */
class DesktopSettingsTest {

  @TempDir Path dir;

  private final List<Settings> applied = new ArrayList<>();

  private SettingsFile settingsFile() {
    return new SettingsFile(dir.resolve("datos").resolve("ajustes.properties"), applied::add);
  }

  @Test
  void factoryTimestampAuthorityIsTheSinpeOneTheAdapterUses() {
    assertThat(Settings.SINPE_TSA).isEqualTo(DssTrustServices.TSA_SINPE);
  }

  @Test
  void startsWithFactorySettingsAndAppliesThem() {
    SettingsFile settings = settingsFile();

    assertThat(settings.current()).isEqualTo(Settings.defaults());
    assertThat(applied).containsExactly(Settings.defaults());
  }

  @Test
  void savesAppliesAndReadsBackEverySetting() throws IOException {
    Settings chosen =
        new Settings(
            Optional.of(dir.resolve("Firmados con tilde é")),
            "_(firmado)",
            URI.create("https://tsa.example.org/tsr"),
            Settings.Theme.DARK,
            false,
            Settings.LanguageChoice.ENGLISH,
            Optional.of(dir.resolve("controlador").resolve("libASEP11.so")));

    settingsFile().save(chosen);

    assertThat(applied).last().isEqualTo(chosen);
    assertThat(settingsFile().current()).isEqualTo(chosen);
  }

  @Test
  void replacesEachDamagedValueWithItsFactoryValue() throws IOException {
    Path file = Files.createDirectories(dir.resolve("datos")).resolve("ajustes.properties");
    Files.writeString(
        file,
        """
        carpeta-salida=relativa/no/vale
        sufijo=../../fuera
        tsa=file:///C:/tsa
        tema=oscuro
        idioma=klingon
        """,
        StandardCharsets.UTF_8);

    Settings settings = settingsFile().current();

    assertThat(settings.outputFolder()).isEmpty();
    assertThat(settings.signedSuffix()).isEqualTo(Settings.DEFAULT_SUFFIX);
    assertThat(settings.timestampAuthority()).isEqualTo(Settings.SINPE_TSA);
    assertThat(settings.theme()).isEqualTo(Settings.Theme.DARK);
    assertThat(settings.language()).isEqualTo(Settings.LanguageChoice.SYSTEM);
  }

  @Test
  void theSystemLanguageIsSpanishOnlyOnASpanishSystem() {
    assertThat(Settings.LanguageChoice.SYSTEM.resolve(java.util.Locale.of("es", "CR")))
        .isEqualTo(io.github.keynercm.firmador.domain.i18n.Language.SPANISH);
    assertThat(Settings.LanguageChoice.SYSTEM.resolve(java.util.Locale.US))
        .isEqualTo(io.github.keynercm.firmador.domain.i18n.Language.ENGLISH);
    assertThat(Settings.LanguageChoice.SPANISH.resolve(java.util.Locale.US))
        .isEqualTo(io.github.keynercm.firmador.domain.i18n.Language.SPANISH);
  }

  @Test
  void ignoresAnOversizedFile() throws IOException {
    Path file = Files.createDirectories(dir.resolve("datos")).resolve("ajustes.properties");
    Files.write(file, new byte[(int) SettingsFile.MAX_BYTES + 1]);

    assertThat(settingsFile().current()).isEqualTo(Settings.defaults());
  }

  @Test
  void signedFilesUseTheChosenFolderAndSuffix() throws IOException {
    Path folder = Files.createDirectories(dir.resolve("firmados"));
    Path original = dir.resolve("originales").resolve("Contrato.pdf");
    Settings settings =
        new Settings(Optional.of(folder), "_firmado", Settings.SINPE_TSA, Settings.Theme.SYSTEM);

    Path target = new DesktopAdapters.DiskDocuments(() -> settings).signedPathFor(original);

    assertThat(target).isEqualTo(folder.resolve("Contrato_firmado.pdf"));
  }

  @Test
  void fallsBackBesideTheOriginalWhenTheFolderIsGone() {
    Path original = dir.resolve("Contrato.pdf");
    Settings settings =
        new Settings(
            Optional.of(dir.resolve("memoria-usb-desconectada")),
            Settings.DEFAULT_SUFFIX,
            Settings.SINPE_TSA,
            Settings.Theme.SYSTEM);

    Path target = new DesktopAdapters.DiskDocuments(() -> settings).signedPathFor(original);

    assertThat(target).isEqualTo(dir.resolve("Contrato-firmado.pdf"));
  }

  @Test
  void neverSuggestsAnExistingFile() throws IOException {
    Path original = dir.resolve("Contrato.pdf");
    Files.createFile(dir.resolve("Contrato-firmado.pdf"));

    Path target = new DesktopAdapters.DiskDocuments(Settings::defaults).signedPathFor(original);

    assertThat(target).isEqualTo(dir.resolve("Contrato-firmado (2).pdf"));
  }

  @Test
  void savesAndReadsBackTheProxy() throws IOException {
    Settings chosen =
        new Settings(
            Optional.empty(),
            Settings.DEFAULT_SUFFIX,
            Settings.SINPE_TSA,
            Settings.Theme.SYSTEM,
            true,
            Settings.LanguageChoice.SYSTEM,
            Optional.empty(),
            Optional.of(new Settings.Proxy("proxy.empresa.cr", 3128)));

    settingsFile().save(chosen);

    assertThat(settingsFile().current().proxy())
        .contains(new Settings.Proxy("proxy.empresa.cr", 3128));
  }

  @Test
  void aDamagedProxyMeansDirectConnections() throws IOException {
    Path file = Files.createDirectories(dir.resolve("datos")).resolve("ajustes.properties");
    Files.writeString(
        file, "proxy-servidor=http://proxy\nproxy-puerto=8080\n", StandardCharsets.UTF_8);
    assertThat(settingsFile().current().proxy()).isEmpty();

    Files.writeString(
        file, "proxy-servidor=proxy.empresa.cr\nproxy-puerto=0\n", StandardCharsets.UTF_8);
    assertThat(settingsFile().current().proxy()).isEmpty();
  }

  @Test
  void theSavedProxyIsAppliedToTheNetworkServices() throws IOException {
    DssTrustServices services = DssTrustServices.costaRica();
    SettingsFile settings =
        new SettingsFile(
            dir.resolve("datos").resolve("ajustes.properties"),
            applied -> Wiring.applyProxy(services, applied));

    settings.save(
        new Settings(
            Optional.empty(),
            Settings.DEFAULT_SUFFIX,
            Settings.SINPE_TSA,
            Settings.Theme.SYSTEM,
            true,
            Settings.LanguageChoice.SYSTEM,
            Optional.empty(),
            Optional.of(new Settings.Proxy("10.0.0.5", 8080))));
    assertThat(services.proxy()).contains("10.0.0.5:8080");

    settings.save(Settings.defaults());
    assertThat(services.proxy()).isEmpty();
  }

  /** Como el historial: un antivirus que retiene el archivo un momento no impide guardar. */
  @Test
  @EnabledOnOs(OS.WINDOWS)
  void savingWaitsForAProgramThatHoldsTheSettingsForAMoment()
      throws IOException, InterruptedException {
    SettingsFile settings = settingsFile();
    settings.save(Settings.defaults());
    Path file = dir.resolve("datos").resolve("ajustes.properties");
    CountDownLatch opened = new CountDownLatch(1);
    Thread release = Thread.ofVirtual().start(() -> holdFor300Millis(file.toFile(), opened));
    opened.await();

    Settings dark =
        new Settings(
            Optional.empty(), Settings.DEFAULT_SUFFIX, Settings.SINPE_TSA, Settings.Theme.DARK);
    settings.save(dark);
    release.join();

    assertThat(settingsFile().current()).isEqualTo(dark);
  }

  /** Abre el archivo como lo haría un antivirus, avisa y lo suelta a los 300 ms. */
  private static void holdFor300Millis(java.io.File file, CountDownLatch opened) {
    try (FileInputStream held = new FileInputStream(file)) {
      opened.countDown();
      Thread.sleep(300);
      held.getChannel().force(false);
    } catch (IOException | InterruptedException e) {
      opened.countDown();
      Thread.currentThread().interrupt();
    }
  }
}
