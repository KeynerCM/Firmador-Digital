package io.github.keynercm.firmador.app;

import static io.github.keynercm.firmador.app.Texts.tr;

import io.github.keynercm.firmador.adapter.infra.StampTemplateJson;
import io.github.keynercm.firmador.domain.PdfDocument;
import io.github.keynercm.firmador.domain.StampElement;
import io.github.keynercm.firmador.domain.StampTemplate;
import io.github.keynercm.firmador.ui.DocumentFiles;
import io.github.keynercm.firmador.ui.Settings;
import io.github.keynercm.firmador.ui.TemplateCatalog;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** Implementaciones de los puertos de la interfaz sobre el sistema de archivos. */
final class DesktopAdapters {

  private DesktopAdapters() {}

  /**
   * Carpeta de datos del usuario según el sistema: %APPDATA% en Windows, Application Support en
   * macOS y $XDG_CONFIG_HOME (o ~/.config) en Linux.
   */
  static Path dataFolder() {
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    String home = System.getProperty("user.home");
    if (os.contains("win") && System.getenv("APPDATA") != null) {
      return Path.of(System.getenv("APPDATA"), "Firmador Digital");
    }
    if (os.contains("mac")) {
      return Path.of(home, "Library", "Application Support", "Firmador Digital");
    }
    String config = System.getenv("XDG_CONFIG_HOME");
    Path base = config == null || config.isBlank() ? Path.of(home, ".config") : Path.of(config);
    return base.resolve("firmador-digital");
  }

  /**
   * Lee y guarda documentos sin reemplazar nunca un archivo existente. El nombre y la carpeta del
   * firmado salen de los ajustes vigentes.
   */
  static final class DiskDocuments implements DocumentFiles {

    private final Supplier<Settings> settings;

    /**
     * Crea el acceso a disco.
     *
     * @param settings ajustes vigentes, que se leen en cada firma
     */
    DiskDocuments(Supplier<Settings> settings) {
      this.settings = settings;
    }

    @Override
    public PdfDocument read(Path path) throws IOException {
      return InputFiles.readPdf(path);
    }

    /** Lee por partes: revisar el historial no carga en memoria cada documento firmado. */
    @Override
    public String sha256(Path path) throws IOException {
      MessageDigest digest;
      try {
        digest = MessageDigest.getInstance("SHA-256");
      } catch (NoSuchAlgorithmException e) {
        throw new IllegalStateException("SHA-256", e);
      }
      // Solo archivos comunes: una tubería (FIFO) o un dispositivo bloquearía la lectura para
      // siempre.
      if (!Files.isRegularFile(path)) {
        throw new NoSuchFileException(path.toString(), null, tr("No es un archivo"));
      }
      try (InputStream in = Files.newInputStream(path)) {
        byte[] buffer = new byte[64 * 1024];
        for (int read = in.read(buffer); read > 0; read = in.read(buffer)) {
          digest.update(buffer, 0, read);
        }
      }
      return HexFormat.of().formatHex(digest.digest());
    }

    /**
     * Ruta del firmado según los ajustes: en la carpeta elegida, o junto al original si no hay una
     * o ya no existe (por ejemplo, una memoria USB desconectada).
     */
    @Override
    public Path signedPathFor(Path original) {
      Path absolute = original.toAbsolutePath();
      // Una raíz («C:\\») no tiene carpeta: se usa ella misma.
      Path beside = Objects.requireNonNullElse(absolute.getParent(), absolute);
      Path folder = settings.get().outputFolder().filter(Files::isDirectory).orElse(beside);
      return signedPathIn(folder, original);
    }

    @Override
    public Path signedPathIn(Path folder, Path original) {
      String suffix = settings.get().signedSuffix();
      return OutputFiles.freePath(folder.resolve(OutputFiles.baseName(original) + suffix + ".pdf"));
    }

    @Override
    public void writeChosen(Path path, PdfDocument document) throws IOException {
      OutputFiles.writeAtomically(path, document.content(), true);
    }

    @Override
    public Path extendedPathFor(Path original) {
      return OutputFiles.freePath(OutputFiles.withSuffix(original, OutputFiles.LONG_TERM_SUFFIX));
    }

    @Override
    public void writeReport(Path path, byte[] content) throws IOException {
      OutputFiles.writeAtomically(path, content, true);
    }

