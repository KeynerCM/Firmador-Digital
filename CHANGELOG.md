# Changelog

Todos los cambios relevantes de este proyecto se documentan en este archivo.

El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto usa [Versionado Semántico](https://semver.org/lang/es/).

## [Unreleased]

### Changed

- Nuevo diseño, primera parte:
  - paleta índigo, con los temas claro y oscuro revisados para que todo texto, borde de control y anillo de foco cumpla el contraste WCAG AA (una prueba lo comprueba);
  - tipografía Outfit incluida en la aplicación, con su licencia SIL Open Font License; si no carga, se usa la fuente del sistema;
  - las secciones pasan a una barra lateral, que se reduce a íconos en ventanas angostas o mientras hay un documento abierto en Firmar; en ese modo cada sección muestra su nombre al pasar el puntero y lo sigue leyendo el lector de pantalla;
  - Firmar empieza con una banda índigo con ondas y, debajo, la zona para soltar el PDF, el estado de la tarjeta y los firmados recientes;
  - sin sombras de color ni brillos; tarjetas con radio de 16 px y botones y campos de 10 px.

## [0.8.0] - 2026-12-22

Fase 6, cuarta entrega: el bloque B de endurecimiento de las auditorías de seguridad y QA. Trae un proxy opcional, solo respuestas OCSP vigentes, un aviso al cerrar con trabajo en curso, accesibilidad por teclado y pantallas HiDPI, y nombres de certificados leídos según RFC 2253, además de más pruebas, cobertura y fuzzing. El autor probó el proxy y el aviso al cerrar con el instalador de Windows, y la firma con OCSP vigente con la tarjeta. La QA manual pendiente sigue anotada en `docs/qa`.

### Added

- Proxy HTTP opcional en Ajustes > Red, apagado por defecto, para redes que no dejan salir a internet sin él. Las direcciones que traen los documentos se siguen rechazando si no son públicas: se resuelven en el equipo antes de pedirlas al proxy.
- Aviso al cerrar: si se cierra la ventana mientras hay una firma, un lote o una plantilla en curso, Firmador pregunta antes. El botón predeterminado es «Seguir esperando», así que Enter o Escape no cierran.
- Teclado y lectores de pantalla:
  - mientras se ve una capa (trabajando o «¡Documento firmado!»), el foco no se va a lo que quedó detrás;
  - Escape cierra la tarjeta de documento firmado;
  - Ctrl +, Ctrl − y Ctrl 0 funcionan en toda la ventana mientras se ve el documento;
  - los campos del editor de plantillas tienen su etiqueta para lectores de pantalla;
  - la lista del historial vuelve a recibir el foco con Tab.

### Changed

- Pantallas HiDPI:
  - las páginas se dibujan con la escala del monitor donde está la ventana y se vuelven a dibujar al cambiar de monitor;
  - la ventana se puede achicar hasta 760×500 puntos, y su tamaño inicial no pasa del área útil de la pantalla.
- `--help`, `--version` y `sello` ya no cargan la biblioteca de firma, PDFBox ni la red, que se preparan solo cuando un comando los necesita.
- Desarrollo:
  - cobertura mínima de líneas y de ramas en los ocho módulos;
  - el javadoc se revisa en cada compilación;
  - sin deprecaciones de Gradle 10, con *lockfiles* también en `build-logic`;
  - fuzzing del sello y del informe, con nueve objetivos;
  - prueba con una TSA revocada;
  - Jackson 3.3.1, BouncyCastle 1.87 en todos los módulos y acciones de GitHub actualizadas (`gradle/actions` 6.5.0, CodeQL, OSV-Scanner y la acción de SignPath).

### Fixed

- En Windows, guardar el historial o los ajustes ya no falla cuando el antivirus retiene el archivo un momento: se reintenta durante unos 2 segundos.
- Los nombres de certificados se leen según RFC 2253: un valor que Java escribe en hexadecimal (`#…`) ya no aparece tal cual como nombre del titular, los escapes `\XX` se leen como UTF-8 y un valor mal formado no se muestra a medias.
- Una llave de un tipo que Firmador no sabe usar para firmar (EdDSA, X25519) se rechaza con un mensaje claro antes de pedir el PIN, en vez de fallar después con un error técnico.
- Mensajes propios para un lector inexistente con `--slot` y para una tarjeta sin PIN inicializado.
- El texto del sello que no cabe ya no corta un emoji ni otros caracteres especiales por la mitad, y una imagen que no se puede leer da el mensaje de imagen inválida.
- Plantillas:
  - una variable mal escrita entre llaves (`{Nombre}`, `{}`) se avisa en vez de quedar escrita en el sello;
  - el texto del sello rechaza caracteres de control y de dirección;
  - las imágenes PNG deben tener su firma completa;
  - el sello mide al menos 1 punto por lado.
- Las celdas del lote y los firmados recientes ya no acumulan nodos ni escuchas al desplazarse o actualizarse.

### Security

- Solo se aceptan respuestas OCSP vigentes: una respuesta vieja reenviada por la red, que podría ocultar una revocación, se descarta y se usa la CRL. El *nonce* de OCSP y de la TSA queda como riesgo aceptado (`docs/seguridad.md`).
- La biblioteca de firma DSS pasa a 6.5.2, una versión de correcciones de seguridad. Entre otras cosas, una CRL manipulada ya no puede agotar la memoria al leerla, y una respuesta HTTP rechazada ya no deja trabada la descarga. Sus hilos nuevos, que cortan las descargas lentas, no impiden que el programa termine al cerrar la ventana.

## [0.7.0] - 2026-12-16

Fase 6, tercera entrega: endurecimiento de seguridad (fuzzing, corpus de ataques a firmas PDF, documentos grandes, borrado del PIN y firma de la librería PKCS#11), firmar desde la ventana en Linux y macOS, español e inglés, términos y condiciones en el instalador, la firma de los instaladores lista para SignPath, la guía de usuario y las correcciones de dos revisiones de auditoría de seguridad y QA. El autor probó con el instalador de Windows las funciones nuevas hasta el idioma (casos 25 a 28); la firma con PKCS#11 desde la ventana (caso 29) y las correcciones de las auditorías quedan para la QA manual con la tarjeta.

### Fixed

- El historial de firmas ya no se puede perder: al escribir nunca pasa de 4 MiB (se quitan las entradas más antiguas) y un archivo que no se puede leer se guarda aparte como `historial.json.danado-<fecha>` en lugar de reemplazarse por la firma nueva.
- Renombrar una plantilla cambiando solo mayúsculas o símbolos («Acta» → «ACTA») ya no la borra: cada nombre exacto tiene su propio archivo. Las plantillas guardadas antes se siguen leyendo, y al pasar de 200 se avisa en lugar de esconder la nueva.
- En Linux y macOS, escribir un firmado sin `--sobrescribir` ya no puede reemplazar un archivo que aparezca mientras se firma, y escribir en memorias USB o unidades de red sin movimiento atómico ya no falla.
- La línea de comandos rechaza documentos de más de 100 MiB sin cargarlos completos en memoria, igual que la ventana.
- La advertencia de contenido activo ya no se puede esquivar poniendo el JavaScript en el segundo lugar de una lista de acciones, en un campo de formulario o en un marcador: ahora se revisan todos los objetos del PDF. También advierte acciones externas (enviar datos, importar archivos, abrir otros documentos), multimedia y capas opcionales, y avisa si el documento es demasiado complejo para revisarlo entero.
- Un PDF que declara millones de páginas ya no agota la memoria al abrirlo, y las imágenes enormes se reducen al dibujar la página.
- En el informe de validación en PDF, un nombre de TSA o de emisor muy largo ya no esconde «· no válido» ni la fecha de revocación. Los caracteres que invierten la dirección del texto se quitan del informe y del sello, para que un nombre no aparente otro.
- Validar un PDF ajeno ya no puede hacer que el programa lea archivos locales o rutas de red de Windows (filtrando credenciales), consulte LDAP o FTP, se conecte a direcciones internas o descargue respuestas enormes por las direcciones que traen sus certificados: solo se consultan direcciones públicas por HTTP o HTTPS, sin redirecciones y con un tamaño máximo.
- Un sello de tiempo de una TSA revocada o vencida ya no se muestra como hora certificada.
- Esconder objetos agregados al final del archivo cerrándolos con otro `%%EOF` ya no evita la advertencia de datos después del final.
- Validar advierte cuando se agregó un sello de tiempo de documento visible, que podría tapar contenido firmado, y cuando un documento con campos llenados es demasiado largo para comparar todas sus páginas.
- Cofirmar no guarda el documento si alteraría una firma anterior (por ejemplo, en un documento certificado que no admite más firmas), y ampliar no se hace si el documento tuvo cambios sospechosos o si aparecería una firma de más.
- Los errores al firmar, ampliar o validar ya no muestran el texto técnico de la biblioteca de firma, que podía incluir rutas o datos de certificados; un certificado revocado ya no se informa como un problema de conexión.
- Con `--pkcs11` y sin `--slot` se usa el primer slot del lector; antes se pedía el slot con identificador 0, que no existe en algunos lectores. Un PIN incorrecto, una tarjeta bloqueada o retirada tienen ahora su propio mensaje, para no seguir probando hasta bloquearla.
- La librería PKCS#11 indicada con `--pkcs11` no puede estar en una ruta de red ni tener comillas o saltos de línea en su ruta; en Windows, `wintrust.dll` se carga desde la carpeta del sistema y se rechaza una librería firmada con un certificado revocado; en Linux y macOS, una librería que otros usuarios pueden modificar.
- Revisar el historial ya no demora abrir, leer la tarjeta ni firmar: corre en su propio hilo y calcula el SHA-256 de cada firmado leyéndolo por partes, sin cargarlo en memoria.
- Recorrer un documento largo con zoom ya no acumula las imágenes de todas las páginas ni de todas las miniaturas, y una página que no se pudo dibujar no se reintenta en cada desplazamiento.
- Después de un error de la tarjeta (PIN incorrecto, tarjeta retirada) hay que volver a leerla antes de firmar; antes «Firmar documento» seguía habilitado.
- Accesibilidad: los textos tenues, el marcador de página, el botón principal y la marca «Sello» cumplen el contraste WCAG AA; el foco se ve como un anillo, también sobre los botones azules, sin mover el diseño; Enter solo activa el botón de la pantalla visible; y mientras se firma o se valida no se puede cambiar de sección.
- Los filtros de archivos, el nombre del informe, «(desconocido)» y la versión de `--version` ya se traducen al inglés.
- Una plantilla con medidas casi nulas o una imagen dañada ya no producen un error interno al dibujar el sello.
- Si el diálogo de guardar devuelve un nombre sin `.pdf` y con la extensión ya existe un archivo, la ventana pregunta antes de reemplazarlo. El firmado tampoco puede reemplazar al original nombrado por un enlace.
- Un PDF con una página sin tamaño válido (ancho o alto cero) ya no termina en un error sin explicar: se rechaza indicando la página. Lo encontró el fuzzing.
- Un PDF con la estructura dañada (por ejemplo, un árbol de páginas que declara páginas que no tiene) se rechaza con el mensaje de documento ilegible en vez de un error interno de PDFBox. También lo encontró el fuzzing.
- Una página en forma de tira (enorme de ancho y casi sin alto) ya no agota la memoria al mostrarla: el límite de megapíxeles se cuenta por lado, como PDFBox reserva la imagen. Un PDF de 236 bytes bastaba para colgar la vista previa; también lo encontró el fuzzing.
- Validar ya no se puede engañar cerrando objetos agregados con el `startxref` de una revisión vieja, apuntando el `startxref` a un objeto que no es una tabla de referencias o escribiendo en una revisión objetos que su tabla no registra.
- La advertencia de sello de tiempo de documento visible también revisa las anotaciones de cada página y los sellos sin apariencia propia, y avisa si el documento tiene demasiados campos o anotaciones para revisarlos todos.
- Un sello de tiempo que la biblioteca de firma no evaluó ya no se da por válido.
- Cofirmar no guarda el documento si una firma anterior empeora (por ejemplo, de válida a indeterminada); si puede ser un problema de conexión, el mensaje lo dice. Ampliar tampoco se ofrece ni se guarda con cambios sospechosos.
- Los certificados de emisores (AIA) se descargan con un máximo de 1 MiB, y se bloquean más direcciones que no son de internet (NAT64, 6to4, Teredo, rangos de pruebas y reservados).
- El informe de validación en PDF ya no se puede colgar con un nombre de documento o una identificación enorme: se recortan, y el ajuste de líneas tarda en proporción al texto.
- La advertencia de contenido activo también detecta páginas de otros documentos (`/Ref`), archivos externos asociados, portafolios y acciones que muestran u ocultan partes; un documento grande ya no se da por «demasiado complejo» por sus números y nombres, y capas opcionales vacías no se advierten.
- El historial de firmas resiste dos ventanas o dos lecturas a la vez, guarda aparte cada archivo dañado sin perder ninguno (conserva los cinco últimos) y no se pierde al quitar una entrada de un archivo dañado.
- Las plantillas y el historial rechazan claves JSON repetidas y versiones que no son un número entero; una plantilla de más de 20 elementos se rechaza antes de leer sus imágenes.
- Renombrar una plantilla con 200 guardadas ya funciona, y los archivos de plantilla dañados no cuentan para el máximo ni esconden las buenas.
- La línea de comandos revisa si el archivo de salida ya existe antes de pedir el PIN o consultar la red; la ventana ya no menciona `--sobrescribir`.
- La ventana del PIN no queda esperando para siempre si falla, se cancela sola a los 10 minutos, borra un PIN que llega tarde y traduce «Cancelar».
- Si la tarjeta detiene un lote, hay que volver a leerla antes de firmar otra vez.
- El anillo de foco vuelve a verse en las opciones seleccionadas de Ajustes y Lote, y sobre el encabezado y la barra de zoom tiene contraste suficiente en el tema claro.
- Guardar el informe de validación pregunta antes de reemplazar un archivo, igual que al guardar un PDF, y la pregunta tiene título y el tema de la ventana.
- No se puede cambiar de sección mientras se guarda una plantilla o se revisa el historial, y una miniatura que termina de dibujarse ya no queda en blanco si la lista se movió.

### Added

- **Firmar desde la ventana en Linux y macOS**: en Ajustes > Tarjeta se elige la librería PKCS#11 del controlador de la tarjeta, y el PIN se escribe en una ventana de Firmador que avisa del bloqueo por intentos fallidos. En Windows sigue sin hacer falta configurar nada, y también se puede usar una librería PKCS#11.
- **Guía de usuario** con capturas (`docs/guia/README.md`): instalar, firmar, firmar por lotes, diseñar el sello, validar, historial, ajustes y problemas frecuentes. Las capturas se generan en las pruebas con datos ficticios. Protocolo de la **prueba de usabilidad** en `docs/qa/prueba-de-usabilidad.md`.
- **Español e inglés** (RF-10): Ajustes > Apariencia permite elegir el idioma de la ventana (como el sistema, español o inglés) y lo aplica sin reiniciar. Se traducen todas las pantallas, los mensajes de error, el informe de validación en PDF y la línea de comandos, que sigue el idioma del sistema. En inglés las fechas van en orden ISO. Una prueba falla si un texto nuevo no tiene traducción (ADR 0011).
- **Términos y condiciones en español** en el instalador: qué es el programa, la licencia, la falta de garantía, la responsabilidad de quien firma y qué datos salen del equipo. En Windows hay que aceptarlos para instalar, con los diálogos del instalador en español. `LICENSE`, `NOTICE` y los términos quedan en la carpeta de la aplicación.
- **Fuzzing con Jazzer** de la lectura y el dibujo de PDF, la validación de firmas, las plantillas, el historial y los ajustes. Las semillas corren en cada compilación y la CI busca entradas nuevas dos veces por semana (`docs/fuzzing.md`).
- Menú **Plantilla ▾** en Firmar y Lote: la predeterminada, las plantillas guardadas (marcada la que está en uso), "Desde un archivo…" y un atajo al editor. Si se edita y guarda la plantilla en uso, se toma la versión nueva.
- La plantilla elegida se recuerda y vuelve a usarse al abrir el programa, si sigue guardada.
- **Firmados recientemente** en la pantalla de inicio de Firmar: los cinco últimos documentos firmados, con su fecha, "Abrir", la carpeta y un enlace al historial. Salen del historial, así que siguen su interruptor en Ajustes.
- **Validar firma** en la tarjeta de documento firmado: abre Validar con el documento recién firmado.
- **Guías de alineación** al arrastrar el sello: sus bordes se alinean con los márgenes de las posiciones rápidas y su centro con el de la hoja, con una línea punteada mientras se arrastra. Con Alt se mueve libre.

### Security

- **Firma de los instaladores de Windows** con SignPath Foundation (amenaza T15, ADR 0010): el workflow de releases firma el `.exe` y el `.msi` cuando el proyecto esté aprobado, con aprobación manual de cada solicitud, y comprueba la firma antes de publicar. La política de firma de código está en `docs/politica-firma-de-codigo.md`.
- **Pruebas de documentos grandes** (caso crítico 5): un expediente de 500 páginas y un escaneado de 94 MiB recorren la vista previa, la firma LTA, la validación y la cofirma con 1 GiB de heap (`docs/documentos-grandes.md`).
- Firmar, ampliar y validar usan archivos temporales en lugar de la memoria para el trabajo de DSS, y los borran al terminar. Un documento de 94 MiB ya no necesita 1 GiB de heap: le bastan 640 MiB.
- Validar distingue las firmas agregadas después («Se agregaron otras firmas») de los campos de formulario llenados después. Cofirmar un documento de 500 páginas ya no dispara la comparación visual de todas las páginas: pasó de 31 s a menos de 1 s.
- **Corpus de ataques a firmas PDF** de pdf-insecurity.org (USF, ISA, SWA, *shadow* y EAA) en las pruebas (amenaza T9, `docs/ataques-pdf.md`). Encontró tres casos que Validar daba como válidos sin advertencia, corregidos en las entradas siguientes.
- Validar advierte en la tarjeta cuando se agregaron, cambiaron o quitaron anotaciones después de una firma: una anotación puede tapar o imitar el contenido firmado. Antes solo figuraba en el detalle.
- Validar advierte si el archivo tiene datos después de su final que no forman parte de ninguna revisión, que otros lectores de PDF podrían mostrar.
- En documentos de más de 10 páginas, si después de una firma se llenaron campos o se agregaron firmas, Validar compara todas las páginas con la versión firmada. Antes DSS se saltaba esa comparación y un campo llenado con otro contenido pasaba sin advertencia.
- Con PKCS#11, el PIN se borra de la memoria apenas la tarjeta inicia sesión, también si el PIN es incorrecto (amenaza T4).
- En Windows, la librería PKCS#11 indicada con `--pkcs11` solo se carga si tiene una firma Authenticode válida (amenaza T5).
- Cada release incluye su atestación de procedencia como `firmador-vX.Y.Z.intoto.jsonl`, para verificar los instaladores sin consultar a GitHub.
- La librería PKCS#11 se revisa también en su ruta real (un enlace no esconde una ruta de red ni comillas), `SystemRoot` solo se acepta si es una carpeta local, y en Linux y macOS ninguna carpeta hasta la raíz puede ser modificable por otros usuarios.
- Solo las versiones estables (`vX.Y.Z`) que están en `main` se envían a firmar, y cada release publica un único `SHA256SUMS.txt`. OSV-Scanner revisa cada semana todas las dependencias fijadas (`deps.yml`).
- El classpath de compilación usa Guava 33.8.0 (GHSA-xxph-c9ww-hj94); la 33.6.0 que sigue usando el formateador de código está revisada en `gradle/osv-scanner.toml`. La CI valida el wrapper de Gradle en un paso explícito.


## [0.6.0] - 2026-12-12

Fase 6, segunda entrega: editor visual de plantillas, pantalla de ajustes con tema oscuro e historial local de firmas, cada uno probado por el autor con el instalador de Windows.

### Added

- Editor visual de plantillas (RF-03), en la nueva sección **Plantillas**: crear, editar, duplicar, borrar, importar y exportar plantillas de sello. Los elementos (textos con variables, imágenes y líneas) se eligen, arrastran y redimensionan sobre una vista previa grande. "Usar para firmar" envía la plantilla a Firmar y Lote.
- Las plantillas del usuario se guardan en su carpeta de datos (`%APPDATA%\Firmador Digital\plantillas` en Windows).
- Pantalla de ajustes (RF-10), en la nueva sección **Ajustes**: carpeta de los firmados (junto al original o una carpeta fija), sufijo del nombre con un ejemplo en vivo, TSA (SINPE u otra) y tema claro, oscuro o como el sistema. Se aplican desde la próxima firma, sin reiniciar, y se guardan en `ajustes.properties` en la carpeta de datos.
- Tema oscuro: todos los colores de la interfaz pasan a ser tokens, con contraste de al menos 4.5:1 también en oscuro; la barra de título de la ventana acompaña el tema.
- Amenazas T26 (TSA elegida por el usuario) y T27 (archivo de ajustes alterado).
- Historial local de firmas (RF-11), en la nueva sección **Historial**: documento, firmante, fecha, ruta y SHA-256 de cada firmado (nunca el documento), con búsqueda y el estado actual del archivo (sin cambios, cambió o no se encuentra). Desde cada fila se puede validar, abrir la carpeta, copiar el SHA-256 o quitarla; el historial se puede borrar y desactivar en Ajustes. Se guarda en `historial.json` (formato `firmador-historial` v1, hasta 1000 firmas) en la carpeta de datos.
- Amenazas T28 (lo que revela el historial) y T29 (historial alterado).

### Changed

- Los mensajes que nombraban la TSA SINPE ahora hablan de la TSA configurada. Una TSA que no encadena a la raíz nacional hace fallar la firma, como antes.
- Encabezado con seis secciones; en ventanas de menos de 1100 px muestra solo el logo, para que todo quepa también con las fuentes de Linux.
- La CI reintenta la construcción de los instaladores y del SBOM cuando Maven Central limita las descargas.

## [0.5.0] - 2026-12-11

Fase 5 (validador detallado con informe, ampliación a LTA y firma por lotes), validada con la tarjeta real en GAUDI, y primer paso de la fase 6: instaladores para Windows, macOS y Linux, con el de Windows probado por el autor.

### Added

- Validador detallado (RF-08): por firma, cadena de certificados y confianza, integridad, último estado de revocación, sellos de tiempo con su TSA, hora certificada, cambios posteriores y mensajes del motor, con un veredicto como el de GAUDI.
- Informe de validación exportable en PDF legible (PDFBox, en español) y en JSON versionado (`firmador-informe-validacion` v1); `validar --informe` en la línea de comandos.
- Ampliación a PAdES-BASELINE-LTA de firmas existentes sin validez a largo plazo (RF-09), sin la tarjeta y con autoverificación: botón en Validar y comando `ampliar`.
- Firma por lotes (RF-07) con posición relativa del sello (esquina y primera o última página), avance por documento y cancelación: sección Lote y comando `lote`.
- Advertencia visible cuando un documento tuvo cambios sospechosos después de una firma.
- ADR 0008, guía de aceptación de la fase 5 y amenazas T21 a T25.
- Instaladores con jpackage (fase 6): EXE y MSI por usuario en Windows, DMG en macOS y DEB en Linux, con Java incluido, ícono propio y los lanzadores `Firmador` (ventana) y `firmador-consola` (línea de comandos). Tareas `jlinkRuntime`, `jpackageImage` y `jpackageInstaller` (ADR 0009).
- Workflow `release.yml`: construye los instaladores y, con cada etiqueta, publica el release con SHA-256, SBOM y atestación de procedencia.
- Ícono de la aplicación en la ventana y la barra de tareas.
- Advertencia de contenido activo antes de firmar (JavaScript, archivos adjuntos, acciones que abren programas y formularios XFA), en la interfaz y en `firmar`. Se detecta leyendo la estructura del PDF, sin ejecutar nada.
- Elegir dónde guardar: el documento firmado y el ampliado se guardan con el diálogo del sistema (con el nombre y la carpeta sugeridos), y el lote puede guardar en una carpeta elegida. El original nunca se reemplaza.

### Fixed

- El instalador creaba accesos directos también para `firmador-consola`, y al abrirlo salía una consola.
- Un instalador de prueba con la misma versión que el ya instalado no hacía nada (Windows Installer, error 1638). Ahora cada compilación de prueba tiene una versión propia y creciente.
- El zoom con el panel táctil saltaba un 10 % por evento: ahora es proporcional al gesto y se centra en el puntero. También hay zoom con pellizco y con Ctrl +, Ctrl − y Ctrl 0.
- Al acercar no se podía mover el documento hacia los lados; ahora se desplaza con la rueda, el panel táctil, la barra o arrastrando la hoja.

### Security

- Un error de la tarjeta (`TokenException`) detiene el lote, para que un PIN incorrecto no se reintente hasta bloquearla.
- La ampliación rechaza firmas inválidas, para no sellar en el tiempo un documento alterado.

## [0.4.0] - 2026-12-10

Fase 4: interfaz gráfica JavaFX con documento continuo, sello arrastrable entre hojas y panel guiado, validada con la tarjeta real en GAUDI.

### Added

- Interfaz gráfica JavaFX 25 (fase 4): `firmador` sin argumentos abre la ventana; con argumentos sigue la línea de comandos.
- Documento con desplazamiento continuo y miniaturas, panel guiado en cuatro pasos (documento, certificado, sello y detalles), capa de progreso y tarjeta de éxito con acciones.
- Sello directo sobre el documento: se arrastra desde cualquier parte (también entre hojas), se redimensiona desde la esquina, se ubica con doble clic, se mueve con las flechas y tiene posiciones rápidas.
- Validación con resumen y una tarjeta por firma con su veredicto.
- Puerto `PdfPreview` implementado con PDFBox, con límites ante PDF hostiles.
- Pruebas de ViewModels sin pantalla y prueba de ventana con capturas y arrastre del sello, ejecutadas en CI (Xvfb en Linux).
- ADR 0007, `docs/diseno-ux.md` y guía de aceptación de la fase 4.

### Fixed

- El sello no se podía arrastrar con el ratón: solo respondían sus píxeles opacos.
- Etiquetas que JavaFX pintaba en blanco sobre fondos transparentes.
- Las entradas de la fase 4 que faltaban en este CHANGELOG.

### Changed

- Gradle descarga primero del espejo de Maven Central de Google; la integridad la siguen garantizando las sumas SHA-256.
- La instalación de SoftHSM en CI reintenta las descargas de apt.

## [0.3.0] - 2026-12-10

Fases 2 y 3: núcleo probado sin red (PKI de prueba, firma LTA de punta a punta, PKCS#11 con SoftHSM, modelo de amenazas) y sello visible personalizable dentro de la firma, validado con la tarjeta real en GAUDI.

### Added

- Sello visible personalizable (fase 3): plantillas con textos, imágenes y líneas; variables `{nombre}`, `{cedula}`, `{fecha}`, `{cargo}`, `{motivo}` y `{lugar}` completadas con los datos del certificado.
- Render del sello a 300 ppp con Java2D y la fuente Noto Sans incluida, con prueba de imagen de referencia.
- Firma visible en nivel PAdES-BASELINE-LTA: el sello va como apariencia del campo de firma.
- Formato JSON versionado `firmador-sello` para las plantillas, leído sin enlazar clases y con plantilla predeterminada incluida.
- CLI: opciones `--sello`, `--pagina`, `--x`, `--y`, `--ancho` y `--cargo` en `firmar`, y comando `sello` (`ejemplo` y `vista-previa`).
- Selección del slot PKCS#11 con `--slot`.
- ADR 0006 y guía de aceptación de la fase 3.
- PKI de prueba en memoria (raíz, firmante, TSA y CRL) como *test fixtures* compartidos.
- Pruebas de firma PAdES-BASELINE-LTA de punta a punta sin red ni tarjeta, incluidas la falla segura (certificado revocado, vencido o sin datos de revocación) y la detección de documentos alterados.
- Prueba de integración del caso de uso de firma con los adaptadores DSS reales.
- Job de CI que prueba el adaptador PKCS#11 contra un token SoftHSM.
- Modelo de amenazas STRIDE con el estado de cada control (`docs/seguridad.md`).

### Changed

- El adaptador DSS recibe sus servicios de confianza inyectados (`DssTrustServices`) en lugar de crear las fuentes en línea por dentro.
- Gradle reintenta las descargas ante errores transitorios de los repositorios.

### Fixed

- SpotBugs no analizaba por completo el módulo de casos de uso, porque no encontraba las clases del dominio.
- La documentación de `PinSource` prometía borrar el PIN de memoria, cosa que el código no hace.

## [0.2.0] - 2026-12-10

Fase 1: motor de firma PAdES-BASELINE-LTA por línea de comandos, validado con la tarjeta real y el validador GAUDI del BCCR.

### Added

- Modelo de dominio de firma: llaves, certificados, documento PDF, solicitud de firma, puertos `SignatureToken`, `PdfSigner` y `SignatureValidator`, e informe de validación.
- Casos de uso: firmar con autoverificación (rechaza resultados inferiores a PAdES-BASELINE-LTA), listar llaves de firma vigentes y validar documentos.
- Adaptador de tarjeta sobre DSS: almacén de Windows (MSCAPI) y PKCS#11, con validación de la ruta de la librería.
- Adaptador DSS: firma PAdES con sello de tiempo de la TSA SINPE y datos LTV, y validador con la raíz nacional de Costa Rica fijada por su huella SHA-256.
- Línea de comandos `firmador` con los comandos `certificados`, `firmar` y `validar`.
- Guía de pruebas de aceptación manuales de la fase 1, con la primera firma real validada en GAUDI.
- ADR 0005: almacén de Windows como acceso predeterminado a la tarjeta y PKCS#11 como alternativa.

### Changed

- La CLI toma su versión del descriptor del módulo.
- Los avisos técnicos de DSS solo se muestran con `--depurar`.

## [0.1.0] - 2026-12-10

Fase 0: fundaciones del proyecto. Esta versión todavía no firma documentos.

### Added

- Licencia Apache 2.0 (`LICENSE` y `NOTICE`).
- Estructura multimódulo hexagonal con módulos JPMS (dominio, casos de uso, adaptadores, UI y aplicación).
- Build con Gradle 9.9.3: wrapper verificado por SHA-256, catálogo de versiones, dependencias bloqueadas y verificación de sumas de cada artefacto.
- Convenciones de calidad: `-Xlint:all -Werror`, Error Prone, SpotBugs con Find Security Bugs, Spotless, JUnit, JaCoCo (80 % en el núcleo) y reglas ArchUnit.
- Modelo de dominio inicial: niveles PAdES Baseline, con LTA como mínimo aceptado.
- Documentación: README, guía de contribución, política de seguridad, código de conducta y ADR 0001–0004.
- CI en GitHub Actions: build multiplataforma, CodeQL, revisión de dependencias, OpenSSF Scorecard y Dependabot.

[Unreleased]: https://github.com/KeynerCM/Firmador-Digital/compare/v0.8.0...dev
[0.8.0]: https://github.com/KeynerCM/Firmador-Digital/compare/v0.7.0...v0.8.0
[0.7.0]: https://github.com/KeynerCM/Firmador-Digital/compare/v0.6.0...v0.7.0
[0.6.0]: https://github.com/KeynerCM/Firmador-Digital/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/KeynerCM/Firmador-Digital/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/KeynerCM/Firmador-Digital/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/KeynerCM/Firmador-Digital/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/KeynerCM/Firmador-Digital/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/KeynerCM/Firmador-Digital/releases/tag/v0.1.0
