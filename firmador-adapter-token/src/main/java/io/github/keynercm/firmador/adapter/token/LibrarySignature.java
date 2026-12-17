package io.github.keynercm.firmador.adapter.token;

import static io.github.keynercm.firmador.adapter.token.Texts.tr;

import io.github.keynercm.firmador.domain.SigningException;
import java.io.IOException;
import java.lang.foreign.AddressLayout;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Comprueba la firma de código de una librería nativa antes de cargarla (amenaza T5).
 *
 * <p>En Windows se exige una firma Authenticode incrustada y válida, comprobada con {@code
 * WinVerifyTrust}: la librería PKCS#11 de la tarjeta la trae (la de IDEMIA está firmada por su
 * fabricante), y una DLL plantada o alterada no. En los demás sistemas las librerías no suelen
 * llevar firma de código y no se comprueba.
 */
@FunctionalInterface
interface LibrarySignature {

  /**
   * Comprueba la librería.
   *
   * @param library ruta real de la librería
   * @throws SigningException si la firma falta o no es válida
   */
  void check(Path library);

  /**
   * La comprobación que corresponde al sistema operativo en el que corre la aplicación.
   *
   * @return Authenticode en Windows; en los demás sistemas, ninguna
   */
  static LibrarySignature forThisSystem() {
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    return os.startsWith("windows") ? Authenticode::check : LibrarySignature::ownerOnlyWritable;
  }

  /**
   * En Linux y macOS no hay firma de código que comprobar de forma portable; al menos la librería
   * no puede ser modificable por el grupo ni por otros usuarios, que podrían cambiarla por la suya.
   *
   * @param library ruta real de la librería
   * @throws SigningException si otros usuarios pueden modificarla
   */
  static void ownerOnlyWritable(Path library) {
    try {
      if (!Files.getFileStore(library).supportsFileAttributeView(PosixFileAttributeView.class)) {
        return;
      }
      String user = System.getProperty("user.name", "");
      // La librería y cada carpeta hasta la raíz: quien puede escribir en una carpeta puede
      // reemplazar lo que hay dentro. Una carpeta compartida con el bit pegajoso (como /tmp) no
      // deja
      // reemplazar archivos ajenos.
      for (Path path = library; path != null; path = path.getParent()) {
        if (!trusted(path, path.equals(library), user)) {
          throw new SigningException(
              tr(
                  "Otros usuarios del equipo pueden modificar la librería PKCS#11, así que no se"
                      + " carga: %s",
                  path));
        }
      }
    } catch (IOException e) {
      throw new SigningException(tr("No se pudo comprobar la librería PKCS#11: %s", library), e);
    }
  }

  /** Su dueño es root o el usuario, y nadie más puede escribir (salvo carpeta pegajosa). */
  private static boolean trusted(Path path, boolean isLibrary, String user) throws IOException {
    String owner = Files.getOwner(path, LinkOption.NOFOLLOW_LINKS).getName();
    if (!owner.equals("root") && !owner.equals(user)) {
      return false;
    }
    Set<PosixFilePermission> permissions =
        Files.getPosixFilePermissions(path, LinkOption.NOFOLLOW_LINKS);
    boolean othersWrite =
        permissions.contains(PosixFilePermission.GROUP_WRITE)
            || permissions.contains(PosixFilePermission.OTHERS_WRITE);
    return !othersWrite || (!isLibrary && sticky(path));
  }

  private static boolean sticky(Path folder) {
    int stickyBit = 0x200; // 01000 en los permisos de Unix
    try {
      return (((Integer) Files.getAttribute(folder, "unix:mode", LinkOption.NOFOLLOW_LINKS))
              & stickyBit)
          != 0;
    } catch (IOException | UnsupportedOperationException | IllegalArgumentException e) {
      return false;
    }
  }

  /** Firma Authenticode con {@code WinVerifyTrust} de {@code wintrust.dll}, mediante FFM. */
  final class Authenticode {

    /** {@code WINTRUST_ACTION_GENERIC_VERIFY_V2}: {00AAC56B-CD44-11d0-8CC2-00C04FC295EE}. */
    private static final byte[] GENERIC_VERIFY_V2 = {
      0x6B,
      (byte) 0xC5,
      (byte) 0xAA,
      0x00,
      0x44,
      (byte) 0xCD,
      (byte) 0xD0,
      0x11,
      (byte) 0x8C,
      (byte) 0xC2,
      0x00,
      (byte) 0xC0,
      0x4F,
      (byte) 0xC2,
      (byte) 0x95,
      (byte) 0xEE
    };

