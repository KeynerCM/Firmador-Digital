package io.github.keynercm.firmador.adapter.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.SigningException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * Prueba la comprobación Authenticode con {@code WinVerifyTrust} real.
 *
 * <p>Usa como librería firmada una DLL del propio JDK de Temurin, que la Eclipse Foundation firma
 * (en la CI y en el equipo de desarrollo).
 */
@EnabledOnOs(OS.WINDOWS)
class AuthenticodeTest {

  private static final Path SIGNED =
      Path.of(System.getProperty("java.home"), "bin", "j2pkcs11.dll");

  @TempDir Path dir;

  @Test
  void acceptsALibraryWithAValidSignature() {
    assertThat(SIGNED).isRegularFile();

    assertThat(LibrarySignature.Authenticode.verify(SIGNED)).isZero();
    LibrarySignature.forThisSystem().check(SIGNED);
  }

  @Test
  void rejectsAnUnsignedLibrary() throws IOException {
    Path planted = Files.write(dir.resolve("vendorPKCS.dll"), new byte[] {'M', 'Z', 0, 0});

    assertThatThrownBy(() -> LibrarySignature.forThisSystem().check(planted))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no tiene una firma de código válida")
        .hasMessageContaining("no está firmada");
  }

  @Test
  void rejectsASignedLibraryThatWasAlteredAfterwards() throws IOException {
    byte[] bytes = Files.readAllBytes(SIGNED);
    // Un byte del código, lejos de la cabecera y de la firma, que va al final del archivo.
    bytes[bytes.length / 3] ^= 0x01;
    Path altered = Files.write(dir.resolve("altered.dll"), bytes);

    assertThatThrownBy(() -> LibrarySignature.forThisSystem().check(altered))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("cambió después de firmarse");
  }

  @Test
  void validatingThePathAlsoChecksTheSignature() throws IOException {
    Path planted = Files.write(dir.resolve("idoPKCS.dll"), new byte[] {'M', 'Z', 0, 0});

    assertThatThrownBy(() -> Pkcs11Library.validate(planted))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("firma de código");
    assertThat(Pkcs11Library.validate(SIGNED)).isEqualTo(SIGNED.toRealPath());
  }

  @Test
  void describesTheCommonResultsInWords() {
    assertThat(LibrarySignature.Authenticode.describe(0x800B0109)).contains("raíz de confianza");
    assertThat(LibrarySignature.Authenticode.describe(0x12345678)).endsWith("0x12345678");
  }
}
