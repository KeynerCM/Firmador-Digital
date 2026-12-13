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

`SigningException` es el error que la interfaz sabe explicar. Cualquier otra excepción, un cuelgue o un consumo desmedido de memoria cuenta como hallazgo. A los objetivos de PDF solo llegan entradas que el dominio acepta como PDF (que empiezan con `%PDF-`); lo demás ya se rechaza antes.

## Semillas y hallazgos

Cada objetivo tiene sus semillas en `src/test/resources/<paquete>/<Prueba>Inputs/<método>/`:

- **PDFBox:** un PDF con texto y una página girada con recorte, y otro con JavaScript al abrir, un enlace y un archivo incrustado.
- **DSS:** un PDF sin firma y dos firmados (B-B y B-LTA) con la PKI de prueba.
- **JSON y ajustes:** archivos completos y otros con valores inválidos.

Cuando Jazzer encuentra una entrada que rompe el contrato, la guarda en esa misma carpeta (`crash-…`, `timeout-…`). Al corregir el error, la entrada se versiona y queda como prueba de regresión.

## Cómo se ejecuta

**En cada compilación** (`./gradlew test`, también en cada PR), las pruebas `@FuzzTest` solo repiten las semillas y los hallazgos guardados (modo regresión). Es rápido y no depende del azar.

**Para buscar entradas nuevas**, se elige un objetivo y se activa `JAZZER_FUZZ`. Cada uno corre hasta 5 minutos:

```bash
JAZZER_FUZZ=1 ./gradlew :firmador-adapter-pdfbox:test --tests '*PdfParsingFuzzTest.pageSizes' --rerun
```

El corpus que se genera queda en `.cifuzz-corpus/`, sin versionar, y se reutiliza en la siguiente ejecución.

**En la CI**, `.github/workflows/fuzz.yml` corre los siete objetivos en paralelo cada lunes y a pedido. Si alguno falla, sube la entrada como artefacto (`hallazgo-N`) durante 30 días.

## Límites

- Se fuzzea en la JVM, con las mismas versiones de PDFBox y DSS que usa la aplicación. Los errores dentro de esas librerías se corrigen o se contienen en los adaptadores, y se informan a sus proyectos cuando corresponde.
- Los cuelgues se detectan por tiempo. Un PDF que tarda pero termina no es un hallazgo; los límites de tamaño (100 MiB, 64 megapíxeles por página) acotan el peor caso.
- OpenSSF Scorecard todavía no reconoce Jazzer por sí solo; reconoce OSS-Fuzz y ClusterFuzzLite.
