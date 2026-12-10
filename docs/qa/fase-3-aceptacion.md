# Pruebas de aceptación: fase 3 (sello visual)

La fase 3 termina cuando un PDF firmado con la tarjeta real y **sello visible** se ve bien en Adobe Acrobat y en el visor de GAUDI, y sigue validando como `TOTAL_PASSED` en `B_LTA`, sin la advertencia de validez en el tiempo.

## Preparación

```powershell
./gradlew :firmador-app:installDist
$firmador = ".\firmador-app\build\install\firmador\bin\firmador.bat"
```

## Casos

| # | Caso | Comando | Resultado esperado |
|---|---|---|---|
| 1 | Plantilla de ejemplo | `& $firmador sello ejemplo mi-sello.json` | Se crea `mi-sello.json` con la plantilla predeterminada |
| 2 | Vista previa | `& $firmador sello vista-previa mi-sello.json vista.png --nombre "Ana Pérez" --cargo "Presidencia"` | `vista.png` muestra el sello con tildes y sin textos cortados |
| 3 | Firma con sello predeterminado | `& $firmador firmar prueba.pdf --sello predeterminado --x 330 --y 650 --cargo "Presidencia"` | Se crea `prueba-firmado.pdf` con el sello abajo a la derecha (carta: 612 × 792 pt) |
| 4 | Validar | `& $firmador validar prueba-firmado.pdf` | `TOTAL_PASSED`, `B_LTA`, validez a largo plazo: sí |
| 5 | Adobe Acrobat | Abrir `prueba-firmado.pdf` | El sello se ve nítido en su lugar; el panel de firmas muestra la firma válida y LTV |
| 6 | GAUDI | Subir `prueba-firmado.pdf` | Firma válida, sin advertencia; el sello se ve en el visor |
| 7 | Plantilla propia con imagen | Editar `mi-sello.json` y agregar un PNG en Base64 (logo o firma escaneada) | La vista previa y la firma muestran la imagen sin deformarse |
| 8 | Segunda firma con sello | Firmar `prueba-firmado.pdf` con `--x 40 --y 650 -o prueba-2firmas.pdf` | Dos sellos visibles y dos firmas `TOTAL_PASSED` |
| 9 | Página inexistente | `--pagina 9` en un PDF de una página | Error de ubicación del sello; no se crea ningún archivo |
| 10 | Plantilla inválida | `--sello` con un JSON con un campo desconocido | Error claro **antes** de pedir el PIN |

## Registro de resultados

| Fecha | Versión o commit | Casos | Resultado | Notas |
|---|---|---|---|---|
| 2026-12-10 | `49d9147` (PR #9) | 3, 6 | ✅ Aprobado | Firma con la tarjeta real por el almacén de Windows, sello predeterminado en la página 1; GAUDI reporta la firma válida. |
| — | — | 1, 2, 4, 5, 7–10 | ⏳ Pendiente | `validar` con la tarjeta real, revisión en Adobe, plantilla con imagen, segunda firma y casos de error. |
