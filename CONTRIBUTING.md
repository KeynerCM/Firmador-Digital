# Guía de contribución

Gracias por tu interés en Firmador Digital. Esta guía describe cómo se trabaja en el repositorio.

## Modelo de ramas

```mermaid
gitGraph
  commit id: "v0.1.0" tag: "v0.1.0"
  branch dev
  checkout dev
  branch feat/sello-visual
  checkout feat/sello-visual
  commit id: "feat: ..."
  checkout dev
  merge feat/sello-visual
  branch fix/pin-dialog
  checkout fix/pin-dialog
  commit id: "fix: ..."
  checkout dev
  merge fix/pin-dialog
  checkout main
  merge dev tag: "v0.2.0"
```

| Rama | Propósito | Nace de | Se integra en |
|---|---|---|---|
| `main` | Versiones publicadas. Cada merge corresponde a un release etiquetado `vX.Y.Z`. | — | — |
| `dev` | Integración continua del trabajo terminado. | `main` | `main` (PR de release) |
| `feat/<tema>` | Nueva funcionalidad. | `dev` | `dev` |
| `fix/<tema>` | Corrección de un defecto que aún no está publicado. | `dev` | `dev` |
| `docs/<tema>`, `chore/<tema>`, `ci/<tema>`, `refactor/<tema>`, `test/<tema>` | Documentación, mantenimiento, CI, refactor y pruebas. | `dev` | `dev` |
| `hotfix/<tema>` | Corrección urgente de una versión publicada. | `main` | `main` y luego `dev` |

Reglas:

- Nadie hace push directo a `main` ni a `dev`: todo entra por pull request con la CI en verde.
- Las ramas de trabajo son cortas y se borran al integrarse.
- Los nombres de rama van en minúsculas y con guiones: `feat/editor-de-plantillas`.

## Commits

Se usa [Conventional Commits](https://www.conventionalcommits.org/es/v1.0.0/), con un commit por cambio lógico:

```
<tipo>(<ámbito opcional>): <resumen en imperativo>

<cuerpo: qué cambia y por qué>
```

- **Tipos:** `feat`, `fix`, `docs`, `test`, `refactor`, `perf`, `build`, `ci`, `chore`, `security`.
- **Ámbitos sugeridos:** `domain`, `application`, `dss`, `token`, `pdfbox`, `infra`, `ui`, `app`, `arch`.
- Los mensajes de commit y el código van en inglés; la documentación, en español.
- Se recomienda firmar los commits (`git config commit.gpgsign true` con una llave SSH o GPG registrada en GitHub).

## Antes de abrir un pull request

```bash
./gradlew spotlessApply
./gradlew build
```

`build` compila con `-Xlint:all -Werror` y Error Prone, ejecuta SpotBugs con Find Security Bugs, verifica el formato, corre las pruebas y las reglas de arquitectura, y exige 80 % de cobertura de líneas en `firmador-domain` y `firmador-application`.

### Textos para el usuario

Todo texto que vea el usuario se escribe en español dentro de `tr("…")` (la clase `Texts` de cada módulo) y se traduce en el `messages_en.properties` del mismo módulo, con el texto en español como clave. Los datos van con `%s` o `%d`, no concatenados: `tr("Firma %d de %d", n, total)`. Las descripciones de un enum se marcan con `translatable("…")` y se traducen al leerlas con `translate(…)`. `TranslationsTest` falla si falta una traducción o sobra alguna (ADR 0011).

### Agregar o actualizar una dependencia

1. Declárala en `gradle/libs.versions.toml` y justifica en el PR por qué hace falta.
2. Actualiza los lockfiles y las sumas de verificación:

   ```bash
   ./gradlew :<modulo>:dependencies --write-locks
   ./gradlew --write-verification-metadata sha256 --no-configuration-cache --refresh-dependencies help build installDist cyclonedxBom resolveJavafxAllPlatforms
   ```

3. Revisa en el diff de `gradle/verification-metadata.xml` que solo aparezcan los artefactos esperados. `resolveJavafxAllPlatforms` agrega los JAR de JavaFX de Windows, Linux y macOS, necesarios para que la CI funcione en los tres sistemas.

## Definición de terminado

- Pruebas nuevas o actualizadas para el cambio, y CI en verde.
- Sin advertencias del compilador, Error Prone ni SpotBugs.
- Sin vulnerabilidades altas o críticas nuevas en dependencias.
- Documentación actualizada: README, `CHANGELOG.md` y un ADR si se tomó una decisión de arquitectura.
- En cambios de firma: el PDF resultante valida en nivel PAdES-BASELINE-LTA y se verificó en GAUDI (anótalo en el PR).

## Releases

Los instaladores los construye el workflow `release.yml` (ADR 0009). Al crear la etiqueta `vX.Y.Z` en `main`, publica el release con los instaladores de Windows, macOS y Linux, sus SHA-256, el SBOM y la atestación de procedencia. Para probar el empaquetado en local:

```bash
./gradlew :firmador-app:jpackageImage   # build/jpackage/image/Firmador
```

Si cambia el logo, regenera los íconos con `java tools/icon/GenerateIcons.java`.

1. PR de `dev` a `main` con el título `release: vX.Y.Z` y la sección del CHANGELOG movida de `Unreleased` a la nueva versión.
2. Al integrarse, se etiqueta `vX.Y.Z` en `main`; el workflow de release genera los instaladores, el SBOM y las atestaciones de procedencia.

## Seguridad

No reportes vulnerabilidades en issues públicos. Sigue [SECURITY.md](SECURITY.md).

Nunca adjuntes a un issue o PR documentos firmados reales, certificados, llaves ni datos personales. Usa los archivos de prueba del repositorio.

## Código de conducta

Este proyecto sigue el [Código de conducta](CODE_OF_CONDUCT.md).
