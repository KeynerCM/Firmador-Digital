# Política de firma de código (Code signing policy)

Free code signing provided by [SignPath.io](https://about.signpath.io), certificate by [SignPath Foundation](https://signpath.org).

> **Estado:** solicitud a SignPath Foundation pendiente. Mientras no esté aprobada, los instaladores se publican sin firma Authenticode y se verifican con su SHA-256 y su atestación de procedencia (ver [README](../README.md#instalar)).

## Qué se firma

| Archivo | Firma |
|---|---|
| `Firmador-X.Y.Z.exe` (Windows) | Authenticode del instalador |
| `Firmador-X.Y.Z.msi` (Windows) | Authenticode del MSI y de los lanzadores `Firmador.exe` y `firmador-consola.exe` que contiene |
| `.dmg` (macOS) y `.deb` (Linux) | Sin firma de plataforma; SHA-256 y atestación de procedencia |

Solo se firman binarios de este proyecto. El entorno de Java y las bibliotecas de terceros que van dentro del instalador conservan la firma de su autor, si la tienen.

## Cómo se firma

1. Una etiqueta `vX.Y.Z` en `main` inicia el workflow [`release.yml`](../.github/workflows/release.yml), que compila los instaladores desde el código en ejecutores alojados por GitHub. Nadie compila ni sube instaladores desde su equipo.
2. El workflow envía el `.exe` y el `.msi` sin firmar a SignPath, que comprueba que vienen de ese workflow y de ese repositorio.
3. Un aprobador revisa la solicitud y la aprueba a mano. Sin esa aprobación no se firma nada.
4. SignPath firma con el certificado de SignPath Foundation, que se guarda en un HSM. El certificado nunca pasa por el repositorio ni por la CI.
5. El workflow comprueba que cada archivo quedó con una firma válida y publica el release con su SHA-256, el SBOM y la atestación de procedencia.

Las compilaciones de prueba de los PR no se firman.

## Roles

| Rol | Quién | Responsabilidad |
|---|---|---|
| Autores (*committers*) | [@KeynerCM](https://github.com/KeynerCM) | Escriben el código y los scripts de compilación |
| Revisores (*reviewers*) | [@KeynerCM](https://github.com/KeynerCM) | Revisan todo cambio de alguien que no sea autor antes de integrarlo |
| Aprobadores (*approvers*) | [@KeynerCM](https://github.com/KeynerCM) | Aprueban cada solicitud de firma |

Todos los miembros usan autenticación multifactor en GitHub y en SignPath. `main` y `dev` están protegidas: todo cambio entra por PR con la CI en verde.

## Privacidad

Este programa no envía información a otros sistemas de la red salvo cuando el usuario lo pide para firmar o validar:

- a la autoridad de sellado de tiempo (por defecto, la del SINPE del BCCR) solo el resumen criptográfico del documento;
- a las autoridades certificadoras, las consultas de revocación (OCSP y listas de revocación) y los certificados intermedios.

Los documentos nunca salen del equipo y no hay cuentas, estadísticas de uso ni publicidad. El detalle, que el instalador muestra antes de instalar, está en la sección 5 de los [términos y condiciones](../firmador-app/src/packaging/TERMINOS.txt). Los servicios anteriores tienen sus propias políticas de privacidad.

## Cómo verificar un instalador

En Windows, clic derecho sobre el archivo → **Propiedades** → **Firmas digitales**: el firmante debe ser *SignPath Foundation*. Desde PowerShell:

```powershell
Get-AuthenticodeSignature .\Firmador-X.Y.Z.msi
```

En cualquier sistema, con el SHA-256 publicado y la atestación de procedencia:

```bash
gh attestation verify Firmador-X.Y.Z.msi --repo KeynerCM/Firmador-Digital
```

## Configuración en SignPath

La configuración de artefactos del proyecto en SignPath está en [`.signpath/artifact-configuration.xml`](../.signpath/artifact-configuration.xml). La CI la usa con estos datos del repositorio:

| Nombre | Tipo | Valor |
|---|---|---|
| `SIGNPATH_API_TOKEN` | Secreto | Token de un usuario con permiso de envío en el proyecto |
| `SIGNPATH_ORGANIZATION_ID` | Variable | Identificador de la organización; mientras esté vacío no se firma |
| `SIGNPATH_PROJECT_SLUG` | Variable | `Firmador-Digital` |
| `SIGNPATH_SIGNING_POLICY_SLUG` | Variable | `release-signing` (o `test-signing` para probar la configuración) |
