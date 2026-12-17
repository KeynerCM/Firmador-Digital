# Diseño de la interfaz

## Principios

1. **Lo que ves es lo que firmas:** el documento se muestra completo, dibujado desde los mismos bytes que se firman, y el sello aparece tal como quedará.
2. **Un camino claro:** documento → certificado → sello → firmar, con cada paso marcado al completarse y el botón de firma siempre a la vista.
3. **Manipulación directa:** el sello se arrastra, se agranda o se ubica con doble clic, sin formularios de coordenadas.
4. **Errores que explican qué hacer:** mensajes en lenguaje claro, sin trazas ni códigos.

## Pantallas

| Pantalla | Contenido |
|---|---|
| Inicio | Zona grande para soltar el PDF, con una explicación de los pasos y la nota de privacidad ("sus documentos no salen del equipo"). Debajo, "Firmados recientemente": los cinco últimos firmados con su fecha, "Abrir", la carpeta y "Ver el historial"; los que ya no están se marcan. Si la ventana es baja, la pantalla se desplaza. |
| Firmar | Miniaturas de las páginas a la izquierda; documento completo con desplazamiento continuo en el centro; panel de pasos a la derecha; barra flotante con página, zoom, "Ajustar" e "Ir al sello". |
| Firmando | Capa con indicador y mensaje (recuerda revisar la ventana del PIN). |
| Guardar | Diálogo del sistema con la carpeta del original y un nombre libre (`-firmado`, o `-lta` al ampliar). El original nunca se reemplaza; en el lote se elige una carpeta o se guarda junto a cada original. |
| Firmado | Tarjeta de éxito con el nombre del archivo y las acciones: abrir documento, mostrar carpeta, validar firma (lleva el documento firmado a Validar) y firmar otro. |
| Plantillas | Lista de plantillas guardadas (nueva, duplicar, borrar, importar), vista previa grande donde los elementos se eligen, arrastran y redimensionan, y panel con las medidas del sello, los elementos y las propiedades del elegido (texto, tamaño, negrita, color y posición). "Usar para firmar" la lleva a Firmar. En Firmar y Lote, el menú "Plantilla ▾" ofrece la predeterminada, las guardadas (con la marca de la que está en uso), "Desde un archivo…" y "Crear o editar plantillas…". |
| Lote | Zona para soltar varios PDF; después, la lista de documentos con el estado de cada uno (en espera, firmando, firmado o no firmado, con el motivo) y un panel con el certificado, la esquina y la página del sello, el cargo y los detalles. La barra de avance y "Cancelar el lote" reemplazan al botón de firma mientras trabaja. |
| Historial | Encabezado con el total y la búsqueda (nombre, firmante o carpeta); una fila por firma con el documento, el firmante y la fecha, la ruta y el SHA-256 abreviado con "Copiar", una etiqueta de estado (sin cambios en verde, cambió en ámbar, no se encuentra en rojo) y las acciones Validar, carpeta y quitar. Aviso ámbar si el historial está desactivado. "Borrar historial…" pide confirmación en la misma barra. |
| Ajustes | Tarjetas en una columna centrada: documentos firmados (junto al original o carpeta fija, sufijo con un ejemplo «contrato.pdf → contrato-firmado.pdf»), sello de tiempo (TSA SINPE u otra, con la nota de que debe encadenar a la raíz nacional), historial de firmas (activado o no) y apariencia (como el sistema, claro u oscuro). El error de cada campo aparece debajo; la barra inferior tiene el estado, "Valores de fábrica", "Descartar" y "Guardar cambios", que solo se activa con cambios válidos. |
| Validar | Barra del documento (nombre, SHA-256 abreviado y "Exportar informe"), resumen, aviso para ampliar a largo plazo cuando hace falta y una tarjeta por firma con su veredicto, la hora certificada y un detalle desplegable (identificación, certificado, cadena, integridad, revocación, sellos de tiempo y cambios posteriores). |

## Interacción con el sello

| Acción | Resultado |
|---|---|
| Arrastrar el sello | Lo mueve, también de una hoja a otra; nunca sale de la página. A 6 px de una guía se alinea con ella y la guía se dibuja punteada en magenta: bordes en los márgenes de las posiciones rápidas (36 pt) y centro en el centro de la hoja. Con Alt se mueve libre. |
| Arrastrar la esquina | Cambia el tamaño manteniendo la proporción (mínimo 60 pt). |
| Doble clic en una hoja | Centra el sello en ese punto. |
| Flechas del teclado | Lo mueven 2 pt (10 pt con Mayús). |
| Posición rápida | Abajo a la derecha, abajo a la izquierda, arriba a la derecha o centrado. |
| Ctrl + rueda, pellizco en el panel táctil, Ctrl + / Ctrl − | Acerca o aleja el documento alrededor del puntero; el zoom es proporcional al gesto. Ctrl 0 ajusta al ancho. |
| Arrastrar la hoja (fuera del sello), rueda o dos dedos en el panel táctil | Mueve el documento, también hacia los lados cuando está acercado. |

## Sistema de diseño

Los *tokens* viven en `firmador-ui/src/main/resources/io/github/keynercm/firmador/ui/firmador.css`.

| Token | Valor | Uso |
|---|---|---|
| `-fd-navy-900` → `-fd-navy-700` | `#0b1f3a` → `#163a6b` | Encabezado (degradado) y barra flotante |
| `-fd-blue-600` | `#2563eb` | Acción principal, foco y selección |
| `-fd-green-600` | `#059669` | Éxito, paso completado, firma válida |
| `-fd-amber-700` | `#b45309` | Validez indeterminada |
| `-fd-red-600` | `#dc2626` | Error, firma inválida |
| `-fd-text` / `-fd-muted` | `#0f172a` / `#5b6b80` | Texto principal y secundario |
| Radios | 8 px (controles), 14 px (tarjetas), 999 px (píldoras) | |
| Espaciado | múltiplos de 4 px | |

- Íconos propios de trazo sobre una grilla de 24 px, coloreados desde CSS.
- Contraste de texto ≥ 4,5:1 (WCAG 2.2 AA); el foco del teclado siempre es visible.
- Todos los controles tienen texto accesible para lectores de pantalla.

## Verificación

`MainViewSnapshotTest` abre la ventana real, recorre el flujo y guarda capturas en `firmador-ui/build/ui-snapshots` para revisar el diseño en cada cambio. También simula el arrastre del sello con el ratón.
