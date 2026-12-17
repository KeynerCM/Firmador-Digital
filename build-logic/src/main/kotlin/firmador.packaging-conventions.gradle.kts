// Instaladores con jlink y jpackage (plan §10.1).
//
// 1. jlinkRuntime: Java recortado con solo los módulos del JDK que usa la aplicación.
// 2. jpackageImage: carpeta de la aplicación con dos lanzadores: "Firmador" abre la ventana (sin
//    consola) y "firmador-consola" es la línea de comandos, sin accesos directos.
// 3. jpackageInstaller: instalador del sistema actual (EXE o MSI en Windows con
//    -PinstallerType=msi, DMG en macOS y DEB en Linux).
//
// DSS se publica como módulos automáticos, que jlink no puede enlazar. Por eso el runtime solo
// lleva módulos del JDK y los JAR de la aplicación van aparte, en el module path, igual que en el
// script de installDist.

import java.nio.file.Files

plugins { application }

val isWindows = System.getProperty("os.name").lowercase().contains("win")
val isMac = System.getProperty("os.name").lowercase().contains("mac")

/** Módulos del JDK: los que piden los JAR y los que se cargan por nombre (PKCS#11, MSCAPI). */
val runtimeModules =
  listOf(
    "java.base",
    "java.compiler",
    "java.desktop",
    "java.logging",
    "java.naming",
    "java.net.http",
    "java.security.jgss",
    "java.sql",
    "java.sql.rowset",
    "java.xml",
    "jdk.charsets",
    "jdk.crypto.cryptoki",
    "jdk.jfr",
    "jdk.localedata",
    "jdk.net",
    "jdk.unsupported",
  ) + if (isWindows) listOf("jdk.crypto.mscapi") else emptyList()

val appName = "Firmador"
val vendorName = "KeynerCM"
val appDescription = "Firma y validación de PDF con la firma digital de Costa Rica"
val aboutUrl = "https://github.com/KeynerCM/Firmador-Digital"

/** Identificador fijo para que cada versión nueva reemplace a la anterior en Windows. */
val windowsUpgradeUuid = "9b1e0e35-bc9b-4aef-bbaa-092ade7852f4"

// jpackage exige una versión numérica: 0.5.0-SNAPSHOT se empaqueta como 0.5.0.
// Versiones del instalador (ver PackagingFiles.versions):
// - release (etiqueta vX.Y.Z): la versión exacta;
// - prueba (CI, con FIRMADOR_INSTALLER_BUILD): una versión única por compilación, mayor que la
//   anterior y menor que el próximo release, para que Windows actualice sin desinstalar.
val installerVersions =
  run {
    // Copias locales: la configuration cache no admite referencias al script en las lambdas.
    val projectVersion = project.version.toString()
    val mac = isMac
    providers.environmentVariable("FIRMADOR_INSTALLER_BUILD").orElse("").map { build ->
      PackagingFiles.versions(projectVersion, build, mac)
    }
  }
val packageVersion = installerVersions.map { it.internal }
val displayVersion = installerVersions.map { it.display }
val packaging = layout.buildDirectory.dir("jpackage")
val iconFile =
  layout.projectDirectory.file(
    when {
      isWindows -> "src/packaging/windows/Firmador.ico"
      isMac -> "src/packaging/macos/Firmador.icns"
      else -> "src/packaging/linux/Firmador.png"
    }
  )
// Términos y condiciones en español que el instalador muestra antes de instalar (en Windows, con
// "Acepto"). La licencia Apache original, el aviso NOTICE y los términos se copian además a la
// carpeta de la aplicación.
val licenseFile = layout.projectDirectory.file("src/packaging/TERMINOS.txt")
val legalFiles =
  listOf(
    rootProject.layout.projectDirectory.file("LICENSE"),
    rootProject.layout.projectDirectory.file("NOTICE"),
    licenseFile,
  )
// En Windows: textos del instalador en español (MsiInstallerStrings_en.wxl, en es-es) y su idioma
// (overrides.wxi). jpackage toma de aquí los archivos que reconoce por su nombre.
val windowsResources = layout.projectDirectory.dir("src/packaging/windows")
val applicationMainClass = the<JavaApplication>().mainClass

val toolchainHome =
  the<JavaToolchainService>()
    .launcherFor { languageVersion = the<JavaPluginExtension>().toolchain.languageVersion }
    .map { it.metadata.installationPath }

fun tool(name: String): Provider<String> =
  toolchainHome.map { it.file("bin/$name${if (isWindows) ".exe" else ""}").asFile.absolutePath }

