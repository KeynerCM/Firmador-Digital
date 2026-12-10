package io.github.keynercm.firmador.adapter.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.SigningException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class Pkcs11LibraryTest {

  @TempDir Path dir;

  @Test
  void acceptsAnExistingAbsoluteLibrary() throws IOException {
    Path library = Files.createFile(dir.resolve("vendorPKCS.dll"));

    assertThat(Pkcs11Library.validate(library)).isEqualTo(library.toRealPath());
  }

  @Test
  void rejectsRelativePaths() {
    assertThatThrownBy(() -> Pkcs11Library.validate(Path.of("vendorPKCS.dll")))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("absoluta");
  }

  @Test
  void rejectsFilesThatAreNotLibraries() throws IOException {
    Path script = Files.createFile(dir.resolve("script.bat"));

    assertThatThrownBy(() -> Pkcs11Library.validate(script))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no es una librería");
  }

  @Test
  void rejectsMissingLibraries() {
    assertThatThrownBy(() -> Pkcs11Library.validate(dir.resolve("missing.so")))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("No se encontró");
  }

  @Test
  void rejectsDirectoriesNamedLikeLibraries() throws IOException {
    Path directory = Files.createDirectory(dir.resolve("fake.dll"));

    assertThatThrownBy(() -> Pkcs11Library.validate(directory))
        .isInstanceOf(SigningException.class);
  }
}