    @Override
    public void writeNew(Path path, PdfDocument document) throws IOException {
      OutputFiles.writeAtomically(path, document.content(), false);
    }
  }

  /** Letra o dígito ASCII en minúscula para un carácter, o 0 si no tiene equivalente. */
  static char asciiLetter(char character) {
    if ((character >= 'a' && character <= 'z') || (character >= '0' && character <= '9')) {
      return character;
    }
    if (character >= 'A' && character <= 'Z') {
      return (char) (character - 'A' + 'a');
    }
    int index = ACCENTED.indexOf(character);
    return index < 0 ? 0 : PLAIN.charAt(index);
  }

  private static final String ACCENTED = "áéíóúüñÁÉÍÓÚÜÑàèìòùÀÈÌÒÙçÇ";
  private static final String PLAIN = "aeiouunaeiouunaeiouaeioucc";

  /**
   * Plantillas: la incluida, las del usuario (un JSON por plantilla en su carpeta de datos) y las
   * de archivos JSON.
   */
  static final class Templates implements TemplateCatalog {

    /** Plantillas guardadas que se leen como máximo. */
    static final int MAX_SAVED = 200;

    /** Archivos que se intentan leer como máximo, contando los dañados. */
    static final int MAX_FILES_READ = 4 * MAX_SAVED;

    /** Largo máximo del nombre de una plantilla. */
    static final int MAX_NAME_LENGTH = 80;

    private final Path folder;

    /**
     * Crea el catálogo.
     *
     * @param folder carpeta de las plantillas del usuario; se crea al guardar la primera
     */
    Templates(Path folder) {
      this.folder = folder;
    }

    /** Subcarpeta «plantillas» de la carpeta de datos del usuario. */
    static Path defaultFolder() {
      return dataFolder().resolve("plantillas");
    }

    @Override
    public List<StampTemplate> saved() throws IOException {
      if (!Files.isDirectory(folder)) {
        return List.of();
      }
      List<StampTemplate> templates = new ArrayList<>();
      try (Stream<Path> files = Files.list(folder)) {
        int attempts = 0;
        for (Path file :
            files
                .filter(path -> String.valueOf(path.getFileName()).endsWith(".json"))
                .sorted()
                .toList()) {
          // El máximo cuenta plantillas legibles; los archivos dañados no esconden las buenas.
          if (templates.size() >= MAX_SAVED || ++attempts > MAX_FILES_READ) {
            break;
          }
          try {
            templates.add(load(file));
          } catch (IOException | RuntimeException e) {
            // Una plantilla dañada no impide usar las demás.
          }
        }
      }
      templates.sort(Comparator.comparing(template -> template.name().toLowerCase(Locale.ROOT)));
      return List.copyOf(templates);
    }

    /**
     * Guarda la plantilla en su archivo y borra otros archivos con el mismo nombre de plantilla,
     * por ejemplo los de antes de que el archivo llevara el resumen del nombre.
     */
    @Override
    public void save(StampTemplate template) throws IOException {
      store(template, Optional.empty());
    }

    /** Renombrar no suma una plantilla: con 200 guardadas también se puede. */
    @Override
    public void replace(String previousName, StampTemplate template) throws IOException {
      store(template, Optional.of(previousName));
    }

    /**
     * Solo cuentan para el máximo las plantillas que se pueden leer: un archivo dañado no ocupa
     * lugar.
     */
    private void store(StampTemplate template, Optional<String> previousName) throws IOException {
      Files.createDirectories(folder);
      Path target = fileFor(template.name());
      Map<String, List<Path>> byName = filesByName();
      boolean replacesOne =
          byName.containsKey(template.name())
              || previousName.filter(byName::containsKey).isPresent();
      if (!replacesOne && byName.size() >= MAX_SAVED) {
        throw new IOException(
            tr("Ya tiene %d plantillas guardadas; borre alguna antes de guardar otra.", MAX_SAVED));
      }
      OutputFiles.writeAtomically(target, StampTemplateJson.write(template), true);
      List<Path> obsolete = new ArrayList<>(byName.getOrDefault(template.name(), List.of()));
      previousName
          .filter(previous -> !previous.equals(template.name()))
          .ifPresent(previous -> obsolete.addAll(byName.getOrDefault(previous, List.of())));
      for (Path other : obsolete) {
        if (!other.equals(target)) {
          Files.deleteIfExists(other);
        }
      }
    }

