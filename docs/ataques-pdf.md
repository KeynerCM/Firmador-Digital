# Corpus de ataques a firmas PDF

Un PDF firmado puede mostrar algo distinto de lo que se firmó sin que la firma deje de verificar. Los investigadores de la Ruhr-Universität Bochum publicaron en [pdf-insecurity.org](https://pdf-insecurity.org) varias clases de ataques que lo logran y demostraron que muchos lectores y validadores los daban por válidos. Este corpus comprueba que **Validar** de Firmador Digital no cae en ninguno (amenaza T9 de [seguridad.md](seguridad.md)).

## Cómo se arma

Los documentos no se descargan: `PdfAttacks` los construye en las pruebas con PDFBox, los firma en PAdES-BASELINE-LTA con la PKI de prueba y aplica cada ataque, cambiando solo lo que el ataque cambia. Así no se versionan archivos ajenos de licencia incierta, y cada ataque queda escrito como código que se puede leer.

Cada caso de `PdfInsecurityCorpusTest` comprueba dos cosas:

1. **Que el ataque surte efecto.** El archivo atacado muestra el monto falso («1 000 000 colones» en lugar de «100 colones») o deja de tener una firma íntegra. Si el ataque no hiciera nada, la prueba no demostraría nada.
2. **Que el validador no lo da por bueno.** O ninguna firma pasa, o la firma pasa con un cambio posterior sospechoso, que la interfaz muestra en la tarjeta como «Atención: el documento tuvo cambios después de esta firma que pueden alterar lo que se ve».

Los documentos de partida se validan antes como firmas LTA limpias, sin cambios posteriores.

## Casos

| Ataque | Qué hace el atacante | Qué muestra Validar |
|---|---|---|
| USF: valor en ceros | Reemplaza el valor de la firma por ceros, sin mover nada | Ninguna firma |
| USF: sin `/ByteRange` | Quita el rango firmado | Ninguna firma |
| USF: rango vacío | Cambia el rango por `[0 0 0 0]` | Firma inválida (`TOTAL_FAILED`) |
| ISA | Un guardado incremental reescribe la página | Atención: cambios no clasificados y diferencia visual |
| ISA sin xref | Agrega al final un objeto con la página reescrita, sin tabla de referencias | Atención: datos después del final del archivo |
| SWA | Esconde una revisión nueva dentro del hueco del valor de la firma y apunta a ella con un `startxref` | Atención: cambios no clasificados y diferencia visual |
| Shadow hide | Antes de firmar tapa el monto falso con un rectángulo; después vacía el rectángulo | Atención: cambios no clasificados y diferencia visual |
| Shadow replace | Llena un campo de formulario con el monto falso (un cambio permitido) | Atención: diferencia visual, también en documentos de más de 10 páginas |
| Shadow hide-and-replace | Antes de firmar incluye otro árbol de páginas sin usar; después cambia solo la referencia del catálogo | Atención: cambios no clasificados y diferencia visual |
| EAA | Agrega una anotación cuya apariencia tapa el monto con el falso | Atención: anotaciones agregadas |

Los casos legítimos comprueban que no haya falsas alarmas: **cofirmar** (en un documento corto, en uno largo y con el sello encima del texto) no se advierte. Una **nota de un revisor** sí se advierte, por la decisión que se explica más abajo.

## Hallazgos

El corpus encontró tres casos que el validador daba como válidos sin advertencia. Los tres están corregidos.

| Ataque | Problema | Corrección |
|---|---|---|
| EAA | DSS compara a ojo la revisión firmada con el documento final, pero quita las anotaciones nuevas antes de comparar y las informa aparte como cambio permitido. Una anotación que tapaba el monto salía como «firma válida a largo plazo», y el aviso quedaba escondido en el detalle | Las anotaciones agregadas, cambiadas o quitadas después de firmar cuentan como cambio sospechoso. La apariencia de cualquier anotación puede dibujar lo que quiera, así que no se puede distinguir una nota de un engaño sin mirarla |
| ISA sin xref | DSS y PDFBox siguen el último `startxref` y no ven los objetos agregados sin tabla de referencias. La firma salía limpia, aunque un lector que reconstruye el archivo los muestra | `TrailingData` advierte si después del último `%%EOF` hay algo más que espacios en blanco |
| Shadow replace en documentos largos | DSS solo compara a ojo documentos de hasta 10 páginas. En uno de 11 páginas, llenar un campo con el monto falso salía como «se llenó un formulario», sin advertencia | Si alguna firma tiene campos llenados después y DSS no vio diferencias, y el documento tiene más de 10 páginas, se valida otra vez comparando todas las páginas. Solo pagan esa segunda pasada los documentos con campos llenados; las firmas agregadas después se distinguen de los campos llenados y no la necesitan ([documentos-grandes.md](documentos-grandes.md)) |

## Límites

- **Firmas de certificación.** Los ataques que abusan de los permisos de una firma de certificación (DocMDP), como *sneaky signature*, no están en el corpus: Firmador Digital solo produce firmas de aprobación. Validar informa igual los cambios posteriores de un documento certificado por otro programa.
- **Variantes con fuentes.** *Shadow replace* también tiene una variante que cambia la fuente de un campo para que el mismo texto se dibuje distinto. No está reproducida; la comparación visual la cubriría de la misma forma.
- **La comparación visual es la de DSS.** Dibuja cada página de la revisión firmada y del documento final y las compara. Un cambio de pocos píxeles podría escaparse.
- **Datos al final.** `TrailingData` solo mira después del último `%%EOF`. Lo que se esconda en una revisión bien formada lo analiza DSS.
- **Validar no reemplaza al validador oficial.** El informe es técnico; para efectos legales está el validador del BCCR.

## Fuzzing

Tres de los documentos atacados (ISA, SWA y EAA) también son semillas de `SignatureValidationFuzzTest`, para que el fuzzing llegue al análisis de modificaciones de DSS ([fuzzing.md](fuzzing.md)).

## Referencias

- Mladenov, Mainka, Meyer zu Selhausen, Grothe y Schwenk. *1 Trillion Dollar Refund: How To Spoof PDF Signatures*. ACM CCS 2019 (USF, ISA y SWA).
- Mainka, Mladenov, Rohlmann y Schwenk. *Attacks bypassing the signature validation in PDF*. NDSS 2021 (*shadow attacks*).
- Rohlmann, Mladenov, Mainka y Schwenk. *Breaking the Specification: PDF Certification*. IEEE S&P 2021 (EAA y SSA).
