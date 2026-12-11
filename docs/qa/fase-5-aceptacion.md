# Pruebas de aceptación: fase 5 (validador, ampliación y lotes)

La fase 5 termina cuando:

- el informe de validación de Firmador coincide con el de GAUDI (o con la demo de DSS) en firmante, hora certificada, nivel, revocación, integridad y cambios posteriores;
- un PDF firmado sin sello de tiempo, ampliado con Firmador, deja de mostrar en GAUDI la advertencia de validez en el tiempo;
- un lote de documentos queda firmado y GAUDI reporta válidos todos sus documentos.

## Preparación

```powershell
./gradlew :firmador-app:installDist
$firmador = ".\firmador-app\build\install\firmador\bin\firmador.bat"
& $firmador            # interfaz gráfica
```

> ⚠️ **No pruebe el PIN incorrecto a propósito.** Cada intento fallido descuenta un intento de la tarjeta y al agotarlos se bloquea. El caso de error de tarjeta se prueba **retirando la tarjeta** durante el lote.

## Casos: validación detallada (RF-08)

| # | Caso | Pasos | Resultado esperado |
|---|---|---|---|
| 1 | Detalle de una firma propia | "Validar" y abrir un PDF firmado con Firmador; "Ver detalle" | Válida a largo plazo, nivel PAdES-BASELINE-LTA, hora certificada, emitido por CA SINPE, cadena confiable, integridad intacta, revocación vigente (OCSP), dos sellos de tiempo de la TSA SINPE, sin cambios posteriores |
| 2 | Comparar con GAUDI | Validar el mismo PDF en GAUDI | Coinciden firmante, hora certificada, nivel y resultado |
| 3 | Informe PDF | "Exportar informe" → "Informe PDF" | El PDF se abre y muestra los mismos datos, con el SHA-256 del documento |
| 4 | Informe JSON | "Exportar informe" → "Datos JSON" | Archivo `firmador-informe-validacion` v1 con las mismas firmas |
| 5 | Documento con varias firmas | Validar un PDF firmado por dos personas | Una tarjeta por firma; la primera indica que después se agregaron otras firmas, sin advertencia |
| 6 | Línea de comandos | `& $firmador validar archivo.pdf --informe informe.pdf` | Mismo detalle en consola e informe guardado |

## Casos: ampliar a largo plazo (RF-09)

| # | Caso | Pasos | Resultado esperado |
|---|---|---|---|
| 7 | Firma de Adobe sin sello de tiempo | Validar un PDF firmado en Adobe **sin** TSA | Veredicto "Firma válida, sin garantía de validez en el tiempo" y aviso para ampliar |
| 8 | Ampliar | "Ampliar a largo plazo" | Se crea `…-lta.pdf` y la pantalla muestra su validación: válida a largo plazo |
| 9 | GAUDI tras ampliar | Subir `…-lta.pdf` a GAUDI | Firma válida y sin la advertencia "no hay garantía de validez en el tiempo" |
| 10 | Nada que ampliar | Validar un PDF ya LTA | No aparece el aviso; `ampliar` en la consola explica que no hace falta |
| 11 | Línea de comandos | `& $firmador ampliar firmado-adobe.pdf` | `firmado-adobe-lta.pdf` con PAdES-BASELINE-LTA verificado |

## Casos: firma por lotes (RF-07)

| # | Caso | Pasos | Resultado esperado |
|---|---|---|---|
| 12 | Lote con sello | Pestaña "Lote", arrastrar 3 PDF (uno carta, uno A4, uno de varias hojas), leer la tarjeta, "Firmar 3 documentos" | Cada fila pasa por "Firmando…" a "Firmado"; se crean `…-firmado.pdf` junto a cada original con el sello abajo a la derecha de la última hoja |
| 13 | GAUDI del lote | Subir los 3 firmados a GAUDI | Los tres válidos y sin advertencia de validez en el tiempo |
| 14 | Posición y página | Elegir "Arriba a la izquierda" y "Primera"; firmar | El sello queda arriba a la izquierda de la primera hoja en todos |
| 15 | Un documento falla | Incluir un PDF protegido con contraseña o dañado | Esa fila queda en "No se firmó" con el motivo; los demás se firman |
| 16 | Tarjeta retirada | Retirar la tarjeta a mitad de un lote | El lote se detiene; los restantes dicen que el lote se detuvo por la tarjeta; no se crean archivos a medias |
| 17 | Cancelar | "Cancelar el lote" durante la firma | Termina el documento en curso y no firma los demás |
| 18 | No sobrescribir | Firmar otra vez el mismo lote | Se crean `…-firmado (2).pdf`; los anteriores no cambian |
| 19 | Línea de comandos | `& $firmador lote .\carpeta --sello predeterminado --posicion ABAJO_DERECHA` | Firma los PDF de la carpeta (omite los `-firmado`) y muestra el avance y el total |

## Registro de resultados

| Fecha | Versión o commit | Casos | Resultado | Notas |
|---|---|---|---|---|
| 2026-12-10 | PR #16 | Firma con la tarjeta real | ✅ Aprobado | Firma con la tarjeta real; GAUDI la reporta válida. |
| — | — | 1–19 por separado (informe, ampliación de una firma de Adobe, lote, cancelación, tarjeta retirada) | ⏳ Pendiente | No se reportaron caso por caso. |
