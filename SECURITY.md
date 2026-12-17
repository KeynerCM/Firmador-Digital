# Política de seguridad

Firmador Digital maneja firmas digitales con validez legal, así que la seguridad es un requisito del producto, no un extra.

## Versiones soportadas

| Versión | Soporte de seguridad |
|---|---|
| Último release publicado en [Releases](https://github.com/KeynerCM/Firmador-Digital/releases) (rama `main`) | ✅ |
| `dev` (próxima versión, sin publicar) | ✅ |
| Releases anteriores | ❌: actualice al último |

## Reportar una vulnerabilidad

**No abras un issue público.** Usa el reporte privado de GitHub:

1. Ve a la pestaña [Security](https://github.com/KeynerCM/Firmador-Digital/security) del repositorio.
2. Elige **Report a vulnerability**.
3. Incluye la versión o el commit, los pasos para reproducir, el impacto y, si puedes, una prueba de concepto con datos de prueba.

**No incluyas** documentos reales, certificados, PIN ni datos personales.

### Qué puedes esperar

| Etapa | Plazo objetivo |
|---|---|
| Acuse de recibo | 3 días hábiles |
| Evaluación inicial y severidad (CVSS 4.0) | 7 días hábiles |
| Corrección de severidad crítica o alta | 30 días |
| Divulgación coordinada | Después de publicar la corrección, con crédito al reportante si lo desea |

## Alcance

Dentro del alcance:

- Firmas que se ven válidas sin serlo, o que validan algo distinto de lo que se mostró (*shadow attacks*, guardados incrementales maliciosos, etc.).
- Exposición del PIN, de la clave privada o del contenido de los documentos.
- Ejecución de código o denegación de servicio al abrir un PDF.
- Carga de librerías no confiables (por ejemplo, *DLL hijacking* del controlador PKCS#11).
- Dependencias vulnerables con un vector explotable en la aplicación.
- Debilidades en el proceso de build o release (cadena de suministro).

Fuera del alcance:

- Vulnerabilidades del middleware de la tarjeta, del sistema operativo o de servicios del BCCR (repórtalas a su fabricante o al BCCR).
- Ataques que requieren control total previo del equipo del usuario.

## Prácticas de seguridad del proyecto

- El PIN nunca se almacena ni se registra. En Windows lo pide el propio middleware o el sistema, así que la aplicación no lo ve.
- Los documentos se procesan solo en el equipo local; no hay telemetría.
- La aplicación se niega a producir firmas sin sello de tiempo ni datos de validación (nivel mínimo: PAdES-BASELINE-LTA).
- Dependencias bloqueadas y verificadas por SHA-256, análisis con CodeQL, SpotBugs y Find Security Bugs, y Dependabot.
- Releases construidos solo en CI, con SBOM y atestaciones de procedencia.

El modelo de amenazas, con el estado de cada control, está en [docs/seguridad.md](docs/seguridad.md).
