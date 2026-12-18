# Fuzzing

El fuzzing genera millones de entradas alteradas a partir de unas semillas y comprueba que el programa las rechace como corresponde, sin cuelgues ni errores inesperados. Firmador Digital lo usa en todo lo que lee datos ajenos o que pueden llegar dañados (amenazas T10, T16, T19 y T27 de [seguridad.md](seguridad.md)).

La herramienta es [Jazzer](https://github.com/CodeIntelligenceTesting/jazzer), con su integración para JUnit (`@FuzzTest`). Jazzer guía la búsqueda con la cobertura del código y trae detectores de ataques propios de Java, como deserialización, inyección de rutas o SSRF.

## Objetivos y contratos

| Prueba | Qué lee | Contrato |
|---|---|---|
| `PdfParsingFuzzTest.pageSizes` | Un PDF con PDFBox: tamaño de cada página | Termina o lanza `SigningException` |
| `PdfParsingFuzzTest.activeContent` | El mismo PDF, buscando JavaScript, archivos incrustados y acciones | Termina o lanza `SigningException` |
| `PdfParsingFuzzTest.renderFirstPage` | El dibujo de la primera página (fuentes, imágenes, contenido) | Termina o lanza `SigningException` |
| `SignatureValidationFuzzTest.validate` | La validación con DSS: diccionarios de firma, CMS, certificados, sellos y revocación | Devuelve un informe o lanza `SigningException` |
| `JsonFilesFuzzTest.template` | Una plantilla de sello importada | Se lee o lanza `IllegalArgumentException`; lo leído se escribe y se vuelve a leer igual |
| `JsonFilesFuzzTest.history` | El historial de firmas | Nunca falla; devuelve las entradas sanas, hasta el máximo |
| `SettingsFileFuzzTest.read` | `ajustes.properties` | Nunca falla; cada valor que queda es válido |
| `StampAndReportFuzzTest.stampImage` | La imagen de un sello (PNG o JPEG elegida por el usuario o traída en una plantilla) | Se dibuja o lanza `SigningException` |
| `StampAndReportFuzzTest.reportText` | Los nombres de documento, firmante, emisor y TSA y los mensajes de un informe de validación en PDF | Se genera o lanza `SigningException`; nunca se cuelga con textos largos |

`SigningException` es el error que la interfaz sabe explicar. Cualquier otra excepción, un cuelgue o un consumo desmedido de memoria cuenta como hallazgo. A los objetivos de PDF solo llegan entradas que el dominio acepta como PDF (que empiezan con `%PDF-`); lo demás ya se rechaza antes.

## Semillas y hallazgos

Cada objetivo tiene sus semillas en `src/test/resources/<paquete>/<Prueba>Inputs/<método>/`:

- **PDFBox:** un PDF con texto y una página girada con recorte, y otro con JavaScript al abrir, un enlace y un archivo incrustado.
- **DSS:** un PDF sin firma, dos firmados (B-B y B-LTA) con la PKI de prueba y tres ataques del [corpus de pdf-insecurity.org](ataques-pdf.md) (guardado incremental, envoltura de la firma y anotación), que llevan al fuzzer al análisis de modificaciones de DSS.
- **JSON y ajustes:** archivos completos y otros con valores inválidos.

Cuando Jazzer encuentra una entrada que rompe el contrato, la guarda en esa misma carpeta (`crash-…`, `timeout-…`). Al corregir el error, la entrada se versiona y queda como prueba de regresión.

## Cómo se ejecuta

**En cada compilación** (`./gradlew test`, también en cada PR), las pruebas `@FuzzTest` solo repiten las semillas y los hallazgos guardados (modo regresión). Es rápido y no depende del azar.

**Para buscar entradas nuevas**, se elige un objetivo y se activa `JAZZER_FUZZ`. Cada uno corre hasta 5 minutos:

```bash
JAZZER_FUZZ=1 ./gradlew :firmador-adapter-pdfbox:test --tests '*PdfParsingFuzzTest.pageSizes' --rerun
```

El corpus que se genera queda en `.cifuzz-corpus/` de cada módulo, sin versionar, y se reutiliza en la siguiente ejecución. Para una prueba corta, `JAZZER_MAX_DURATION=60s` reemplaza los 5 minutos.

**Instrumentación.** Jazzer guía la búsqueda por la cobertura del código que instrumenta, y por omisión solo instrumenta el paquete de la prueba. Cada módulo le indica además las librerías que leen los datos (`jazzer.instrumentation_includes` en su `build.gradle.kts`): PDFBox y FontBox, DSS y Bouncy Castle, y Jackson. Sin eso, los objetivos de PDF llegaban a 49 ramas; con eso, a más de 2000, y la validación a más de 20 000.

**Memoria.** Las pruebas corren con 1 GiB de heap, por debajo de lo que la aplicación recibe en un equipo normal (un cuarto de la RAM), así que un agotamiento de memoria que encuentre el fuzzing es un hallazgo real.

**En la CI**, `.github/workflows/fuzz.yml` corre los nueve objetivos en paralelo cada lunes y jueves, y a pedido; dos rondas por semana mantienen vivo el corpus guardado, porque GitHub borra la caché que no se usa en 7 días. Si alguno falla, sube la entrada como artefacto (`hallazgo-<objetivo>`) durante 30 días.

## Hallazgos

| Fecha | Objetivo | Entrada | Corrección |
|---|---|---|---|
| 2026-12-13 | `pageSizes`, `renderFirstPage` | Página cuyo recuadro visible no tiene superficie (`crash-pagina-sin-tamano`) | El adaptador rechaza la página con un mensaje que la nombra, en vez de dejar escapar `IllegalArgumentException` |
| 2026-12-13 | `renderFirstPage` | Árbol de páginas que declara una página que no tiene (`crash-arbol-de-paginas-roto`) | Las excepciones de ejecución de PDFBox ante estructuras dañadas se convierten en `SigningException` en la vista previa y en la revisión de contenido activo |
| 2026-12-13 | `renderFirstPage` | PDF de 236 bytes con una página de unos 10⁵⁷ por 0,17 puntos que agotaba la memoria (`crash-pagina-en-tira`) | El límite de megapíxeles (entonces 64, hoy 32) se cuenta por lado, redondeado hacia arriba como lo reserva PDFBox, y no multiplicando los puntos |

Después de las correcciones, una ronda completa con la instrumentación (5 minutos por objetivo, en Windows) no dio hallazgos:

| Objetivo | Entradas | Ramas cubiertas |
|---|---|---|
| `pageSizes` | 186 864 | 2621 |
| `activeContent` | 219 568 | 2571 |
| `renderFirstPage` | 275 110 | 4482 |
| `validate` (DSS) | 3458 | 20 886 |
| `template` | 6 994 931 | 3301 |
| `history` | 480 213 | 693 |
| `read` (ajustes) | 596 759 | 47 |

La validación con DSS es lenta (unas 10 entradas por segundo) porque cada una recorre la política completa; las rondas de la CI van sumando. Los ajustes cubren pocas ramas porque `java.util.Properties` es del JDK y Jazzer no lo instrumenta.

## Límites

- Se fuzzea en la JVM, con las mismas versiones de PDFBox y DSS que usa la aplicación. Los errores dentro de esas librerías se corrigen o se contienen en los adaptadores, y se informan a sus proyectos cuando corresponde.
- Los cuelgues se detectan por tiempo. Un PDF que tarda pero termina no es un hallazgo; los límites de tamaño (100 MiB, 32 megapíxeles por página) acotan el peor caso.
- OpenSSF Scorecard todavía no reconoce Jazzer por sí solo; reconoce OSS-Fuzz y ClusterFuzzLite.
