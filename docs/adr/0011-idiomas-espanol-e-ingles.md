# 0011. Idiomas español e inglés, con el texto en español como clave

- **Estado:** aceptada
- **Fecha:** 2026-12-14

## Contexto y problema

RF-10 pide elegir el idioma de la interfaz: español (el predeterminado) o inglés. Hasta ahora unos 630 textos estaban escritos en español directamente en el código, repartidos en todos los módulos: los de la interfaz y la línea de comandos, y también los mensajes de error del dominio, los casos de uso y los adaptadores, que la interfaz muestra tal cual. El informe de validación en PDF también se arma con textos fijos.

Hacía falta:

- traducirlos sin perder la legibilidad del código;
- que un texto nuevo sin traducir no pase desapercibido;
- que la arquitectura hexagonal y los módulos JPMS sigan igual.

## Opciones consideradas

| Opción | A favor | En contra |
|---|---|---|
| **Texto en español como clave** (como gettext): `tr("Firmar documento")` | El código se sigue leyendo en español; agregar un texto es escribirlo; si falta la traducción, se ve el español | Las claves son largas y cambiar un texto en español obliga a actualizar su traducción |
| Claves simbólicas (`sign.button.document`) en dos archivos | Es lo habitual en Java | El código deja de mostrar el texto; hay que mantener dos archivos con las mismas claves; unas 630 claves nuevas |
| Excepciones con códigos y traducción solo en la interfaz | El dominio no conoce idiomas | Hay que rehacer todas las excepciones y la línea de comandos igual necesita traducir |

## Decisión

1. **`Translator` y `Language` en el dominio** (`io.github.keynercm.firmador.domain.i18n`, sin dependencias):
   - el idioma actual es uno solo para todo el programa;
   - en español se usa el texto del código tal cual;
   - en inglés se busca en el `messages_en.properties` del módulo y, si no está, se muestra el español;
   - los textos con datos usan `String.format` (`%s`, `%d`) con la configuración regional del idioma.
2. **Cada módulo tiene su clase `Texts`** con `tr("…")`. En un módulo JPMS, `ResourceBundle` solo encuentra los archivos del módulo que lo llama, así que cada uno carga el suyo. Las descripciones de los enum se marcan con `translatable("…")` y se traducen al leerlas con `translate(…)`, para que no queden fijas en el idioma con el que se cargó la clase. Lo mismo pasa con las fechas: el formato (`dd/MM/yyyy` o `yyyy-MM-dd`) se lee del idioma en cada uso.
3. **`TranslationsTest`** lee el código fuente de todos los módulos y falla si:
   - un `tr(…)` no recibe un literal;
   - a un texto le falta su traducción;
   - una traducción ya no se usa;
   - los datos (`%s`, `%d`) del español y del inglés no coinciden.
4. **Ventana:** el idioma se elige en Ajustes > Apariencia: *Como el sistema* (español si el sistema está en español; si no, inglés), *Español* o *English*. Se guarda en `ajustes.properties` (`idioma`). Al guardar uno distinto, la ventana se vuelve a armar en el idioma nuevo y vuelve a mostrar Ajustes; los textos propios de JavaFX (por ejemplo, los nombres de colores) cambian al reabrir el programa.
5. **Línea de comandos:** usa el idioma del sistema, porque no lee los ajustes. Su ayuda sale de un archivo de picocli (`cli_es` y `cli_en`):
   - en español, las descripciones siguen en las anotaciones y el archivo solo traduce los títulos que picocli trae en inglés;
   - en inglés, todo sale del archivo, y `CliHelpTest` revisa que no falte ninguna descripción.
6. **No se traduce lo que es un formato o va dentro del documento:**
   - los nombres de los comandos y las opciones (`firmar`, `--salida`);
   - las claves del JSON del informe y de las plantillas;
   - el sello predeterminado («Firmado digitalmente por…»), que va dentro del PDF firmado;
   - el instalador, con los diálogos y los términos en español (ADR 0010).

## Consecuencias

- ✅ El programa completo, incluidos los errores y el informe en PDF, se puede usar en inglés.
- ✅ Un texto nuevo sin traducción hace fallar la compilación, en lugar de aparecer en español en la versión inglesa.
- ✅ Las fechas en inglés usan el orden ISO (`2026-12-14`), que no se confunde con el estadounidense.
- ⚠️ Cambiar un texto en español obliga a cambiar su clave en `messages_en.properties`; la prueba lo recuerda.
- ⚠️ Los mensajes que vienen de EU DSS (errores y advertencias técnicas de la validación) y los errores de sintaxis de picocli se muestran como los entregan las bibliotecas, en inglés.
- ⚠️ Los mensajes de estado ya mostrados quedan en el idioma anterior hasta la siguiente acción.
