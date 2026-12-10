# 0003. Nivel mínimo PAdES-BASELINE-LTA y falla segura

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto y problema

Este proyecto nació de un problema real: un PDF firmado con Adobe Acrobat sin servidor de sello de tiempo configurado. GAUDI lo reportaba como firma **sin garantía de validez en el tiempo**, porque la hora de la firma venía del reloj del equipo y no había datos de validación incrustados.

Por la *Política de Formatos Oficiales de los Documentos Electrónicos Firmados Digitalmente* (MICITT), las firmas deben conservar su validez después de que el certificado venza o sea revocado. Eso exige un sello de tiempo de una TSA confiable y los datos de validación (certificados, OCSP y CRL) dentro del documento.

## Decisión

1. El nivel **mínimo** que el firmador produce es **PAdES-BASELINE-LTA** (`SignatureLevel.MINIMUM_ACCEPTED`):
   - sello de tiempo de la **TSA SINPE** sobre el valor de la firma (B-T);
   - certificados, OCSP y CRL incrustados en el DSS del PDF (B-LT);
   - sello de tiempo de documento sobre todo lo anterior (B-LTA).
2. **Falla segura:** si no se obtiene el sello de tiempo o los datos de validación (sin internet, TSA caída, OCSP no disponible), la operación **falla con un error explicativo**. Nunca se degrada en silencio a un nivel inferior.
3. **Autoverificación:** después de firmar, el documento se valida con el validador de DSS. Si no alcanza el nivel mínimo, se descarta el resultado y se informa el error.

## Consecuencias

- ✅ Ningún documento firmado por la aplicación puede repetir el problema original.
- ✅ La política queda en el dominio y la prueban las pruebas unitarias, no la UI.
- ⚠️ Firmar requiere conexión a internet. Es una limitación aceptada y se le comunica al usuario antes de firmar.
- ⚠️ Firmar toma unos segundos más por las consultas a la TSA y al OCSP.