    /** Borra los archivos que guardan una plantilla con exactamente ese nombre, y ningún otro. */
    @Override
    public void delete(String name) throws IOException {
      for (Path file : filesNamed(name)) {
        Files.deleteIfExists(file);
      }
    }

    private List<Path> jsonFiles() throws IOException {
      if (!Files.isDirectory(folder)) {
        return List.of();
      }
      try (Stream<Path> files = Files.list(folder)) {
        return files.filter(path -> String.valueOf(path.getFileName()).endsWith(".json")).toList();
      }
    }

    /** Archivos cuya plantilla se llama exactamente así; los dañados no se tocan. */
    private List<Path> filesNamed(String name) throws IOException {
      return filesByName().getOrDefault(name, List.of());
    }

    /** Archivos de cada plantilla legible, por su nombre exacto; los dañados se dejan fuera. */
    private Map<String, List<Path>> filesByName() throws IOException {
      Map<String, List<Path>> found = new HashMap<>();
      for (Path file : jsonFiles()) {
        try {
          found.computeIfAbsent(load(file).name(), name -> new ArrayList<>()).add(file);
        } catch (IOException | RuntimeException e) {
          // Un archivo dañado no es de ninguna plantilla: se deja como está.
        }
      }
      return found;
    }

    @Override
    public void export(StampTemplate template, Path path) throws IOException {
      OutputFiles.writeAtomically(path, StampTemplateJson.write(template), true);
    }

    @Override
    public byte[] readImage(Path path) throws IOException {
      return InputFiles.read(
          path, StampElement.Image.MAX_BYTES, tr("La imagen supera el tamaño máximo de 2 MiB"));
    }

    /**
     * Archivo de una plantilla: su nombre en minúsculas, sin tildes ni símbolos, y el inicio del
     * SHA-256 del nombre exacto. Así dos nombres que solo difieren en mayúsculas, tildes o símbolos
     * («Acta» y «ACTA») no comparten archivo, y ningún nombre choca con los reservados de Windows
     * («CON», «NUL»).
     */
    Path fileFor(String name) {
      StringBuilder slug = new StringBuilder();
      for (int index = 0; index < name.length(); index++) {
        char ascii = asciiLetter(name.charAt(index));
        if (ascii != 0) {
          slug.append(ascii);
        } else if (!slug.isEmpty() && slug.charAt(slug.length() - 1) != '-') {
          slug.append('-');
        }
      }
      while (!slug.isEmpty() && slug.charAt(slug.length() - 1) == '-') {
        slug.setLength(slug.length() - 1);
      }
      String base = slug.isEmpty() ? "plantilla" : slug.substring(0, Math.min(60, slug.length()));
      return folder.resolve(base + "-" + nameDigest(name) + ".json");
    }

    private static String nameDigest(String name) {
      try {
        byte[] digest =
            MessageDigest.getInstance("SHA-256").digest(name.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest, 0, 4);
      } catch (NoSuchAlgorithmException e) {
        throw new IllegalStateException("SHA-256", e);
      }
    }

    /** Archivo con el nombre de la última plantilla elegida para firmar. */
    Path lastUsedFile() {
      return folder.resolve("en-uso.txt");
    }

    @Override
    public Optional<String> lastUsed() throws IOException {
      Path file = lastUsedFile();
      if (!Files.isRegularFile(file)) {
        return Optional.empty();
      }
      String name;
      try {
        name = new String(InputFiles.read(file, 1024, ""), StandardCharsets.UTF_8).strip();
      } catch (IOException e) {
        return Optional.empty();
      }
      boolean usable =
          !name.isEmpty()
              && name.length() <= MAX_NAME_LENGTH
              && name.chars().noneMatch(Character::isISOControl);
      return usable ? Optional.of(name) : Optional.empty();
    }

    @Override
    public void rememberLastUsed(String name) throws IOException {
      Files.createDirectories(folder);
      OutputFiles.writeAtomically(
          lastUsedFile(), name.strip().getBytes(StandardCharsets.UTF_8), true);
    }

    @Override
    public StampTemplate defaultTemplate() {
      return StampTemplateJson.defaultTemplate();
    }

    @Override
    public StampTemplate load(Path path) throws IOException {
      return StampTemplateJson.read(
          InputFiles.read(
              path,
              StampTemplateJson.MAX_BYTES,
              tr("La plantilla supera el tamaño máximo de 8 MiB")));
    }
  }
}