    private static final int WTD_UI_NONE = 2;

    /** Revisa la revocación de toda la cadena, con lo que Windows ya tenga en su caché. */
    private static final int WTD_REVOKE_WHOLECHAIN = 1;

    private static final int WTD_CHOICE_FILE = 1;
    private static final int WTD_STATEACTION_VERIFY = 1;
    private static final int WTD_STATEACTION_CLOSE = 2;

    /** Sin descargas: la comprobación no depende de la red ni puede quedarse esperándola. */
    private static final int WTD_CACHE_ONLY_URL_RETRIEVAL = 0x1000;

    private static final int TRUST_E_NOSIGNATURE = 0x800B0100;
    private static final int TRUST_E_SUBJECT_FORM_UNKNOWN = 0x800B0003;
    private static final int TRUST_E_BAD_DIGEST = 0x80096010;
    private static final int TRUST_E_EXPLICIT_DISTRUST = 0x800B0111;
    private static final int CERT_E_UNTRUSTEDROOT = 0x800B0109;
    private static final int CERT_E_REVOKED = 0x800B010C;
    private static final int CRYPT_E_SECURITY_SETTINGS = 0x80092026;

    /**
     * Sin datos de revocación en la caché: no se sabe si está revocado. Se acepta, porque exigir la
     * red dejaría sin tarjeta a quien no tiene conexión; un certificado que sí consta como revocado
     * se rechaza.
     */
    private static final Set<Integer> REVOCATION_UNKNOWN =
        Set.of(0x80092012, 0x80092013, 0x800B010E);

    private static final ValueLayout.OfInt DWORD = ValueLayout.JAVA_INT;
    private static final AddressLayout POINTER = ValueLayout.ADDRESS;

    /** {@code WINTRUST_FILE_INFO}. */
    private static final MemoryLayout FILE_INFO =
        MemoryLayout.structLayout(
            DWORD.withName("cbStruct"),
            MemoryLayout.paddingLayout(4),
            POINTER.withName("pcwszFilePath"),
            POINTER.withName("hFile"),
            POINTER.withName("pgKnownSubject"));

    /** {@code WINTRUST_DATA}. */
    private static final MemoryLayout TRUST_DATA =
        MemoryLayout.structLayout(
            DWORD.withName("cbStruct"),
            MemoryLayout.paddingLayout(4),
            POINTER.withName("pPolicyCallbackData"),
            POINTER.withName("pSIPClientData"),
            DWORD.withName("dwUIChoice"),
            DWORD.withName("fdwRevocationChecks"),
            DWORD.withName("dwUnionChoice"),
            MemoryLayout.paddingLayout(4),
            POINTER.withName("pFile"),
            DWORD.withName("dwStateAction"),
            MemoryLayout.paddingLayout(4),
            POINTER.withName("hWVTStateData"),
            POINTER.withName("pwszURLReference"),
            DWORD.withName("dwProvFlags"),
            DWORD.withName("dwUIContext"),
            POINTER.withName("pSignatureSettings"));

    private Authenticode() {}

    /**
     * Exige una firma Authenticode válida en la librería.
     *
     * @param library ruta real de la librería
     * @throws SigningException si la firma falta, no es válida o no se pudo comprobar
     */
    static void check(Path library) {
      int result;
      try {
        result = verify(library);
      } catch (RuntimeException e) {
        throw new SigningException(
            tr("No se pudo comprobar la firma de la librería PKCS#11: %s", library), e);
      }
      if (result != 0 && !REVOCATION_UNKNOWN.contains(result)) {
        throw new SigningException(
            tr(
                "La librería PKCS#11 no tiene una firma de código válida (%s), así que no se"
                    + " carga: %s. Use la librería que instala el controlador de la tarjeta.",
                describe(result), library));
      }
    }

