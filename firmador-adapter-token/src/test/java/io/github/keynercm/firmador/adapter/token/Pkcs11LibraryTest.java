package io.github.keynercm.firmador.adapter.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.SigningException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class Pkcs11LibraryTest {

  /** Las reglas de la ruta se prueban sin la firma de código, que tiene sus propias pruebas. */
  private static final LibrarySignature ANY_SIGNATURE = library -> {};

  @TempDir Path dir;

  @Test
  void acceptsAnExistingAbsoluteLibrary() throws IOException {
    Path library = Files.createFile(dir.resolve("vendorPKCS.dll"));

    assertThat(Pkcs11Library.validate(library, ANY_SIGNATURE)).isEqualTo(library.toRealPath());
  }

  @Test
  void checksTheSignatureOfTheRealFileAndStopsIfItFails() throws IOException {
    Path library = Files.createFile(dir.resolve("vendorPKCS.dll"));
    List<Path> checked = new ArrayList<>();

    assertThatThrownBy(() ->
            Pkcs11Library.validate(
                library,
                real -> {
                  checked.add(real);
                  throw new SigningException("sin firma");
                }))
        .isInstanceOf(SigningException.class)
        .hasMessage("sin firma");
    assertThat(checked).containsExactly(library.toRealPath());
  }

  @Test
  void rejectsRelativePaths() {
    assertThatThrownBy(() -> Pkcs11Library.validate(Path.of("vendorPKCS.dll"), ANY_SIGNATURE))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("absoluta");
  }

  @Test
  void rejectsFilesThatAreNotLibraries() throws IOException {
    Path script = Files.createFile(dir.resolve("script.bat"));

    assertThatThrownBy(() -> Pkcs11Library.validate(script, ANY_SIGNATURE))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no es una librería");
  }

  @Test
  void rejectsMissingLibraries() {
    assertThatThrownBy(() -> Pkcs11Library.validate(dir.resolve("missing.so"), ANY_SIGNATURE))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("No se encontró");
  }

  @Test
  void rejectsDirectoriesNamedLikeLibraries() throws IOException {
    Path directory = Files.createDirectory(dir.resolve("fake.dll"));

    assertThatThrownBy(() -> Pkcs11Library.validate(directory, ANY_SIGNATURE))
        .isInstanceOf(SigningException.class);
  }
}
