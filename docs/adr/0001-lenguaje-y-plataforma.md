# 0001. Lenguaje, plataforma y librerías base

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto y problema

La aplicación debe firmar PDF con la tarjeta de firma digital de Costa Rica y producir firmas **PAdES Baseline LTA** que el validador GAUDI del BCCR acepte con garantía de validez en el tiempo. Debe ser de escritorio (los documentos no salen del equipo), multiplataforma si es posible, y evolucionar a un editor de PDF. Al abrir PDF de terceros, el código que procesa archivos no confiables es superficie de ataque.

¿Qué lenguaje y qué librerías minimizan el riesgo técnico y de seguridad?

## Opciones consideradas

1. **Java** con EU DSS y Apache PDFBox.
2. **C# / .NET** con iText (AGPL o comercial) o librerías PAdES jóvenes (SimpleSign, VellumPdf, miPDFlib).
3. **C++** con PoDoFo o PDFium y OpenSSL.

## Decisión

**Opción 1: Java 25 (LTS)**, con:

| Pieza | Elección |
|---|---|
| Interfaz | JavaFX 25 (LTS, soporte hasta septiembre de 2028), patrón MVVM |
| Firma y validación | EU DSS 6.x (`dss-pades-pdfbox`, `dss-token`, `dss-validation`) |
| PDF | Apache PDFBox 3.x |
| Build | Gradle 9 con Kotlin DSL |
| Instalador | `jlink` y `jpackage` |

### Justificación

- **DSS** es la implementación de referencia de la Comisión Europea para firmas AdES (ETSI EN 319 142 para firmar y ETSI EN 319 102-1 para validar). Cubre B-B, B-T, B-LT y B-LTA, sello de tiempo RFC 3161, OCSP y CRL. Está mantenida activamente: 6.5 en agosto de 2026, probada hasta Java 25.
- **Evidencia local:** Firmador Libre, cuyas firmas pasan GAUDI, usa DSS 6.2, PDFBox 3 y `dss-token`. Se verificó inspeccionando su `firmador.jar`.
- **Seguridad de memoria:** Java y C# lo son; C++ no. CISA y la NSA recomiendan lenguajes seguros en memoria, y un parser de PDF es un objetivo clásico de explotación.
- En **.NET** no existe un equivalente maduro de DSS: iText tiene licencia AGPL o comercial, y las alternativas abiertas son recientes y de un solo autor.
- **PDFBox** (Apache-2.0) sirve tanto para el sello visual como para el futuro editor.

## Consecuencias

- ✅ La criptografía y los formatos los implementa una librería de referencia; no se escribe criptografía propia.
- ✅ La misma base de código funciona en Windows, Linux y macOS.
- ⚠️ El instalador incluye el runtime de Java (unos 100 MB).
- ⚠️ DSS arrastra muchas dependencias transitivas. Se mitiga con dependencias bloqueadas, verificación SHA-256, SBOM y escaneo continuo.
- ⚠️ DSS es LGPL-2.1: se usa como librería sin modificarla, lo que es compatible con cualquier licencia del proyecto.

## Referencias

- DSS: <https://github.com/esig/dss>
- Apache PDFBox: <https://pdfbox.apache.org/>
- JavaFX 25: <https://docs.oracle.com/en/java/java-components/javafx/25/release-notes>
- Firmador Libre: <https://codeberg.org/firmador/firmador3>