    /**
     * Llama a {@code WinVerifyTrust} y devuelve su resultado: 0 si la firma es válida y de
     * confianza, o el código de error de Windows.
     *
     * @param library ruta de la librería
     * @return el resultado de {@code WinVerifyTrust}
     */
    // Llamar a código nativo es un método restringido (JEP 472). Solo se hace aquí, con estructuras
    // de tamaño fijo que se reservan y liberan en este mismo método.
    @SuppressWarnings("restricted")
    static int verify(Path library) {
      // Las estructuras asumen punteros de 64 bits, como el instalador de la aplicación.
      if (POINTER.byteSize() != 8) {
        throw new IllegalStateException("WinVerifyTrust requiere un proceso de 64 bits");
      }
      try (Arena arena = Arena.ofConfined()) {
        MethodHandle winVerifyTrust =
            Linker.nativeLinker()
                .downcallHandle(
                    SymbolLookup.libraryLookup(systemWintrust(), arena)
                        .findOrThrow("WinVerifyTrust"),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, POINTER, POINTER, POINTER));

        MemorySegment action = arena.allocate(GENERIC_VERIFY_V2.length, 4);
        action.copyFrom(MemorySegment.ofArray(GENERIC_VERIFY_V2));

        MemorySegment path = arena.allocateFrom(library.toString(), StandardCharsets.UTF_16LE);
        MemorySegment fileInfo = arena.allocate(FILE_INFO);
        fileInfo.set(DWORD, 0, (int) FILE_INFO.byteSize());
        fileInfo.set(POINTER, offset(FILE_INFO, "pcwszFilePath"), path);

        MemorySegment data = arena.allocate(TRUST_DATA);
        data.set(DWORD, 0, (int) TRUST_DATA.byteSize());
        data.set(DWORD, offset(TRUST_DATA, "dwUIChoice"), WTD_UI_NONE);
        data.set(DWORD, offset(TRUST_DATA, "fdwRevocationChecks"), WTD_REVOKE_WHOLECHAIN);
        data.set(DWORD, offset(TRUST_DATA, "dwUnionChoice"), WTD_CHOICE_FILE);
        data.set(POINTER, offset(TRUST_DATA, "pFile"), fileInfo);
        data.set(DWORD, offset(TRUST_DATA, "dwStateAction"), WTD_STATEACTION_VERIFY);
        data.set(DWORD, offset(TRUST_DATA, "dwProvFlags"), WTD_CACHE_ONLY_URL_RETRIEVAL);

        // INVALID_HANDLE_VALUE: no hay un usuario al que mostrarle ventanas.
        MemorySegment noWindow = MemorySegment.ofAddress(-1L);
        int result = (int) winVerifyTrust.invokeExact(noWindow, action, data);
        // El estado que reservó la verificación se libera siempre; su resultado no importa.
        data.set(DWORD, offset(TRUST_DATA, "dwStateAction"), WTD_STATEACTION_CLOSE);
        winVerifyTrust.invoke(noWindow, action, data);
        return result;
      } catch (RuntimeException | Error e) {
        throw e;
      } catch (Throwable e) {
        throw new IllegalStateException("WinVerifyTrust falló", e);
      }
    }

    /**
     * {@code wintrust.dll} de la carpeta del sistema, por ruta completa: no está entre las
     * bibliotecas conocidas de Windows, así que buscarla por nombre podría cargar una plantada
     * junto al programa o en el directorio de trabajo.
     */
    static Path systemWintrust() {
      return systemWintrust(System.getenv("SystemRoot"));
    }

    /**
     * {@code wintrust.dll} de la carpeta de Windows. La variable {@code SystemRoot} la puede
     * cambiar quien inicia el programa: solo se acepta una carpeta local con letra de unidad
     * ({@code C:\\Windows}); si no, se usa la de siempre.
     */
    static Path systemWintrust(String root) {
      boolean local = root != null && LOCAL_FOLDER.matcher(root).matches();
      return Path.of(local ? root : "C:\\Windows", "System32", "wintrust.dll");
    }

    /** Letra de unidad, dos puntos, barra y nombres sin comillas, comodines ni controles. */
    private static final Pattern LOCAL_FOLDER =
        Pattern.compile("[A-Za-z]:\\\\[^\"*?<>|:\\p{Cntrl}]*");

    private static long offset(MemoryLayout layout, String field) {
      return layout.byteOffset(MemoryLayout.PathElement.groupElement(field));
    }

    /**
     * Explica en palabras el resultado de {@code WinVerifyTrust}.
     *
     * @param result código de Windows
     * @return la explicación
     */
    static String describe(int result) {
      return switch (result) {
        case TRUST_E_NOSIGNATURE, TRUST_E_SUBJECT_FORM_UNKNOWN -> tr("no está firmada");
        case TRUST_E_BAD_DIGEST -> tr("el archivo cambió después de firmarse");
        case CERT_E_UNTRUSTEDROOT -> tr("la firma no encadena a una raíz de confianza");
        case CERT_E_REVOKED, TRUST_E_EXPLICIT_DISTRUST ->
            tr("el certificado de la firma no es de fiar");
        case CRYPT_E_SECURITY_SETTINGS -> tr("la política del equipo no la acepta");
        default ->
            tr(
                "WinVerifyTrust devolvió 0x%s",
                Integer.toHexString(result).toUpperCase(Locale.ROOT));
      };
    }
  }
}
