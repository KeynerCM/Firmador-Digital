package io.github.keynercm.firmador.adapter.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.keynercm.firmador.domain.SigningException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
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

  @Test
  void acceptsVersionedSharedObjects() throws IOException {
    Path library = Files.createFile(dir.resolve("libopensc-pkcs11.so.1"));

    assertThat(Pkcs11Library.validate(library, ANY_SIGNATURE)).isEqualTo(library.toRealPath());
  }

  @Test
  void rejectsNetworkPaths() {
    // SEC-A5: abrir \\\\servidor\\recurso entrega las credenciales de Windows al servidor. La
    // ruta se arma al ejecutar para no escribir una ruta absoluta fija en el código.
    String network = String.join("\\", "", "", "servidor", "recurso", "lib.dll");

    assertThatThrownBy(() -> Pkcs11Library.validate(Path.of(network), ANY_SIGNATURE))
        .isInstanceOf(SigningException.class);
  }

  @Test
  void rejectsQuotesThatWouldInjectSunPkcs11Options() {
    // SEC-M2: DSS escribe library = "<ruta>" en la configuración de SunPKCS11.
    Path injected;
    try {
      injected = dir.resolve("a\nslotListIndex = 3.dll");
    } catch (InvalidPathException e) {
      // Windows ya no admite saltos de línea ni comillas en una ruta.
      return;
    }

    assertThatThrownBy(() -> Pkcs11Library.validate(injected, ANY_SIGNATURE))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("caracteres no admitidos");
  }

  @Test
  @EnabledOnOs({OS.LINUX, OS.MAC})
  void aCleanLinkToAPathWithQuotesIsRejected() throws IOException {
    // Auditoría v2 (V2-M6): la comilla estaba en el destino del enlace, no en la ruta indicada.
    Path target = Files.createFile(dir.resolve("a\"b.so"));
    Path link = Files.createSymbolicLink(dir.resolve("limpia.so"), target);

    assertThatThrownBy(() -> Pkcs11Library.validate(link, ANY_SIGNATURE))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("caracteres no admitidos");
  }

  @Test
  void onlyALocalWindowsFolderIsAcceptedAsSystemRoot() {
    // Las rutas se arman al ejecutar para no escribir rutas absolutas fijas en el código.
    String windows = String.join("\\", "C:", "Windows");
    String otherDrive = String.join("\\", "D:", "Windows");
    Path standard = Path.of(windows, "System32", "wintrust.dll");
    String network = String.join("\\", "", "", "servidor", "recurso");

    assertThat(LibrarySignature.Authenticode.systemWintrust(otherDrive))
        .isEqualTo(Path.of(otherDrive, "System32", "wintrust.dll"));
    assertThat(LibrarySignature.Authenticode.systemWintrust(network)).isEqualTo(standard);
    assertThat(LibrarySignature.Authenticode.systemWintrust("Windows")).isEqualTo(standard);
    assertThat(LibrarySignature.Authenticode.systemWintrust(null)).isEqualTo(standard);
  }

  @Test
  @EnabledOnOs({OS.LINUX, OS.MAC})
  void aLibraryInAFolderOthersCanWriteIsRejected() throws IOException {
    Path folder = Files.createDirectory(dir.resolve("controlador"));
    Path library = Files.createFile(folder.resolve("libtarjeta.so"));
    Files.setPosixFilePermissions(library, PosixFilePermissions.fromString("rwxr-xr-x"));
    Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwxr-xr-x"));
    Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------"));

    LibrarySignature.ownerOnlyWritable(library.toRealPath());

    Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwxrwxrwx"));
    assertThatThrownBy(() -> LibrarySignature.ownerOnlyWritable(library.toRealPath()))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("Otros usuarios");
  }

  @Test
  void checksTheNameOfTheRealFileNotOfTheLink() throws IOException {
    Path script = Files.createFile(dir.resolve("script.bat"));
    Path link;
    try {
      link = Files.createSymbolicLink(dir.resolve("vendorPKCS.dll"), script);
    } catch (IOException | UnsupportedOperationException e) {
      // Windows solo crea enlaces simbólicos con privilegios o en modo desarrollador.
      return;
    }

    assertThatThrownBy(() -> Pkcs11Library.validate(link, ANY_SIGNATURE))
        .isInstanceOf(SigningException.class)
        .hasMessageContaining("no es una librería");
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void theWindowsTrustLibraryIsLoadedFromTheSystemFolder() {
    assertThat(LibrarySignature.Authenticode.systemWintrust())
        .isAbsolute()
        .endsWith(Path.of("System32", "wintrust.dll"));
  }

  @Test
  void explainsPinErrorsThatCanLockTheCard() {
    assertThat(
            Pkcs11Errors.describe(
                new IllegalStateException("login", new IllegalStateException("CKR_PIN_INCORRECT"))))
        .hasValueSatisfying(message -> assertThat(message).contains("PIN es incorrecto"));
    assertThat(Pkcs11Errors.describe(new IllegalStateException("CKR_PIN_LOCKED")))
        .hasValueSatisfying(message -> assertThat(message).contains("bloqueada"));
    assertThat(Pkcs11Errors.describe(new IllegalStateException("otro"))).isEmpty();
  }

  @Test
  void aCancelledPinKeepsItsOwnMessage() {
    var cancelled =
        new io.github.keynercm.firmador.domain.TokenException(
            "Se canceló el ingreso del PIN.", null);

    assertThat(Pkcs11Errors.describe(new IllegalStateException("login", cancelled)))
        .contains("Se canceló el ingreso del PIN.");
  }

  @Test
  void explainsAWrongSlotAndACardWithoutPin() {
    assertThat(Pkcs11Errors.describe(new IllegalStateException("CKR_SLOT_ID_INVALID")))
        .hasValueSatisfying(message -> assertThat(message).contains("--slot"));
    assertThat(Pkcs11Errors.describe(new IllegalStateException("CKR_USER_PIN_NOT_INITIALIZED")))
        .hasValueSatisfying(message -> assertThat(message).contains("no tiene un PIN"));
  }
}
