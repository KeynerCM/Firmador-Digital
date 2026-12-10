# 0005. Acceso a la tarjeta: almacén de Windows por defecto y PKCS#11 como alternativa

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto y problema

La aplicación necesita la llave privada de la tarjeta de firma digital (IDEMIA ID-One Cosmo, con el middleware "Smart Card Middleware") para firmar. Hay dos formas de llegar a ella:

1. **Almacén de certificados de Windows (MSCAPI/CNG):** el minidriver del fabricante (`idoMinidriverIAS.dll`) publica los certificados de la tarjeta en el almacén del usuario. El PIN lo pide Windows o el middleware, en su propia ventana.
2. **PKCS#11:** la aplicación carga la librería del fabricante (`idoPKCS.dll`) y le entrega el PIN.

La ADR 0001 dejó pendiente elegir entre ambas después de una prueba con la tarjeta real.

## Decisión

- En **Windows**, el acceso predeterminado es el **almacén de Windows** (`DssSignatureToken.windowsStore()`).
- **PKCS#11** queda como alternativa explícita (`--pkcs11 <ruta>`): es la única opción en Linux y macOS y sirve de respaldo si el minidriver falla.

## Justificación

- **El PIN nunca pasa por la aplicación** con el almacén de Windows: lo captura el sistema o el middleware. Elimina el riesgo de que quede en memoria, en registros o en el portapapeles.
- **No hay que configurar ni cargar una DLL** en el caso normal, lo que reduce la superficie de *DLL hijacking*. Con PKCS#11 solo se aceptan rutas absolutas a librerías existentes.
- **Funciona con cualquier tarjeta** que tenga minidriver, sin conocer la librería del fabricante.
- **Prueba con la tarjeta real** (2026-12-10, almacén de Windows):
  - `certificados` muestra solo el certificado de firma (el de autenticación se descarta por no tener *non-repudiation*);
  - `firmar` produce un PDF que el validador de la aplicación reporta como `TOTAL_PASSED` en `B_LTA`;
  - el validador **GAUDI del BCCR** lo da por válido, sin la advertencia de validez en el tiempo.

## Consecuencias

- ✅ Cumple el criterio de salida de la fase 1 con el camino predeterminado.
- ⚠️ El almacén de Windows lista todos los certificados del usuario, no solo los de la tarjeta. El caso de uso filtra por *non-repudiation* y vigencia; si quedan varios, la CLI exige `--certificado`.
- ⚠️ El camino PKCS#11 está cubierto por pruebas de validación de rutas, pero su prueba manual con la tarjeta real (caso 6 de `docs/qa/fase-1-aceptacion.md`) sigue pendiente.
- ⚠️ Con PKCS#11 el PIN sí pasa por la aplicación: se lee de la terminal sin eco y nunca se guarda ni se registra.
