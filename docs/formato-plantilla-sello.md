# Formato de plantilla de sello (`firmador-sello`, versión 1)

Una plantilla describe el sello visible de una firma: su tamaño y los elementos que se dibujan, en orden. Es un archivo JSON en UTF-8 de hasta 8 MiB, con las imágenes incrustadas en Base64, así que una plantilla es un solo archivo fácil de compartir.

## Medidas

Todas las medidas están en **puntos tipográficos** (1 pt = 1/72 de pulgada ≈ 0,353 mm), con origen en la **esquina superior izquierda** del sello. El sello mide como máximo 600 × 600 pt y tiene de 1 a 20 elementos. Ningún elemento puede salirse del sello.

Al firmar, el sello se coloca con un ancho en la página y el alto se calcula a partir de la proporción `ancho / alto` de la plantilla.

## Estructura

```json
{
  "formato": "firmador-sello",
  "version": 1,
  "nombre": "Presidencia",
  "ancho": 240,
  "alto": 110,
  "elementos": [
    { "tipo": "imagen", "x": 4, "y": 30, "ancho": 90, "alto": 50, "datos": "iVBORw0KGgo..." },
    { "tipo": "linea", "x": 100, "y": 5, "ancho": 1.5, "alto": 100, "color": "#2E75B6" },
    { "tipo": "texto", "x": 108, "y": 52, "ancho": 130, "alto": 10,
      "texto": "firmado digitalmente", "tamano": 6, "negrita": false, "color": "#555555" },
    { "tipo": "texto", "x": 108, "y": 64, "ancho": 130, "alto": 14,
      "texto": "{nombre}", "tamano": 8.5, "negrita": true, "color": "#333333" }
  ]
}
```

| Campo | Tipo | Descripción |
|---|---|---|
| `formato` | texto | Siempre `"firmador-sello"`. |
| `version` | número | Versión del formato; hoy, `1`. |
| `nombre` | texto | Nombre para mostrar (1 a 80 caracteres). |
| `ancho`, `alto` | número | Tamaño del sello en puntos. |
| `elementos` | lista | Elementos, dibujados en orden (los últimos quedan encima). |

### Elementos

Todos llevan `tipo`, `x`, `y`, `ancho` y `alto`.

| `tipo` | Campos adicionales | Notas |
|---|---|---|
| `texto` | `texto`, `tamano` (puntos, hasta 72), `negrita` (true/false), `color` (`#RRGGBB`) | Una línea. Si no cabe en su ancho, la letra se reduce hasta el 60 % y luego se corta con "…". |
| `imagen` | `datos`: PNG o JPEG en Base64 | Hasta 2 MiB y 4096 px por lado. Se escala sin deformarse y se centra en su caja. Use PNG con fondo transparente para firmas escaneadas. |
| `linea` | `color` (`#RRGGBB`) | Rectángulo relleno; sirve como separador o barra. |

### Variables de texto

| Variable | Valor |
|---|---|
| `{nombre}` | Nombre del titular del certificado, con mayúsculas iniciales y sin "(FIRMA)". |
| `{cedula}` | Cédula del titular tomada del certificado (por ejemplo `1-0234-0567`). |
| `{fecha}` | Fecha y hora local de la firma (`dd/MM/aaaa HH:mm`). La hora con valor legal es la del sello de tiempo, que va dentro de la firma. |
| `{cargo}` | Cargo indicado al firmar (`--cargo`). |
| `{motivo}`, `{lugar}` | Motivo y lugar indicados al firmar. |

Una variable sin valor se reemplaza por texto vacío. Una variable desconocida invalida la plantilla.

## Reglas de seguridad

- Se rechazan los campos desconocidos en cualquier nivel: el archivo se lee como árbol JSON y se valida campo por campo, sin deserializar clases.
- Se rechazan las versiones de formato que no se conocen, en lugar de interpretarlas a medias.
- Las imágenes se validan por firma de archivo (PNG o JPEG), tamaño en bytes y dimensiones, antes de decodificarlas.

## Compatibilidad

Una versión nueva del formato solo se crea si cambia el significado de un campo existente. La aplicación seguirá leyendo las versiones anteriores, y `version` indica qué reglas aplicar.