val jlinkRuntime =
  tasks.register<Exec>("jlinkRuntime") {
    group = "distribution"
    description = "Crea el runtime de Java recortado para el instalador."
    val output = packaging.map { it.dir("runtime") }
    val modules = runtimeModules.joinToString(",")
    inputs.property("modules", modules)
    outputs.dir(output)
    executable(tool("jlink").get())
    argumentProviders.add(
      CommandLineArgumentProvider {
        listOf(
          "--add-modules",
          modules,
          "--strip-debug",
          "--no-header-files",
          "--no-man-pages",
          "--include-locales=es,en",
          "--output",
          output.get().asFile.absolutePath,
        )
      }
    )
    doFirst { PackagingFiles.deleteOutput(output.get().asFile) }
  }

// Lo que se agrega con --app-content. En macOS, codesign rechaza archivos sueltos en Contents/:
// ahí van dentro de una carpeta Resources, que jpackage une con Contents/Resources.
val jpackageLegal =
  tasks.register<Sync>("jpackageLegal") {
    description = "Reúne la licencia, el aviso y los términos para la carpeta de la aplicación."
    from(legalFiles)
    into(packaging.map { it.dir(if (isMac) "legal/Resources" else "legal/files") })
  }
val appContent: Provider<String> =
  packaging.map { directory ->
    if (isMac) {
      directory.dir("legal/Resources").asFile.absolutePath
    } else {
      legalFiles.joinToString(",") { directory.file("legal/files/${it.asFile.name}").asFile.absolutePath }
    }
  }

// Con -PjpackageVerbose, jpackage muestra la salida de WiX y de las demás herramientas.
val jpackageVerbose = providers.gradleProperty("jpackageVerbose").map { it != "false" }.orElse(false)

val jpackageInput =
  tasks.register<Sync>("jpackageInput") {
    description = "Reúne los JAR de la aplicación para jpackage."
    from(tasks.named("jar"))
    from(configurations.named("runtimeClasspath"))
    into(packaging.map { it.dir("input") })
  }

val jpackageImage =
  tasks.register<Exec>("jpackageImage") {
    group = "distribution"
    description = "Crea la carpeta de la aplicación con su ejecutable (sin instalador)."
    dependsOn(jlinkRuntime, jpackageInput, jpackageLegal)
    val runtime = packaging.map { it.dir("runtime") }
    val input = packaging.map { it.dir("input") }
    val output = packaging.map { it.dir("image") }
    val consoleLauncher = packaging.map { it.file("firmador-consola.properties") }
    val mainJar = tasks.named<Jar>("jar").flatMap { it.archiveFileName }
    val mainClass = applicationMainClass
    val version = packageVersion
    val icon = iconFile
    val name = appName
    val vendor = vendorName
    val summary = appDescription
    val mac = isMac
    val legal = appContent
    val verbose = jpackageVerbose
    inputs.dir(runtime)
    inputs.dir(input)
    inputs.file(iconFile)
    inputs.property("version", packageVersion)
    inputs.files(legalFiles)
    outputs.dir(output)
    executable(tool("jpackage").get())
    argumentProviders.add(
      CommandLineArgumentProvider {
        listOf(
          "--type",
          "app-image",
          "--name",
          name,
          "--app-version",
          version.get(),
          "--vendor",
          vendor,
          "--description",
          summary,
          "--copyright",
          "Copyright 2026 KeynerCM. Licencia Apache 2.0.",
          "--icon",
          icon.asFile.absolutePath,
          "--input",
          input.get().asFile.absolutePath,
          "--main-jar",
          mainJar.get(),
          "--main-class",
          mainClass.get(),
          "--runtime-image",
          runtime.get().asFile.absolutePath,
          // Los JAR van en el module path; el lanzador los resuelve desde su propia carpeta.
          "--java-options",
          "--module-path=\$APPDIR",
          "--java-options",
          "--add-modules=ALL-MODULE-PATH,jdk.net,java.naming",
          "--java-options",
          "--enable-native-access=javafx.graphics,io.github.keynercm.firmador.adapter.token",
          "--add-launcher",
          "firmador-consola=${consoleLauncher.get().asFile.absolutePath}",
          "--app-content",
          legal.get(),
          "--dest",
          output.get().asFile.absolutePath,
        ) +
          (if (mac) listOf("--mac-package-identifier", "io.github.keynercm.firmador")
          else emptyList()) +
          if (verbose.get()) listOf("--verbose") else emptyList()
      }
    )
    doFirst {
      PackagingFiles.deleteOutput(output.get().asFile)
      consoleLauncher
        .get()
        .asFile
        .writeText(
          // La línea de comandos no lleva accesos directos: desde el menú Inicio o el escritorio
          // se abre solo la ventana, sin consola.
          "win-console=true\nwin-shortcut=false\nwin-menu=false\nlinux-shortcut=false\n" +
            "description=Firmador Digital (linea de comandos)\n",
          Charsets.UTF_8,
        )
    }
  }

