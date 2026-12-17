# Pruebas de aceptación: fase 6 (instaladores y endurecimiento)

La fase 6 termina cuando una persona instala Firmador desde el instalador, lo abre desde un ícono y firma un PDF que GAUDI reporta válido, y cuando el checklist de §8.2 del plan está completo.

## Preparación

Los instaladores de prueba se generan en cada PR (workflow **Instaladores**, artefacto `instalador-Windows`). Se llaman `Firmador-X.Y.0-prueba.N.exe` y cada uno se instala sobre el anterior.

## Casos

| # | Caso | Pasos | Resultado esperado |
|---|---|---|---|
| 1 | Instalar | Ejecutar el `.exe` ("Más información → Ejecutar de todas formas" mientras no esté firmado) | Instala sin permisos de administrador; crea **Firmador** en el escritorio y en el menú Inicio, sin accesos de `firmador-consola` |
| 2 | Abrir | Doble clic en **Firmador** | Abre la ventana con el ícono propio, **sin consola** |
| 3 | Actualizar | Instalar una prueba más nueva encima | Reemplaza la anterior sin desinstalar |
| 4 | Zoom con panel táctil | Pellizcar sobre el documento; Ctrl + rueda; Ctrl +, Ctrl − y Ctrl 0 | Zoom suave centrado en el puntero; Ctrl 0 ajusta al ancho |
| 5 | Moverse en el documento | Con zoom, dos dedos hacia los lados y arrastrar la hoja | El documento se desplaza en ambas direcciones |
| 6 | Elegir dónde guardar | Firmar y elegir otra carpeta en "Guardar como" | El firmado queda donde se eligió; el original no cambia |
| 7 | Firmar instalado | Firmar con la tarjeta y subir a GAUDI | Firma válida, sin advertencia de validez en el tiempo |
| 8 | Contenido activo | Abrir un PDF con JavaScript o adjuntos | Aviso ámbar bajo el documento; se puede firmar igual |
| 9 | Línea de comandos | `"%LOCALAPPDATA%\Firmador\firmador-consola.exe" --version` | Muestra la versión |
| 10 | Desinstalar | Configuración → Aplicaciones → Firmador → Desinstalar | Se quitan los archivos y los accesos directos |
| 11 | Carpeta y sufijo | En Ajustes, elegir "En una carpeta fija", una carpeta y el sufijo `_firmado`; guardar y firmar | "Guardar como" propone esa carpeta y `nombre_firmado.pdf`; el lote también la usa |
| 12 | Validación de ajustes | Escribir `../x` como sufijo u `ftp://algo` como TSA | Mensaje rojo bajo el campo y "Guardar cambios" desactivado |
| 13 | TSA no reconocida | Elegir "Otra TSA" con una TSA pública ajena a Costa Rica y firmar | La firma se rechaza (no alcanza LTA) y no se guarda ningún archivo; con "TSA SINPE" vuelve a firmar |
| 14 | Tema | Elegir "Oscuro", guardar; luego "Como el sistema" con Windows en modo oscuro y claro | Cambia al guardar, sin reiniciar; la barra de título acompaña; el documento sigue blanco |
| 15 | Ajustes tras reiniciar | Cerrar y abrir el programa | Se conservan los ajustes guardados |
| 16 | Historial | Firmar un documento y un lote; abrir Historial | Aparece cada firma con fecha, ruta y SHA-256, "Sin cambios desde la firma" |
| 17 | Estado del archivo | Mover o borrar un firmado, y ampliar otro a LTA; volver a Historial | "No se encuentra en esa ruta" y "Cambió después de firmarlo" |
| 18 | Acciones | Validar desde una fila, abrir la carpeta, copiar el SHA-256 y quitar una fila | Abre Validar con ese documento; los documentos no se tocan al quitar |
| 19 | Privacidad | Desactivar el historial en Ajustes y firmar; luego "Borrar historial…" | No se anota la firma nueva; tras confirmar, la lista queda vacía |
| 20 | Menú de plantillas | Guardar dos plantillas en Plantillas; en Firmar y en Lote abrir "Plantilla ▾" y elegir una | Aparecen la predeterminada y las guardadas; la elegida queda marcada y el sello cambia |
| 21 | Plantilla recordada | Elegir una plantilla guardada, cerrar y abrir el programa | Firmar empieza con esa plantilla; si se borró, con la predeterminada |
| 22 | Recientes | Firmar dos documentos y volver al inicio de Firmar ("Firmar otro") | "Firmados recientemente" muestra los dos con su fecha; "Abrir" abre el firmado y la carpeta se muestra |
| 23 | Validar desde el resultado | Firmar un documento y pulsar "Validar firma" en la tarjeta de éxito | Se abre Validar con el documento firmado y su firma válida a largo plazo |
| 24 | Guías de alineación | Arrastrar el sello cerca del margen izquierdo, del centro y de la esquina inferior derecha; repetir con Alt | Aparece la línea punteada y el sello se alinea; al soltar desaparece; con Alt no se alinea. Firmar y comprobar que el sello queda donde se veía |
| 25 | Cambios después de firmar | Firmar un PDF de prueba con la tarjeta; abrir el firmado en otro lector, agregarle un comentario o un cuadro de texto y guardarlo; validarlo. Validar también `ataque-anotacion.pdf` de las semillas de `SignatureValidationFuzzTest` | La tarjeta muestra «Atención…» y el detalle indica anotaciones agregadas. El firmado sin tocar se valida sin advertencia |
| 26 | Documentos grandes | Abrir `expediente-500-paginas.pdf` y `escaneado-94-MiB.pdf` (en la carpeta de la prueba), recorrer las páginas, firmar cada uno con la tarjeta y validarlo; cofirmar uno de los firmados | Se abren sin trabarse; firmar y validar terminan con la firma válida a largo plazo (el escaneado tarda más); el cofirmado muestra «Se agregaron otras firmas» sin advertencia |
| 27 | Términos del instalador | Ejecutar el `.exe` de prueba; leer el segundo paso; intentar seguir sin marcar la casilla; aceptarlos e instalar. Abrir la carpeta de instalación | Los diálogos están en español; los términos dicen «TÉRMINOS Y CONDICIONES DE USO DE FIRMADOR DIGITAL» con tildes legibles; «Siguiente» está desactivado hasta marcar «Acepto». La carpeta tiene `LICENSE`, `NOTICE` y `TERMINOS.txt`, y Firmador abre igual que antes |
| 28 | Idioma | En Ajustes > Apariencia elegir «English» y guardar; recorrer Firmar, Lote, Validar, Plantillas, Historial y Ajustes; validar un PDF firmado y exportar el informe en PDF; volver a «Español». Cerrar y abrir el programa | Al guardar, la ventana pasa al inglés sin reiniciar y vuelve a Ajustes; no quedan textos en español salvo el sello dentro del documento y los nombres de archivo; las fechas van como 2026-12-14; el informe sale en inglés. Al volver a «Español» todo vuelve al español y el idioma elegido se mantiene al reabrir |
| 29 | Firmar con PKCS#11 desde la ventana | En Ajustes > Tarjeta elegir `idoPKCS.dll` (Windows) o la librería del controlador (Linux/macOS) y guardar; leer la tarjeta; firmar un PDF de prueba escribiendo el PIN; repetir cancelando la ventana del PIN. Volver a «Usar el almacén de Windows» | Aparece la ventana de Firmador para el PIN con el aviso de bloqueo; firma en LTA; al cancelar, el mensaje dice que se canceló y no se firma; sin librería en Linux/macOS, el error lleva a Ajustes > Tarjeta |

