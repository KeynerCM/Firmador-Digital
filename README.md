# Firmador Digital

[![CI](https://github.com/KeynerCM/Firmador-Digital/actions/workflows/ci.yml/badge.svg?branch=dev)](https://github.com/KeynerCM/Firmador-Digital/actions/workflows/ci.yml)
[![CodeQL](https://github.com/KeynerCM/Firmador-Digital/actions/workflows/codeql.yml/badge.svg?branch=dev)](https://github.com/KeynerCM/Firmador-Digital/actions/workflows/codeql.yml)
[![Licencia: Apache 2.0](https://img.shields.io/badge/licencia-Apache%202.0-blue.svg)](LICENSE)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/KeynerCM/Firmador-Digital/badge)](https://scorecard.dev/viewer/?uri=github.com/KeynerCM/Firmador-Digital)

Aplicación de escritorio para **firmar documentos PDF con la firma digital de Costa Rica** (tarjeta y lector), con un sello visual personalizable, sin suscripción y sin enviar documentos a ningún servidor.

> **Estado:** en desarrollo, fase 6 (endurecimiento y versión 1.0: instaladores, firma de los instaladores, fuzzing, español e inglés, guía de usuario y correcciones de dos auditorías de seguridad). La firma con sello visible funciona desde la interfaz gráfica y la línea de comandos, y está validada en GAUDI. Ver la [hoja de ruta](#hoja-de-ruta).

## Objetivos

- Firmas **PAdES Baseline LTA** (ETSI EN 319 142-1): sello de tiempo de la TSA SINPE, datos de validación a largo plazo (LTV) y sello de tiempo de documento, para que el validador **GAUDI** del BCCR las acepte con garantía de validez en el tiempo.
- **Sello visual** fácil de diseñar: plantillas por cargo con logo, firma manuscrita escaneada, nombre y cargo, colocado arrastrando sobre la página.
- **Validador detallado** con informe en PDF o JSON: firmante, hora certificada, nivel, revocación, integridad y cambios posteriores, como el de GAUDI.
- **Ampliar a largo plazo** firmas que no lo tienen (por ejemplo, firmas de Adobe sin sello de tiempo), sin volver a firmar.
- **Firma por lotes**: muchos PDF con el mismo sello, en la misma posición relativa.
- **Privacidad**: los documentos nunca salen del equipo. Solo se envían hashes a la TSA y consultas de revocación (OCSP/CRL).
- Más adelante: **editor de PDF** (páginas, anotaciones, formularios, redacción).

## Tecnología

| Pieza | Elección |
|---|---|
| Lenguaje | Java 25 (LTS) |
| Interfaz | JavaFX 25 (LTS), patrón MVVM |
| Firma y validación | [EU DSS](https://github.com/esig/dss) (Comisión Europea) |
| PDF | [Apache PDFBox](https://pdfbox.apache.org/) |
| Build | Gradle 9 (Kotlin DSL) con dependencias bloqueadas y verificadas por SHA-256 |

Los motivos de cada elección están en [docs/adr](docs/adr).

## Arquitectura

Arquitectura hexagonal (puertos y adaptadores). El dominio no depende de ninguna librería externa y las reglas se verifican en cada build con ArchUnit.

```mermaid
flowchart TB
  app[firmador-app<br/>raíz de composición] --> ui[firmador-ui<br/>JavaFX MVVM]
  app --> adapters
  ui --> application[firmador-application<br/>casos de uso]
  application --> domain[firmador-domain<br/>modelo y puertos]
  subgraph adapters [adaptadores]
    dss[adapter-dss<br/>PAdES] & token[adapter-token<br/>tarjeta] & pdfbox[adapter-pdfbox<br/>PDF] & infra[adapter-infra<br/>config]
  end
  dss & token & pdfbox & infra --> domain
```

## Instalar

La [guía de usuario](docs/guia/README.md) explica, con capturas, cómo instalar, firmar, diseñar el sello, validar y resolver los problemas más comunes.

En [Releases](https://github.com/KeynerCM/Firmador-Digital/releases) está el instalador de cada sistema. No hace falta instalar Java: va incluido.

- **Windows:** `Firmador-X.Y.Z.exe` (o `Firmador-X.Y.Z.msi`, para quien prefiera MSI). Se instala para el usuario actual, sin permisos de administrador, y crea los accesos **Firmador** en el menú Inicio y en el escritorio. Antes de instalar muestra los [términos y condiciones](firmador-app/src/packaging/TERMINOS.txt), en español. Mientras el instalador no esté firmado, SmartScreen muestra una advertencia: elija "Más información" y "Ejecutar de todas formas".
- **macOS:** `Firmador-X.Y.Z.dmg`.
- **Linux:** `firmador-digital_X.Y.Z_amd64.deb`.

Para la línea de comandos, el instalador también trae `firmador-consola`. Hace falta el middleware de la tarjeta, que distribuye el BCCR.

Cada archivo del release tiene su SHA-256 y una atestación de procedencia, que también viene como `firmador-vX.Y.Z.intoto.jsonl` para verificarla sin consultar a GitHub:

```bash
gh attestation verify Firmador-X.Y.Z.msi --repo KeynerCM/Firmador-Digital
gh attestation verify Firmador-X.Y.Z.msi --repo KeynerCM/Firmador-Digital --bundle firmador-vX.Y.Z.intoto.jsonl
```

## Compilar

Requisitos: JDK 25. Gradle no hace falta instalarlo, porque el wrapper descarga la versión exacta y verifica su suma SHA-256.

```bash
./gradlew build          # compila, analiza, prueba y verifica cobertura
./gradlew spotlessApply  # formatea el código (google-java-format)
./gradlew cyclonedxBom   # genera el SBOM en build/reports/cyclonedx
./gradlew :firmador-app:jpackageImage      # carpeta con Firmador.exe y Java incluido
./gradlew :firmador-app:jpackageInstaller  # instalador del sistema actual (en Windows requiere WiX)
```

## Uso

### Interfaz gráfica

```powershell
./gradlew :firmador-app:installDist
& ".\firmador-app\build\install\firmador\bin\firmador.bat"
```

Sin argumentos se abre la ventana, con estas secciones:

- **Firmar:** arrastre un PDF, lea la tarjeta, arrastre el sello a donde quiera (se alinea con los márgenes y el centro de la hoja; con Alt queda libre) o use las posiciones rápidas, y pulse **Firmar documento**. Al terminar, **Validar firma** abre el documento firmado en Validar. Debajo de la zona para soltar aparecen los últimos documentos firmados.
- **Lote:** arrastre varios PDF, elija la esquina y la página del sello y fírmelos todos. Cada fila muestra si se firmó o por qué no; el lote se detiene si la tarjeta falla, para no bloquear el PIN.
- **Plantillas:** cree y edite sus sellos visualmente: textos con `{nombre}`, `{cedula}`, `{cargo}` y las demás variables, el logo o la firma escaneada y líneas de color. Se guardan en su equipo, se eligen desde el menú **Plantilla ▾** de Firmar y Lote (la última elegida se recuerda) y se pueden exportar para compartirlas.
- **Validar:** muestra cada firma con su detalle y permite exportar el informe en PDF o JSON. Si alguna firma no tiene validez a largo plazo, ofrece **ampliarla** y guarda una copia `-lta`.
- **Historial:** cada firma hecha con el programa, con su fecha, ruta y SHA-256 (nunca el documento), y si el archivo sigue igual, cambió o ya no está. Desde ahí se valida o se abre la carpeta. Se puede borrar y desactivar.
- **Ajustes:** dónde se guardan los firmados (junto al original o en una carpeta fija), el sufijo del nombre, la librería PKCS#11 de la tarjeta (necesaria para firmar desde la ventana en Linux y macOS), la TSA, el tema claro u oscuro y el idioma (español o inglés; por defecto, el del sistema). La línea de comandos no los usa: tiene sus propias opciones y habla el idioma del sistema.

El diseño está documentado en [docs/diseno-ux.md](docs/diseno-ux.md).

### Línea de comandos

Requisitos: lector de tarjetas con el middleware de la tarjeta instalado y conexión a internet (TSA SINPE y OCSP/CRL).

```powershell
./gradlew :firmador-app:installDist
$firmador = ".\firmador-app\build\install\firmador\bin\firmador.bat"

& $firmador certificados                                   # certificados de firma vigentes
& $firmador firmar documento.pdf --motivo "Aprobación" --lugar "Limón"
& $firmador validar documento-firmado.pdf --informe informe.pdf   # o informe.json
& $firmador ampliar firmado-sin-sello-de-tiempo.pdf                # crea …-lta.pdf
& $firmador lote .\carpeta otro.pdf --sello predeterminado --posicion ABAJO_DERECHA --pagina ultima

# Sello visible (medidas en puntos desde la esquina superior izquierda de la página)
& $firmador sello ejemplo mi-sello.json                     # plantilla editable
& $firmador sello vista-previa mi-sello.json vista.png      # ver el diseño sin la tarjeta
& $firmador firmar documento.pdf --sello mi-sello.json --x 330 --y 650 --cargo "Presidencia"
```

- En Windows se usa el almacén de certificados del sistema y el PIN lo pide el middleware de la tarjeta, así que la aplicación nunca lo ve.
- En Linux y macOS, o para forzar PKCS#11, use `--pkcs11 <ruta absoluta de la librería>`. Por ejemplo, `C:\Program Files\Smart Card Middleware\bin\idoPKCS.dll` en tarjetas IDEMIA; ahí el PIN se pide en la terminal sin mostrarlo y se borra de la memoria apenas la tarjeta lo usa. En Windows la librería debe tener una firma de código válida; si no, no se carga.
- El formato de las plantillas está en [docs/formato-plantilla-sello.md](docs/formato-plantilla-sello.md).
- `firmar` solo guarda el documento si la firma nueva valida como **PAdES-BASELINE-LTA** (ADR 0003). Nunca sobrescribe un archivo existente salvo con `--sobrescribir`.
- `ampliar` no usa la tarjeta: agrega sellos de tiempo y datos de validación, y solo guarda el resultado si todas las firmas quedan válidas a largo plazo. `lote` nunca reemplaza archivos (ADR 0008).

## Calidad y seguridad

Cada build ejecuta:

- **Compilador estricto:** `javac -Xlint:all -Werror` y [Error Prone](https://errorprone.info/).
- **Análisis estático:** [SpotBugs](https://spotbugs.github.io/) con [Find Security Bugs](https://find-sec-bugs.github.io/).
- **Formato:** Spotless con google-java-format.
- **Pruebas:** JUnit, con cobertura mínima del 80 % en el núcleo (JaCoCo) y reglas de arquitectura (ArchUnit).
- **Dependencias:** versiones bloqueadas y verificación de sumas SHA-256 de cada artefacto.

- **Firma LTA sin red:** una PKI de prueba en memoria (raíz, TSA y CRL) prueba la firma PAdES-BASELINE-LTA completa y la falla segura.
- **Fuzzing:** [Jazzer](https://github.com/CodeIntelligenceTesting/jazzer) prueba con entradas generadas la lectura y el dibujo de PDF, la validación de firmas, las plantillas, el historial y los ajustes. Las semillas y los hallazgos corren en cada compilación, y la búsqueda de entradas nuevas dos veces por semana ([docs/fuzzing.md](docs/fuzzing.md)).
- **Ataques a firmas PDF:** un corpus reproduce los ataques de [pdf-insecurity.org](https://pdf-insecurity.org) (USF, ISA, SWA, *shadow* y EAA) y comprueba que Validar no muestre ninguno como una firma válida sin advertencia ([docs/ataques-pdf.md](docs/ataques-pdf.md)).
- **Documentos grandes:** un expediente de 500 páginas y un escaneado de 94 MiB se firman en LTA, se validan y se cofirman en las pruebas, con el heap de un equipo de 4 GB ([docs/documentos-grandes.md](docs/documentos-grandes.md)).

En GitHub además corren CodeQL, revisión de dependencias en cada PR, una prueba de PKCS#11 contra un token SoftHSM, Dependabot y OpenSSF Scorecard. El modelo de amenazas está en [docs/seguridad.md](docs/seguridad.md).

Para reportar una vulnerabilidad lee [SECURITY.md](SECURITY.md).

### Política de firma de código (Code signing policy)

Free code signing provided by [SignPath.io](https://about.signpath.io), certificate by [SignPath Foundation](https://signpath.org) (solicitud en trámite). Los instaladores de Windows se firman solo en los releases, compilados en GitHub Actions y con aprobación manual de cada firma. Roles, privacidad y cómo verificar un instalador: [docs/politica-firma-de-codigo.md](docs/politica-firma-de-codigo.md).

## Hoja de ruta

| Fase | Entregable |
|---|---|
| 0 | Fundaciones: estructura, build, calidad, CI y documentación ✅ (`v0.1.0`) |
| 1 | Motor de firma por línea de comandos validado en GAUDI ✅ (`v0.2.0`) |
| 2 | Núcleo hexagonal con PKI de prueba ✅ |
| 3 | Sello visual con plantillas ✅ (`v0.3.0`) |
| 4 | Interfaz JavaFX ✅ (`v0.4.0`) |
| 5 | Validador detallado, ampliación a LTA y firmado por lotes ✅ (`v0.5.0`) |
| 6 | Endurecimiento y versión 1.0 ← **actual** (`v0.6.0`) |
| 7 | Editor de PDF |

## Contribuir

El flujo de ramas (`main` ← `dev` ← `feat/*`), las convenciones de commits y la definición de terminado están en [CONTRIBUTING.md](CONTRIBUTING.md).

## Licencia

Distribuido bajo la [Licencia Apache 2.0](LICENSE). Ver también [NOTICE](NOTICE).
