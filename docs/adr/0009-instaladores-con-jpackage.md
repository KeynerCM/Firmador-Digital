# 0009. Instaladores con jlink y jpackage

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto y problema

Para usar Firmador hoy hace falta compilar el repositorio y ejecutar un script. Una persona sin conocimientos técnicos debería descargar un instalador, ejecutarlo y abrir la aplicación desde un ícono, sin instalar Java. El instalador además tiene que ser verificable (ADR 0003 y amenaza T15 de `docs/seguridad.md`).

## Opciones consideradas

| Opción | A favor | En contra |
|---|---|---|
| **jpackage** (JDK) | Gratis y oficial; runtime recortado con jlink; MSI, DMG y DEB con ícono, accesos y desinstalador; sin dependencias nuevas | Necesita WiX en Windows; sin actualización automática |
| Conveyor | Instaladores de los tres sistemas desde una máquina; actualización automática | Comercial (gratis para código abierto); dependencia de un tercero |
| Launch4j + Inno Setup | Conocido | Más configuración y solo Windows |
| GraalVM native image | Arranque instantáneo | DSS, PDFBox y JavaFX usan mucha reflexión: frágil y costoso |

## Decisión

1. **jpackage**, con tres tareas de Gradle en `firmador.packaging-conventions`:
   - `jlinkRuntime` crea un Java recortado con los módulos del JDK que usa la aplicación, incluidos los que se cargan por nombre (PKCS#11 y, en Windows, MSCAPI);
   - `jpackageImage` crea la carpeta de la aplicación;
   - `jpackageInstaller` crea el instalador.
2. DSS se publica como módulos automáticos, que jlink no puede enlazar. Por eso el runtime solo lleva módulos del JDK y los JAR de la aplicación van en el *module path*, junto al ejecutable, igual que en el script de `installDist`.
3. **Dos lanzadores:** `Firmador` abre la ventana y `firmador-consola` es la línea de comandos (en Windows, con consola).
4. **Windows:** instalador `.exe` (por defecto) y `.msi`, **por usuario**, que no pide permisos de administrador. Tiene acceso en el menú Inicio y en el escritorio, permite elegir la carpeta y usa un `upgrade-uuid` fijo para que cada versión reemplace a la anterior.
5. **Versiones:** Windows solo actualiza un programa si la versión nueva es mayor, y compara los tres primeros números. Los releases usan su versión exacta. Las compilaciones de prueba de `X.Y.0-SNAPSHOT` se numeran `X.(Y-1).(1000 + n)`, donde *n* es el número de ejecución de la CI: así cada una se instala sobre la anterior sin superar al próximo release. Sus archivos se llaman `Firmador-X.Y.0-prueba.n`.
6. **CI:** el workflow `release.yml` construye en Windows (con WiX 5 fijado), macOS y Linux. En cada PR que toca el empaquetado deja los instaladores como artefactos. Con una etiqueta `vX.Y.Z` publica el release con:
   - el SHA-256 de cada archivo;
   - el SBOM CycloneDX;
   - la atestación de procedencia de GitHub.
7. **Firma Authenticode:** queda pendiente. Opciones: SignPath Foundation, un certificado OV/EV o Azure Trusted Signing. El certificado de la tarjeta de firma digital no sirve, porque es para documentos y no para código.

## Consecuencias

- ✅ Se instala y se abre desde un ícono, sin Java ni repositorio.
- ✅ Cada instalador se puede verificar con su SHA-256 y con `gh attestation verify`.
- ⚠️ Hasta firmar el instalador, Windows SmartScreen muestra una advertencia la primera vez.
- ⚠️ Pesa unos 120 MB instalado, por el Java y JavaFX incluidos.
- ⚠️ No hay actualización automática: cada versión nueva se descarga desde GitHub Releases.
- ⚠️ El middleware de la tarjeta no se incluye; lo distribuye el BCCR.
