# Documentos grandes

Caso crítico 5 del plan de QA: un PDF de 500 páginas o de más de 50 MB debe poder abrirse, firmarse en PAdES-BASELINE-LTA y validarse sin agotar la memoria ni colgar la aplicación. El máximo que se acepta es 100 MiB (`PdfDocument.MAX_SIZE_BYTES`, amenaza T10 de [seguridad.md](seguridad.md)).

## Prueba automática

`LargeDocumentsIntegrationTest` (módulo `firmador-app`) arma dos documentos con `LargeDocuments`, sin depender de una librería de PDF:

- **Expediente de 500 páginas:** texto en cada página, 1 MiB.
- **Escaneado de 94 MiB:** 33 páginas, cada una con una imagen RGB de 1000 × 1000 píxeles sin comprimir y de datos aleatorios, para que no se pueda comprimir.

Cada uno recorre el flujo completo con los adaptadores reales y la PKI de prueba:

1. tamaño de todas las páginas y dibujo de la última;
2. revisión de contenido activo;
3. firma LTA con autoverificación;
4. validación;
5. cofirma de otra persona, también autoverificada;
6. validación de las dos firmas: la primera sigue LTA válida y solo informa otra firma posterior.

Las pruebas corren con 1 GiB de heap, el que la aplicación recibe en un equipo de 4 GB (un cuarto de la RAM).

## Mediciones

En Windows 11, con JDK 25 y 1 GiB de heap (2026-12-14):

| Paso | 500 páginas (1 MiB) | Escaneado (94 MiB) |
|---|---|---|
| Tamaño de las páginas | 0,1 s | 0,02 s |
| Dibujar una página | 0,1–0,4 s | 0,2 s |
| Revisión de contenido activo | 0,02 s | 0,02 s |
| Firmar LTA y autoverificar | 2,3 s | 10,3 s |
| Validar | 0,2 s | 2,4 s |
| Cofirmar y autoverificar | 0,9 s | 13,4 s |
| Validar con dos firmas | 0,3 s | 3,1 s |

Sin contar la TSA y la revocación en línea, que dependen de la red.

**Memoria.** El documento de 94 MiB completa el flujo con 640 MiB de heap y falla con 512 MiB, con la prueba guardando a la vez el original, el firmado y el cofirmado (unos 285 MiB). La aplicación tiene margen con 1 GiB.

## Hallazgos

| Problema | Corrección |
|---|---|
| Cofirmar un documento de 500 páginas tardaba 31 s, y validarlo después 29 s. La comparación visual completa que se agregó contra el *shadow replace* ([ataques-pdf.md](ataques-pdf.md)) se disparaba con cualquier firma posterior | DSS informaba firmas nuevas y campos llenados como un solo tipo de cambio. Ahora se separan (`OTHER_SIGNATURES` y `FORM_FILL`), y la comparación completa solo corre si se llenaron campos, donde sí sirve: DSS deja fuera de la comparación las anotaciones nuevas, como el sello de otra firma. Cofirmar pasó a 0,9 s |
| Firmar el documento de 94 MiB necesitaba entre 768 MiB y 1 GiB de heap: al límite en un equipo de 4 GB. DSS abría cada revisión con PDFBox en memoria y escribía cada revisión nueva en un arreglo de bytes | DSS trabaja con archivos temporales (`PdfMemoryUsageSetting.fileOnly()` y `TempFileResourcesHandlerBuilder`) al firmar, ampliar y validar. Los archivos contienen el documento, así que se borran al terminar cada operación, también si falla (`TemporaryFilesTest`). El validador además hacía dos copias del documento; ahora una. Firmar tarda unos 2 s más y basta con 640 MiB |

## Límites

- **Comparación visual en documentos largos con campos llenados.** Si un documento de más de 10 páginas tiene campos llenados después de una firma, se comparan todas las páginas a ojo. En 500 páginas son unos 30 s. Es el precio de detectar el *shadow replace*, y solo lo pagan esos documentos.
- **Archivos temporales.** Si el proceso se cierra a la fuerza a mitad de una firma, los archivos de DSS quedan en la carpeta temporal del usuario hasta que el sistema la limpie, como los de la vista previa.
- **Equipos con menos de 4 GB.** Con 2 GB de RAM, la aplicación recibe 512 MiB de heap, que no alcanzan para un documento cercano a los 100 MiB.
