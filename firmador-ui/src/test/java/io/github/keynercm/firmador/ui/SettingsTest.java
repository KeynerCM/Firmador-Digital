package io.github.keynercm.firmador.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SettingsTest {

  @Test
  void factorySettingsSignBesideTheOriginalWithTheSinpeTsa() {
    Settings settings = Settings.defaults();

    assertThat(settings.outputFolder()).isEmpty();
    assertThat(settings.signedSuffix()).isEqualTo("-firmado");
    assertThat(settings.usesSinpeTimestamps()).isTrue();
    assertThat(settings.theme()).isEqualTo(Settings.Theme.SYSTEM);
  }

  @ParameterizedTest
  @ValueSource(strings = {"-firmado", "_firmado", "(firmado digital)", "-v2.1", "-ñandú"})
  void acceptsSuffixesThatAreSafeInFileNames(String suffix) {
    assertThat(Settings.suffixProblem(suffix)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "   ",
        "/../otro",
        "a\\b",
        "x:y",
        "fin.",
        " -firmado",
        "-firmado ",
        "a*b",
        "a\tb"
      })
  void rejectsSuffixesThatCouldEscapeOrBreakTheFileName(String suffix) {
    assertThat(Settings.suffixProblem(suffix)).isPresent();
  }

  @Test
  void rejectsSuffixesLongerThanTheLimit() {
    assertThat(Settings.suffixProblem("a".repeat(Settings.MAX_SUFFIX_LENGTH))).isEmpty();
    assertThat(Settings.suffixProblem("a".repeat(Settings.MAX_SUFFIX_LENGTH + 1))).isPresent();
  }

  @ParameterizedTest
  @ValueSource(strings = {"http://tsa.sinpe.fi.cr/tsaHttp/", "https://tsa.example.org:8443/tsr"})
  void acceptsHttpTimestampAuthorities(String address) {
    assertThat(Settings.timestampAuthorityProblem(address)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "tsa.example.org",
        "ftp://tsa.example.org/",
        "https://u:p@tsa.example.org/",
        "https://tsa.example.org/#x",
        "https://tsa example.org/"
      })
  void rejectsOtherTimestampAuthorityAddresses(String address) {
    assertThat(Settings.timestampAuthorityProblem(address)).isPresent();
  }

  @Test
  void theOutputFolderMustBeAFullPath() {
    assertThatThrownBy(() ->
            new Settings(
                Optional.of(Path.of("relativa")),
                Settings.DEFAULT_SUFFIX,
                Settings.SINPE_TSA,
                Settings.Theme.LIGHT))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() ->
            new Settings(
                Optional.empty(),
                "../x",
                URI.create("https://tsa.example.org/"),
                Settings.Theme.LIGHT))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void thePkcs11LibraryMustBeAFullPath() {
    Settings defaults = Settings.defaults();

    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            new Settings(
                defaults.outputFolder(),
                defaults.signedSuffix(),
                defaults.timestampAuthority(),
                defaults.theme(),
                defaults.keepHistory(),
                defaults.language(),
                java.util.Optional.of(java.nio.file.Path.of("libASEP11.so"))))
        .isInstanceOf(IllegalArgumentException.class);
    org.assertj.core.api.Assertions.assertThat(defaults.pkcs11Library()).isEmpty();
  }

  @Test
  void factorySettingsConnectWithoutAProxy() {
    assertThat(Settings.defaults().proxy()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "  ",
        "http://proxy.empresa.cr",
        "proxy.empresa.cr:8080",
        "proxy empresa",
        "usuario@proxy",
        "[::1]",
        "proxý.cr"
      })
  void rejectsProxyServersThatAreNotANameOrAnAddress(String host) {
    assertThat(Settings.proxyProblem(host, "8080")).isPresent();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "0", "65536", "-1", "80a", "123456", "+80"})
  void rejectsProxyPortsThatAreNotBetween1And65535(String port) {
    assertThat(Settings.proxyProblem("proxy.empresa.cr", port)).isPresent();
  }

  @Test
  void acceptsProxyNamesAndAddresses() {
    assertThat(Settings.proxyProblem(" proxy.empresa.cr ", " 8080 ")).isEmpty();
    assertThat(Settings.proxyProblem("10.0.0.5", "3128")).isEmpty();
    assertThat(Settings.proxyProblem("fe80::1", "65535")).isEmpty();
    assertThat(new Settings.Proxy("proxy.empresa.cr", 8080)).hasToString("proxy.empresa.cr:8080");
    assertThatThrownBy(() -> new Settings.Proxy("proxy.empresa.cr", 0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