## Registro de resultados

| Fecha | Versión o commit | Casos | Resultado | Notas |
|---|---|---|---|---|
| 2026-12-11 | Prueba 0.5.0 (PR #18) | 2 | ❌ Falló | Se abría una consola: el instalador también creaba accesos para `firmador-consola`. |
| 2026-12-11 | Prueba 0.5.0 (PR #19) | 3 | ❌ Falló | El instalador no hacía nada: la misma versión ya estaba instalada (Windows Installer, error 1638). Se numeraron las pruebas. |
| 2026-12-11 | Prueba 9 (PR #19) | 2 | ❌ Falló | Seguían los accesos de `firmador-consola`: con `--app-image`, jpackage pierde la configuración del lanzador. Se arma desde los JAR y la CI revisa los accesos del MSI. |
| 2026-12-11 | Prueba 11 (PR #19) | 1–3 | ✅ Aprobado | Instalado sobre la prueba 9 y abre sin consola, según el autor ("ya lo instalé y funciona"). |
| — | — | 4–10 | ⏳ Pendiente | El autor reportó que funciona en general; falta el registro caso por caso. |
| 2026-12-12 | Prueba 21 (PR #25) | 11–15 | ✅ Aprobado | Ajustes y tema oscuro, según el autor ("ya lo probé y funciona"). |
| 2026-12-12 | Prueba 22 (PR #26) | 16–19 | ✅ Aprobado | Historial de firmas, según el autor ("ya lo probé y funciona"). Después se compactó el encabezado en ventanas angostas para Linux; no cambia el uso a tamaño normal. |
| 2026-12-12 | Prueba 26 (PR #29) | 20–21 | ✅ Aprobado | Menú de plantillas y plantilla recordada, según el autor ("ya lo probé y funciona"). |
| 2026-12-12 | Prueba 27 (PR #30) | 22 | ✅ Aprobado | Documentos firmados recientemente, según el autor ("ya lo probé y funciona"). |
| 2026-12-12 | Prueba 28 (PR #31) | 23 | ✅ Aprobado | Validar desde la tarjeta de documento firmado, según el autor ("ya lo probé y funciona"). |
| 2026-12-12 | Prueba 29 (PR #32) | 24 | ✅ Aprobado | Guías de alineación del sello, según el autor ("ya lo probé y funciona"). |
| 2026-12-13 | Prueba 38 (PR #37) | 25 | ✅ Aprobado | Advertencia por cambios después de firmar, según el autor ("ya lo probé y funciona"). |
| 2026-12-14 | Prueba 41 (PR #38) | 26 | ✅ Aprobado | Documentos grandes, según el autor ("ya lo probé y funciona"). En la prueba 39 la barra de las miniaturas no se veía; se corrigió en las pruebas 40 y 41 (más ancha y con flechas). |
| 2026-12-14 | Prueba 44 (PR #39) | 27 | ✅ Aprobado | Términos y condiciones en el instalador, según el autor ("ya lo probé y funciona"). |
| 2026-12-15 | Prueba 45 (PR #40) | 28 | ✅ Aprobado | Idiomas español e inglés, según el autor ("ya lo probé y funciona"). |
