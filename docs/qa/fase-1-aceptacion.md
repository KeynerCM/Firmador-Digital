# Pruebas de aceptación: fase 1 (motor de firma)

La fase 1 termina cuando un PDF firmado con la tarjeta real **pasa el validador GAUDI del BCCR sin la advertencia de "no hay garantía de validez en el tiempo"** y el validador de la aplicación lo reporta como `TOTAL_PASSED` en nivel `B_LTA`.

Estas pruebas no se pueden automatizar en CI porque necesitan la tarjeta, el PIN y los servicios del BCCR. Se ejecutan a mano antes de cerrar la fase y se anota el resultado en el PR.

## Preparación

```powershell
./gradlew :firmador-app:installDist
$firmador = ".\firmador-app\build\install\firmador\bin\firmador.bat"
```

Usa un PDF de prueba sin información sensible.

## Casos

| # | Caso | Comando | Resultado esperado |
|---|---|---|---|
| 1 | Listar certificados (almacén de Windows) | `& $firmador certificados` | Aparece solo el certificado `(FIRMA)`; el de autenticación no se lista |
| 2 | Firmar con el almacén de Windows | `& $firmador firmar prueba.pdf --motivo "Prueba" --lugar "Limón"` | Windows pide el PIN; se crea `prueba-firmado.pdf` y se informa "PAdES-BASELINE-LTA verificado" |
| 3 | Validar con la aplicación | `& $firmador validar prueba-firmado.pdf` | `TOTAL_PASSED`, nivel `B_LTA`, validez a largo plazo: sí |
| 4 | Validar en GAUDI | Subir `prueba-firmado.pdf` al validador del BCCR | Firma válida, **sin** advertencia de validez en el tiempo |
| 5 | Abrir en Adobe Acrobat | Abrir `prueba-firmado.pdf` | "La firma está habilitada para LTV" e "incluye una marca de hora incrustada" |
| 6 | Firmar con PKCS#11 | `& $firmador firmar prueba.pdf -o prueba-pkcs11.pdf --pkcs11 "C:\Program Files\Smart Card Middleware\bin\idoPKCS.dll"` | Se pide el PIN en la terminal sin mostrarlo; mismo resultado que el caso 3 |
| 7 | Segunda firma | Firmar `prueba-firmado.pdf` otra vez con `-o prueba-2firmas.pdf` | Dos firmas `TOTAL_PASSED`; la primera sigue válida |
| 8 | No sobrescribir | Repetir el caso 2 | Error: el archivo de salida ya existe |
| 9 | Sin internet | Desconectar la red y repetir el caso 2 con otra salida | Error explicativo (TSA u OCSP); **no** se crea ningún archivo |
| 10 | PIN cancelado o incorrecto | Cancelar la ventana del PIN | Error "La tarjeta no pudo firmar..."; no se crea ningún archivo |
| 11 | Tarjeta retirada | Retirar la tarjeta y ejecutar `certificados` | Mensaje de que no hay certificados de firma vigentes |

## Registro de resultados

| Fecha | Versión o commit | Casos | Resultado | Notas |
|---|---|---|---|---|
| 2026-12-10 | `bec075a` | 1, 2, 3, 4 | ✅ Aprobado | Tarjeta IDEMIA por el almacén de Windows. `validar`: `TOTAL_PASSED`, `B_LTA`, validez a largo plazo. GAUDI: firma válida, sin advertencia de validez en el tiempo. DSS registró avisos sobre CRL de las CA emitidas antes de la hora de la firma, sin efecto en el resultado; desde `1496691` solo se muestran con `--depurar`. |
| — | — | 5–11 | ⏳ Pendiente | Adobe, PKCS#11, segunda firma y casos de error. |
