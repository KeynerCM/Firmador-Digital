# 0010. Firma de instaladores con SignPath Foundation y términos en el instalador

- **Estado:** aceptada
- **Fecha:** 2026-12-14
- **Completa:** [0009](0009-instaladores-con-jpackage.md), punto 7

## Contexto y problema

Los instaladores de Windows se publican sin firma Authenticode. SmartScreen advierte la primera vez y quien descarga no tiene cómo saber, desde Windows, quién publicó el archivo (amenaza T15). Además, el instalador mostraba la licencia Apache en inglés como "acuerdo de licencia", sin explicar en español qué hace el programa con los datos ni qué responsabilidad asume quien firma.

## Opciones consideradas para firmar

| Opción | A favor | En contra |
|---|---|---|
| **SignPath Foundation** | Gratis para código abierto; el certificado vive en un HSM; firma desde GitHub Actions comprobando de qué workflow sale cada archivo | Hay que solicitarlo y cumplir sus condiciones (política publicada, roles, MFA, aprobación manual de cada firma); el certificado está a nombre de SignPath Foundation |
| Certificado OV/EV propio | A nombre del autor | USD 200–400 al año; desde 2023 la clave debe ir en un HSM o token, que no encaja con la CI |
| Azure Artifact Signing (antes Trusted Signing) | Barato y en la nube | Para personas, solo en algunos países; Costa Rica no está entre ellos |
| Certificado de la tarjeta de firma digital | Ya existe | Es para documentos, no para código, y el PIN no puede salir de la tarjeta ni ir a la CI |

## Decisión

1. **SignPath Foundation** firma el `.exe` y el `.msi` de Windows en `release.yml`:
   - solo en releases (etiqueta `vX.Y.Z`) y ejecuciones manuales, nunca en las pruebas de los PR;
   - solo si está la variable `SIGNPATH_ORGANIZATION_ID`; sin ella el workflow funciona como antes, sin firmar;
   - cada solicitud se aprueba a mano en SignPath, y la CI comprueba con `Get-AuthenticodeSignature` que cada archivo quedó firmado antes de calcular el SHA-256.
2. La política exigida por SignPath está en [`docs/politica-firma-de-codigo.md`](../politica-firma-de-codigo.md), enlazada desde el README como *Code signing policy*. La configuración de artefactos queda versionada en `.signpath/artifact-configuration.xml`.
3. **Términos y condiciones en español** (`firmador-app/src/packaging/TERMINOS.txt`) en lugar de la licencia en inglés:
   - qué es el programa y que no es oficial;
   - la licencia Apache 2.0, cuyo texto en inglés sigue siendo el vinculante;
   - sin garantía y la responsabilidad de quien firma (Ley 8454);
   - privacidad: qué se envía a la TSA y a las autoridades certificadoras, qué queda en el equipo y cómo desactivarlo.

   Son la misma política de privacidad que pide SignPath. En Windows se muestran con la casilla "Acepto", con los diálogos de WiX en español (`MsiInstallerStrings_en.wxl`, que reemplaza al de jpackage con la cultura es-es, e idioma 3082 en `overrides.wxi`). En macOS y Linux jpackage los incluye como licencia del paquete.
4. `LICENSE`, `NOTICE` y `TERMINOS.txt` se copian a la carpeta de la aplicación, como pide la licencia Apache al redistribuir.

## Consecuencias

- ✅ Cuando SignPath apruebe el proyecto, SmartScreen deja de advertir y Windows muestra quién firmó.
- ✅ Una firma requiere un release desde la CI y una aprobación manual: ni una cuenta comprometida de la CI ni un PR pueden firmar por su cuenta.
- ✅ Quien instala ve en español qué acepta y qué datos salen del equipo.
- ⚠️ El certificado dice "SignPath Foundation", no el nombre del autor.
- ⚠️ La firma depende de un servicio externo; si SignPath no responde, el release no se publica y se reintenta.
- ⚠️ En el `.exe`, el MSI que jpackage lleva adentro no tiene firma propia: la firma del `.exe` lo cubre al descargarlo. Quien quiera los lanzadores firmados puede instalar el `.msi`.
- ⚠️ macOS (Developer ID, USD 99 al año) y Linux siguen sin firma de plataforma; se verifican con SHA-256 y la atestación.
- ⚠️ Los términos no fueron revisados por un abogado.
