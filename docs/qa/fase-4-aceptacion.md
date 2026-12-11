# Pruebas de aceptación: fase 4 (interfaz gráfica)

La fase 4 termina cuando, desde la interfaz, se firma con la tarjeta real un PDF con sello visible que GAUDI reporta válido, y una prueba de usabilidad con tres personas logra firmar sin ayuda.

## Preparación

```powershell
./gradlew :firmador-app:installDist
& ".\firmador-app\build\install\firmador\bin\firmador.bat"
```

Sin argumentos se abre la ventana; con argumentos funciona la línea de comandos.

## Casos

| # | Caso | Pasos | Resultado esperado |
|---|---|---|---|
| 1 | Abrir un PDF | Arrastrar un PDF a la zona central (o "Abrir PDF…") | Se ve la página 1, "Página 1 de N" y el indicador "Sello en la página N" |
| 2 | Ir al sello | "Ir al sello" en la barra flotante | La vista se desplaza hasta el sello |
| 3 | Mover el sello | Arrastrar el sello desde cualquier parte, también a otra hoja | Se mueve con el ratón y no se sale de la página |
| 3b | Tamaño y doble clic | Arrastrar la esquina del sello; doble clic en otra hoja | Cambia de tamaño; el sello se centra donde se hizo doble clic |
| 3c | Hojas | Desplazarse con la rueda y hacer clic en las miniaturas | Las hojas se ven seguidas; la miniatura de la hoja actual se resalta y la del sello tiene la marca "Sello" |
| 4 | Leer la tarjeta | "Leer tarjeta" | Aparece solo el certificado de firma, con su fecha de vencimiento |
| 5 | Firmar | Escribir el cargo y pulsar "Firmar documento" | Windows pide el PIN; mensaje "Documento firmado (PAdES-BASELINE-LTA verificado)" y enlace a la carpeta |
| 6 | No sobrescribir | Firmar otra vez el mismo PDF | Se crea `…-firmado (2).pdf`; el primero no cambia |
| 7 | Validar | Pestaña "Validar" y abrir el PDF firmado | Etiqueta "✔ Válida", nivel B-LTA |
| 8 | GAUDI | Subir el PDF firmado | Firma válida, sin advertencia de validez en el tiempo |
| 9 | Sin sello visible | Desmarcar "Mostrar sello" y firmar | Firma invisible y válida |
| 10 | Plantilla propia | "Cambiar…" y elegir un `.json` | El sello cambia en la vista previa |
| 11 | Errores | Sin internet, PIN cancelado o tarjeta retirada | Mensaje claro en rojo; no se crea ningún archivo |
| 12 | Teclado | Recorrer con Tab y firmar con Alt+F | Todo es alcanzable con el teclado y el foco se ve |

## Prueba de usabilidad (3 personas)

Tarea: "Firme este PDF con su tarjeta, con su cargo en el sello, abajo a la derecha de la última página". Se anota el tiempo, los errores y los comentarios, sin dar ayuda.

## Registro de resultados

| Fecha | Versión o commit | Casos | Resultado | Notas |
|---|---|---|---|---|
| 2026-12-10 | PR #12 | 1, 4, 5, 8 | ✅ Aprobado | Firma desde la interfaz con la tarjeta real; GAUDI la reporta válida. |
| 2026-12-10 | PR #12 | 3, 2 | ❌ Falló | El sello no se podía mover con el ratón y desplazarse entre hojas no era intuitivo. El diseño se percibe básico. Se corrige en el rediseño de la interfaz. |
| 2026-12-10 | PR #13 (rediseño) | 5, 8 | ✅ Aprobado | Firma con la tarjeta real desde la interfaz rediseñada; GAUDI la reporta válida. El arrastre del sello queda cubierto por una prueba automática de ventana; los casos 2 a 3c no se reportaron por separado en la prueba manual. |
| — | — | 6, 7, 9–12 y usabilidad | ⏳ Pendiente | |
