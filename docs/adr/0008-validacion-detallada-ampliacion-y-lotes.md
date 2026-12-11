# 0008. Validación detallada con informe, ampliación a LTA y firma por lotes

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto y problema

La fase 5 agrega tres capacidades del plan:

- **RF-07:** firmar varios PDF con la misma plantilla y posición relativa del sello.
- **RF-08:** un validador detallado con informe exportable, equivalente al de DSS o GAUDI.
- **RF-09:** ampliar a PAdES-BASELINE-LTA documentos ya firmados que no tienen validez a largo plazo. Por ejemplo, las firmas hechas en Adobe sin sello de tiempo, que GAUDI marca «sin garantía de validez en el tiempo».

Las tres deben respetar la ADR 0003 (no entregar firmas por debajo de LTA y verificar el resultado) y no poner en riesgo la tarjeta.

## Decisión

### Validación detallada e informe (RF-08)

1. El dominio modela el detalle de cada firma (`SignatureDetails`):
   - la cadena de certificados y si llega a una raíz de confianza;
   - la integridad de la firma y del contenido;
   - el último estado de revocación (OCSP o CRL);
   - cada sello de tiempo con su TSA;
   - los cambios posteriores a la firma (`LaterChange`);
   - los errores y advertencias del motor.

   El adaptador de DSS lo llena desde los datos de diagnóstico.
2. La **hora certificada** es la del primer sello de tiempo válido, no la hora que declara el firmante. Sin un sello válido, el informe lo dice expresamente.
3. El veredicto para el usuario (`Verdict`) sigue a GAUDI: válida a largo plazo, válida sin garantía en el tiempo, indeterminada o inválida.
4. Los cambios posteriores no clasificados o con diferencias visuales se señalan siempre como advertencia, aunque el resultado global sea válido.
5. El informe se exporta en dos formatos detrás del puerto `ValidationReportExporter`:
   - **PDF legible en español**, generado con PDFBox y Noto Sans;
   - **JSON versionado** (`firmador-informe-validacion` v1), con claves en español como las plantillas de sello.

   Los textos que vienen del documento se limpian de caracteres de control y se recortan.

### Ampliación a largo plazo (RF-09)

1. Puerto `SignatureExtender`, implementado con `PAdESService.extendDocument` de DSS. Usa guardado incremental, así que los bytes originales quedan como primera revisión. No usa la tarjeta.
2. `ExtendToLongTermUseCase` rechaza:
   - documentos sin firmas;
   - documentos con alguna firma inválida (`TOTAL_FAILED`), para no «lavar» con un sello de tiempo una firma rota o un documento alterado;
   - documentos que ya son válidos a largo plazo.
3. Después de ampliar se valida otra vez. Si alguna firma original falta o no quedó válida en LTA, el resultado se descarta (falla segura, como al firmar).
4. Se guarda una copia con el sufijo `-lta`; el original no cambia.

### Firma por lotes (RF-07)

1. La posición del sello es **relativa** (`RelativeStampPosition`):
   - la página se cuenta desde el inicio o desde el final;
   - la ubicación es una proporción del espacio libre de la hoja.

   Así, «abajo a la derecha de la última página» se mantiene en documentos con otro número de páginas o tamaño de hoja. Las posiciones predefinidas dejan el mismo margen de 36 puntos que la pantalla de firma.
2. Cada documento pasa por `SignDocumentUseCase`, con su autoverificación LTA.
3. Si un documento falla, se anota el motivo y el lote sigue.
4. Un error de la tarjeta (`TokenException`: tarjeta retirada, lector desconectado, PIN incorrecto o bloqueado) **detiene el lote**. Reintentar con un PIN incorrecto descontaría intentos hasta bloquear la tarjeta. Los documentos restantes se informan como no firmados.
5. El lote se puede cancelar entre un documento y otro.
6. Tiene un máximo de 200 documentos y nunca reemplaza archivos.
7. Al expandir carpetas en la línea de comandos se omiten los resultados de lotes anteriores (`-firmado`).

## Alternativas consideradas

- **Exportar el XML del informe ETSI TS 119 102-2 de DSS:** es el formato técnico de referencia y DSS ya trae lo necesario. Se pospone porque lo pedido es un informe para personas y el JSON cubre el procesamiento automático. Se puede agregar como otro `ValidationReportExporter` sin cambiar el resto.
- **Continuar el lote ante cualquier error:** más simple, pero con PKCS#11 cada documento volvería a intentar el PIN incorrecto. Se descartó por el riesgo de bloquear la tarjeta.
- **Ampliar también firmas inválidas o indeterminadas por confianza:** se descartó ampliar las inválidas. Las indeterminadas se intentan porque suelen deberse a datos de revocación faltantes, que la ampliación agrega; si no alcanzan LTA válida, no se guarda nada.

## Consecuencias

- ✅ El informe muestra lo mismo que GAUDI (firmante, hora certificada, nivel, revocación, integridad y cambios) y se puede archivar en PDF o procesar en JSON.
- ✅ Las firmas antiguas sin sello de tiempo recuperan validez a largo plazo sin volver a firmar, siempre que el certificado no esté vencido ni revocado.
- ✅ Los lotes no pueden bloquear la tarjeta por reintentos ni reemplazar archivos.
- ⚠️ Los mensajes técnicos del motor de validación se muestran como los entrega DSS, en inglés.
- ⚠️ Ampliar necesita que el certificado del firmante siga vigente y que haya conexión con la TSA SINPE y con OCSP/CRL.
