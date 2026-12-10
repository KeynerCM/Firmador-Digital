# 0006. Sello visual dibujado como imagen dentro de la firma

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto y problema

La fase 3 agrega un sello visible personalizable: logo, firma manuscrita escaneada, nombre, cargo y fecha, como el de los documentos de FEITEC. El sello debe:

1. formar parte de la **apariencia del campo de firma**, para que varias personas puedan firmar en sucesión sin invalidar las firmas anteriores (cada firma agrega su campo en un guardado incremental);
2. verse igual en Windows, Linux y macOS, y en Adobe y GAUDI;
3. diseñarse sin tocar la tarjeta.

## Opciones consideradas

1. **Apariencia vectorial** construida con PDFBox: texto con fuentes incrustadas y figuras vectoriales.
2. **Texto e imagen nativos de DSS** (`SignatureImageTextParameters`): un bloque de texto junto a una imagen.
3. **Sello completo dibujado como imagen PNG** a 300 ppp con Java2D y una fuente incluida, usado como imagen de la apariencia del campo.

## Decisión

**Opción 3.**

- `Java2dStampRenderer` (adaptador `firmador-adapter-pdfbox`) dibuja la plantilla a 300 ppp sobre fondo transparente con **Noto Sans** (SIL OFL 1.1), incluida en la aplicación.
- `DssPadesSigner` pone la imagen como apariencia del campo de firma (`SignatureImageParameters`, escala `STRETCH`), con el ancho pedido y el alto que sale de la proporción de la plantilla.
- Las plantillas se guardan en el formato JSON versionado `firmador-sello` ([formato](../formato-plantilla-sello.md)).

## Justificación

- **Cualquier diseño:** varias imágenes, textos y barras, sin las limitaciones de la opción 2 (un solo bloque de texto).
- **Igual en todas partes:** la fuente va incluida y el resultado es una imagen; no depende de las fuentes del sistema ni de cómo cada visor dibuja el texto.
- **Simple y verificable:** el render es una función pura (plantilla y valores → PNG), probada con una imagen de referencia (*golden test*), sin tocar el PDF.
- **Compatible con firmas sucesivas:** la apariencia vive en el campo de la firma, igual que en Adobe.

## Consecuencias

- ✅ La validez legal no depende del dibujo: el sello es solo la representación visual, y la fecha con valor legal es la del sello de tiempo.
- ⚠️ El texto del sello no se puede seleccionar ni buscar. La información verificable (firmante, hora, validez) está en la firma misma y la muestra cualquier validador.
- ⚠️ La imagen pesa más que una apariencia vectorial: unos 20 a 60 KB por sello a 300 ppp.
- ⚠️ El sello se dibuja a 300 ppp; al ampliar mucho en pantalla se nota el rasterizado. Si hiciera falta, una versión futura puede pasar a una apariencia vectorial (opción 1) sin cambiar el formato de plantilla.
