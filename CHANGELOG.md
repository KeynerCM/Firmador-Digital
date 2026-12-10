# Changelog

Todos los cambios relevantes de este proyecto se documentan en este archivo.

El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto usa [Versionado Semántico](https://semver.org/lang/es/).

## [Unreleased]

## [0.3.0] - 2026-12-10

Fases 2 y 3: núcleo probado sin red (PKI de prueba, firma LTA de punta a punta, PKCS#11 con SoftHSM, modelo de amenazas) y sello visible personalizable dentro de la firma, validado con la tarjeta real en GAUDI.

### Added

- Sello visible personalizable (fase 3): plantillas con textos, imágenes y líneas; variables `{nombre}`, `{cedula}`, `{fecha}`, `{cargo}`, `{motivo}` y `{lugar}` completadas con los datos del certificado.
- Render del sello a 300 ppp con Java2D y la fuente Noto Sans incluida, con prueba de imagen de referencia.
- Firma visible en nivel PAdES-BASELINE-LTA: el sello va como apariencia del campo de firma.
- Formato JSON versionado `firmador-sello` para las plantillas, leído sin enlazar clases y con plantilla predeterminada incluida.
- CLI: opciones `--sello`, `--pagina`, `--x`, `--y`, `--ancho` y `--cargo` en `firmar`, y comando `sello` (`ejemplo` y `vista-previa`).
- Selección del slot PKCS#11 con `--slot`.
- ADR 0006 y guía de aceptación de la fase 3.
- PKI de prueba en memoria (raíz, firmante, TSA y CRL) como *test fixtures* compartidos.
- Pruebas de firma PAdES-BASELINE-LTA de punta a punta sin red ni tarjeta, incluidas la falla segura (certificado revocado, vencido o sin datos de revocación) y la detección de documentos alterados.
- Prueba de integración del caso de uso de firma con los adaptadores DSS reales.
- Job de CI que prueba el adaptador PKCS#11 contra un token SoftHSM.
- Modelo de amenazas STRIDE con el estado de cada control (`docs/seguridad.md`).

### Changed

- El adaptador DSS recibe sus servicios de confianza inyectados (`DssTrustServices`) en lugar de crear las fuentes en línea por dentro.
- Gradle reintenta las descargas ante errores transitorios de los repositorios.

### Fixed

- SpotBugs no analizaba por completo el módulo de casos de uso, porque no encontraba las clases del dominio.
- La documentación de `PinSource` prometía borrar el PIN de memoria, cosa que el código no hace.

## [0.2.0] - 2026-12-10

Fase 1: motor de firma PAdES-BASELINE-LTA por línea de comandos, validado con la tarjeta real y el validador GAUDI del BCCR.

### Added

- Modelo de dominio de firma: llaves, certificados, documento PDF, solicitud de firma, puertos `SignatureToken`, `PdfSigner` y `SignatureValidator`, e informe de validación.
- Casos de uso: firmar con autoverificación (rechaza resultados inferiores a PAdES-BASELINE-LTA), listar llaves de firma vigentes y validar documentos.
- Adaptador de tarjeta sobre DSS: almacén de Windows (MSCAPI) y PKCS#11, con validación de la ruta de la librería.
- Adaptador DSS: firma PAdES con sello de tiempo de la TSA SINPE y datos LTV, y validador con la raíz nacional de Costa Rica fijada por su huella SHA-256.
- Línea de comandos `firmador` con los comandos `certificados`, `firmar` y `validar`.
- Guía de pruebas de aceptación manuales de la fase 1, con la primera firma real validada en GAUDI.
- ADR 0005: almacén de Windows como acceso predeterminado a la tarjeta y PKCS#11 como alternativa.

### Changed

- La CLI toma su versión del descriptor del módulo.
- Los avisos técnicos de DSS solo se muestran con `--depurar`.

## [0.1.0] - 2026-12-10

Fase 0: fundaciones del proyecto. Esta versión todavía no firma documentos.

### Added

- Licencia Apache 2.0 (`LICENSE` y `NOTICE`).
- Estructura multimódulo hexagonal con módulos JPMS (dominio, casos de uso, adaptadores, UI y aplicación).
- Build con Gradle 9.9.3: wrapper verificado por SHA-256, catálogo de versiones, dependencias bloqueadas y verificación de sumas de cada artefacto.
- Convenciones de calidad: `-Xlint:all -Werror`, Error Prone, SpotBugs con Find Security Bugs, Spotless, JUnit, JaCoCo (80 % en el núcleo) y reglas ArchUnit.
- Modelo de dominio inicial: niveles PAdES Baseline, con LTA como mínimo aceptado.
- Documentación: README, guía de contribución, política de seguridad, código de conducta y ADR 0001–0004.
- CI en GitHub Actions: build multiplataforma, CodeQL, revisión de dependencias, OpenSSF Scorecard y Dependabot.

[Unreleased]: https://github.com/KeynerCM/Firmador-Digital/compare/v0.3.0...dev
[0.3.0]: https://github.com/KeynerCM/Firmador-Digital/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/KeynerCM/Firmador-Digital/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/KeynerCM/Firmador-Digital/releases/tag/v0.1.0
