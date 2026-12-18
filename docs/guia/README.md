# Guía de usuario de Firmador Digital

Firmador Digital firma documentos PDF con su tarjeta de firma digital de Costa Rica, con un sello visible si usted lo quiere, y valida las firmas de documentos que recibe. Sus documentos nunca salen de su equipo.

Las imágenes de esta guía usan datos ficticios.

**Contenido**

1. [Antes de empezar](#1-antes-de-empezar)
2. [Instalar](#2-instalar)
3. [Firmar un documento](#3-firmar-un-documento)
4. [Firmar varios documentos a la vez](#4-firmar-varios-documentos-a-la-vez)
5. [Diseñar su sello](#5-diseñar-su-sello)
6. [Validar un documento firmado](#6-validar-un-documento-firmado)
7. [Historial](#7-historial)
8. [Ajustes](#8-ajustes)
9. [Problemas frecuentes](#9-problemas-frecuentes)

## 1. Antes de empezar

Necesita:

- **Su tarjeta de firma digital** y un **lector de tarjetas**.
- **El controlador de la tarjeta** (middleware), que se descarga del sitio de Soporte Firma Digital del BCCR. Instálelo antes que Firmador y reinicie el equipo si se lo pide.
- **Conexión a internet** al firmar: cada firma lleva un sello de tiempo de la TSA del SINPE y los datos para comprobar que su certificado está vigente.
- **Windows 10 u 11, Linux o macOS.** En Windows no hay que configurar nada: se usa el almacén de certificados. En Linux y macOS, elija una vez la librería PKCS#11 que instaló el controlador del BCCR en **Ajustes > Tarjeta** (ver la [sección 8](#8-ajustes)); el PIN se escribe en una ventana de Firmador.

## 2. Instalar

1. Descargue `Firmador-X.Y.Z.exe` de la página de [versiones](https://github.com/KeynerCM/Firmador-Digital/releases).
2. Ábralo. Si Windows muestra «Windows protegió su PC», elija **Más información** y **Ejecutar de todas formas**. Pasa mientras el instalador no tenga firma de código; puede comprobar que el archivo es el original con su SHA-256 (ver el [README](../../README.md#instalar)).
3. Lea los **términos y condiciones**, marque **Acepto** y siga los pasos. Puede elegir la carpeta y si quiere accesos directos en el escritorio y el menú Inicio.

Se instala solo para su usuario: no pide permisos de administrador. Para desinstalarlo, use **Configuración > Aplicaciones** de Windows.

## 3. Firmar un documento

![Pantalla de inicio de Firmar](img/01-inicio.png)

1. **Abra el PDF:** arrástrelo a la ventana o use **Elegir un PDF…**. Debajo aparecen los últimos documentos que firmó.
2. **Lea la tarjeta:** con la tarjeta en el lector, pulse **Leer tarjeta**. Aparece su nombre y la vigencia del certificado.
3. **Ubique el sello** (si quiere uno visible):
   - arrástrelo sobre la página, también a otra hoja; al arrastrarlo se alinea con los márgenes y el centro, y con **Alt** queda libre;
   - cámbielo de tamaño desde la esquina, o haga doble clic donde lo quiera;
   - o use los botones de **Posición rápida**;
   - si quiere, escriba su cargo, el motivo y el lugar.

   Si no quiere sello visible, desmarque **Mostrar un sello visible**: la firma queda igual de válida.
4. Pulse **Firmar documento**, elija dónde guardar el firmado y escriba su **PIN**. En Windows, sin una librería elegida en Ajustes, el PIN se escribe en la ventana del controlador de la tarjeta y Firmador nunca lo ve; con una librería PKCS#11 elegida (en Linux y macOS siempre), se escribe en una ventana de Firmador, que lo borra de la memoria apenas la tarjeta inicia sesión.

![Documento abierto con la tarjeta leída y el sello](img/02-firmar.png)

Al terminar, Firmador comprueba la firma antes de guardarla: solo guarda el documento si la firma es válida a largo plazo (PAdES-BASELINE-LTA). El original nunca se reemplaza.

![Documento firmado](img/03-firmado.png)

Desde ahí puede abrir el documento firmado, ver la carpeta, **validar la firma** o firmar otro.

> **Antes de firmar, lea el documento completo.** Una firma digital vale lo mismo que una firma a mano. Si Firmador le avisa que el PDF tiene contenido activo (por ejemplo, JavaScript), firme solo si confía en quien se lo envió.

## 4. Firmar varios documentos a la vez

En **Lote** puede firmar muchos PDF con el mismo sello, en la misma posición y con un solo PIN.

1. Arrastre los PDF a la ventana o use **Elegir los PDF…** (después, **Agregar PDF…** suma más).
2. Lea la tarjeta y elija la esquina y la página del sello. La posición se adapta al tamaño de cada hoja.
3. Pulse **Firmar N documentos**.

![Lote con dos documentos firmados y uno con error](img/04-lote.png)

Cada fila dice si se firmó y con qué nombre se guardó, o por qué no. Si un documento falla, se sigue con el siguiente; si la tarjeta falla, el lote se detiene para no bloquear su PIN. Puede cancelarlo en cualquier momento: el documento en curso termina y los demás quedan sin firmar.

## 5. Diseñar su sello

En **Plantillas** diseña sellos con su nombre, cargo, logo o firma escaneada.

![Editor de plantillas](img/05-plantillas.png)

- **Nueva** crea una plantilla; **Texto**, **Imagen…** y **Línea** agregan elementos.
- Arrastre los elementos en la vista previa o ajuste sus medidas a la derecha.
- En los textos puede usar variables que se llenan al firmar: `{nombre}`, `{cedula}`, `{cargo}`, `{fecha}`, `{motivo}` y `{lugar}`.
- **Guardar** la conserva en su equipo; **Usar para firmar** la deja elegida en Firmar y en Lote. También se elige en el menú **Plantilla ▾** de esas pantallas, y la última que usó se recuerda.
- **Exportar…** e **Importar…** sirven para compartir una plantilla con otras personas.

## 6. Validar un documento firmado

En **Validar** abra un PDF firmado. Para cada firma verá quién firmó, cuándo, si el documento cambió después y si la firma conserva su validez a largo plazo.

![Validación con una firma sin validez a largo plazo](img/06-validar-sin-lta.png)

- **Verde:** firma válida a largo plazo.
- **Naranja:** firma válida, pero sin garantía en el tiempo (por ejemplo, sin sello de tiempo). Con **Ampliar a largo plazo** Firmador le agrega sellos de tiempo y datos de validación, sin usar su tarjeta, y guarda una copia con el sufijo `-lta`. El original no cambia.
- **Rojo:** firma inválida.
- **«Atención…»:** el documento tuvo cambios después de esa firma que pueden alterar lo que se ve (por ejemplo, un comentario o un cuadro de texto encima del contenido). Revise el detalle.

![Detalle de una firma válida a largo plazo](img/07-validar-detalle.png)

**Ver detalle** muestra el certificado, la cadena de confianza, la revocación, los sellos de tiempo y los cambios posteriores. **Exportar informe** lo guarda en PDF (para leer o imprimir) o en JSON (para otros programas).

El informe es una validación técnica. Para efectos oficiales, el documento también puede verificarse en el validador del BCCR.

## 7. Historial

**Historial** muestra cada firma que hizo con Firmador: el documento, la fecha, dónde se guardó y su SHA-256. Al abrirlo revisa cada archivo y le avisa si cambió después de firmarlo (por ejemplo, porque alguien más lo firmó) o si ya no está en esa ruta.

![Historial de firmas](img/08-historial.png)

Desde cada fila puede validar el documento, abrir su carpeta o quitarlo del historial. El historial nunca guarda el documento, solo esos datos, y queda solo en su equipo. Puede borrarlo completo con **Borrar historial…** y desactivarlo en Ajustes.

## 8. Ajustes

![Ajustes](img/09-ajustes.png)

- **Documentos firmados:** junto al original o en una carpeta fija, y el sufijo del nombre (por defecto, `-firmado`). Si el nombre ya existe, se agrega « (2)», « (3)»…; nunca se reemplaza un archivo.
- **Sello de tiempo:** la TSA del SINPE (recomendada) u otra. Cualquier otra tiene que estar reconocida por la raíz nacional de Costa Rica; si no, la firma no se guarda.
- **Red:** si su institución no deja salir a internet sin proxy, active **Conectarse por un servidor proxy** y escriba el servidor y el puerto que le indique su departamento de informática (por ejemplo, `proxy.empresa.cr` y `8080`). Viene apagado. No se admiten proxies que pidan usuario y contraseña.
- **Historial de firmas:** si se anota cada firma.
- **Tarjeta:** en Windows no hace falta tocarla. En Linux y macOS, **Elegir librería…** y busque la librería PKCS#11 del controlador del BCCR (en Windows también se puede usar, por ejemplo `idoPKCS.dll`). Con una librería elegida, el PIN se pide en una ventana de Firmador, que avisa que la tarjeta se bloquea tras varios intentos fallidos.

  ![Ajustes: tarjeta](img/10-ajustes-tarjeta.png)

- **Apariencia:** tema claro, oscuro o como el sistema, e **idioma** (español, inglés o como el sistema). El idioma cambia al guardar, sin reiniciar.

Los cambios se aplican desde la próxima firma; **Valores de fábrica** vuelve a los originales.

## 9. Problemas frecuentes

| Problema | Qué hacer |
|---|---|
| «Para firmar en este sistema, elija la librería PKCS#11…» | En Linux y macOS, elija en **Ajustes > Tarjeta** la librería que instaló el controlador del BCCR. |
| «El PIN es incorrecto» o «La tarjeta está bloqueada» | Revise el PIN antes de volver a intentar: tras varios intentos fallidos la tarjeta se bloquea y hay que desbloquearla en la oficina donde la obtuvo. |
| «No se encontraron certificados de firma vigentes» | Revise que el lector esté conectado y la tarjeta insertada, que el controlador del BCCR esté instalado y que su certificado esté vigente. Luego pulse **Volver a leer la tarjeta**. |
| No aparece la ventana del PIN | Puede haber quedado detrás de Firmador: búsquela en la barra de tareas. |
| «No se pudo obtener el sello de tiempo…» | Revise la conexión a internet e intente de nuevo. Si cambió la TSA en Ajustes, vuelva a la TSA del SINPE. Si su red obliga a usar proxy, actívelo en **Ajustes > Red**. |
| «El documento está protegido con contraseña» | Quite la protección del PDF antes de firmarlo. |
| El PDF supera 100 MiB | Firmador acepta documentos de hasta 100 MiB. Reduzca el tamaño (por ejemplo, escaneando con menos resolución). |
| Windows advierte al instalar | Vea el [paso 2 de Instalar](#2-instalar). |
| Bloqueó el PIN | Firmador no puede desbloquearlo: acuda a su entidad emisora o a la oficina donde obtuvo la tarjeta. |

Para reportar un problema o pedir una mejora, use [Issues](https://github.com/KeynerCM/Firmador-Digital/issues). Si encontró una vulnerabilidad de seguridad, siga [SECURITY.md](../../SECURITY.md).