val jpackageInstaller =
  tasks.register<Exec>("jpackageInstaller") {
    group = "distribution"
    description =
      "Crea el instalador del sistema actual (EXE o MSI, DMG o DEB). En Windows necesita WiX."
    // Se construye desde los JAR y el runtime, no desde la carpeta de jpackageImage: con
    // --app-image, jpackage pierde la configuración de cada lanzador y crea accesos directos
    // también para firmador-consola. jpackageImage deja escrito el archivo de ese lanzador.
    dependsOn(jpackageImage, jpackageLegal)
    val runtime = packaging.map { it.dir("runtime") }
    val input = packaging.map { it.dir("input") }
    val consoleLauncher = packaging.map { it.file("firmador-consola.properties") }
    val mainJar = tasks.named<Jar>("jar").flatMap { it.archiveFileName }
    val mainClass = applicationMainClass
    val icon = iconFile
    // Tipo de instalador: en Windows "exe" (por defecto) o "msi"; cada uno en su carpeta.
    val type =
      providers
        .gradleProperty("installerType")
        .orElse(
          when {
            isWindows -> "exe"
            isMac -> "dmg"
            else -> "deb"
          }
        )
    val output = packaging.zip(type) { directory, kind -> directory.dir("installer/$kind") }
    val version = packageVersion
    val name = appName
    val vendor = vendorName
    val summary = appDescription
    val license = licenseFile
    val legal = appContent
    val verbose = jpackageVerbose
    val resources = windowsResources
    val url = aboutUrl
    val upgradeUuid = windowsUpgradeUuid
    val windows = isWindows
    val mac = isMac
    inputs.dir(runtime)
    inputs.dir(input)
    inputs.file(consoleLauncher)
    inputs.file(iconFile)
    inputs.files(legalFiles)
    if (isWindows) {
      inputs.dir(windowsResources)
    }
    inputs.property("type", type)
    // La versión cambia con cada compilación de prueba: sin declararla, Gradle podría reutilizar un
    // instalador anterior con otra versión.
    inputs.property("version", packageVersion)
    inputs.property("displayVersion", displayVersion)
    outputs.dir(output)
    executable(tool("jpackage").get())
    argumentProviders.add(
      CommandLineArgumentProvider {
        val common =
          listOf(
            "--type",
            type.get(),
            "--name",
            name,
            "--app-version",
            version.get(),
            "--vendor",
            vendor,
            "--description",
            summary,
            "--copyright",
            "Copyright 2026 KeynerCM. Licencia Apache 2.0.",
            "--icon",
            icon.asFile.absolutePath,
            "--input",
            input.get().asFile.absolutePath,
            "--main-jar",
            mainJar.get(),
            "--main-class",
            mainClass.get(),
            "--runtime-image",
            runtime.get().asFile.absolutePath,
            "--java-options",
            "--module-path=\$APPDIR",
            "--java-options",
            "--add-modules=ALL-MODULE-PATH,jdk.net,java.naming",
            "--java-options",
            "--enable-native-access=javafx.graphics,io.github.keynercm.firmador.adapter.token",
            "--add-launcher",
            "firmador-consola=${consoleLauncher.get().asFile.absolutePath}",
            "--app-content",
            legal.get(),
            "--license-file",
            license.asFile.absolutePath,
            "--about-url",
            url,
            "--dest",
            output.get().asFile.absolutePath,
          )
        val platform =
          when {
            windows ->
              listOf(
                // Instalación por usuario: no pide permisos de administrador.
                "--win-per-user-install",
                "--win-dir-chooser",
                "--win-menu",
                "--win-menu-group",
                "Firmador Digital",
                "--win-shortcut",
                "--win-shortcut-prompt",
                "--win-upgrade-uuid",
                upgradeUuid,
                "--resource-dir",
                resources.asFile.absolutePath,
              )
            mac ->
              listOf(
                "--mac-package-name",
                "Firmador Digital",
                "--mac-package-identifier",
                "io.github.keynercm.firmador",
              )
            else ->
              listOf(
                "--linux-package-name",
                "firmador-digital",
                "--linux-shortcut",
                "--linux-menu-group",
                "Office",
                "--linux-app-category",
                "office",
              )
          }
        common + platform + if (verbose.get()) listOf("--verbose") else emptyList()
      }
    )
    doFirst { PackagingFiles.deleteOutput(output.get().asFile) }
    val real = displayVersion
    doLast {
      val internal = version.get()
      if (internal != real.get()) {
        output.get().asFile.listFiles()?.forEach { file ->
          // Files.move falla con un mensaje si el antivirus retiene el archivo; renameTo solo
          // devolvía false y dejaba el instalador con el nombre interno.
          Files.move(
            file.toPath(),
            file.toPath().resolveSibling(file.name.replace(internal, real.get())),
          )
        }
      }
    }
  }
