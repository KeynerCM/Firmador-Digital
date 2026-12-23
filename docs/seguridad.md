# Modelo de amenazas

- **Versión:** fase 6 (diciembre de 2026), tras la segunda revisión de la auditoría de seguridad
- **Método:** STRIDE sobre el diagrama de flujo de datos, revisado en cada versión mayor y cuando cambia una frontera de confianza.

## Alcance

Aplicación de escritorio (interfaz JavaFX y línea de comandos) que firma PDF con la tarjeta de firma digital de Costa Rica, de a uno o por lotes, valida firmas con informe exportable y amplía a largo plazo firmas existentes. Más adelante tendrá editor de PDF. No hay servidor propio, cuentas ni telemetría.

## Activos

| Activo | Por qué importa |
|---|---|
| Llave privada de firma | Firmar en nombre de la persona tiene efecto legal (Ley 8454). Vive en la tarjeta y nunca sale de ella. |
| PIN de la tarjeta | Desbloquea la llave. Tres intentos fallidos bloquean la tarjeta. |
| Documento a firmar | Puede contener información confidencial; lo que se firma debe ser exactamente lo que se vio. |
| Integridad y validez de la firma | Una firma que parece válida sin serlo, o sin validez a largo plazo, perjudica al firmante y a quien confía en ella. |
| Anclas de confianza | Si se reemplaza la raíz, se aceptarían firmas falsas. |
| Cadena de suministro | Una dependencia o un instalador alterado compromete todo lo anterior. |

## Diagrama de flujo de datos

```mermaid
flowchart LR
  subgraph usuario [Equipo del usuario]
    U((Usuario)) -->|PDF, opciones| CLI[firmador: interfaz y CLI]
    CLI --> UC[Casos de uso]
    UC --> DSS[Adaptador DSS]
    UC --> TOK[Adaptador de tarjeta]
    TOK -->|datos a firmar| MW[Middleware / minidriver]
    MW -->|APDU| CARD[(Tarjeta)]
    MW -. PIN .- U
    DSS -->|PDF firmado| FS[(Disco)]
  end
  subgraph internet [Internet]
    TSA[TSA SINPE]
    PKI[OCSP / CRL / AIA del BCCR y MICITT]
  end
  DSS -->|hash RFC 3161| TSA
  DSS -->|consultas de revocación| PKI
```

**Fronteras de confianza:**

1. Entre el archivo PDF (entrada no confiable) y el proceso.
2. Entre el proceso y el middleware de la tarjeta (librería nativa de terceros).
3. Entre el equipo e internet (TSA y servicios de revocación).
4. Entre el código fuente y el binario distribuido (build y release).

## Análisis STRIDE

| # | Amenaza | Categoría | Control | Estado y evidencia |
|---|---|---|---|---|
| T1 | Firma sin sello de tiempo ni datos de validación, que pierde validez al vencer el certificado | Integridad / repudio | Nivel mínimo PAdES-BASELINE-LTA, falla segura y autoverificación de la firma nueva (ADR 0003) | ✅ `SignDocumentUseCaseTest`, `DssPadesSignerLtaTest`, `SigningPipelineIntegrationTest`; aceptación manual en GAUDI |
| T2 | Firmar con un certificado revocado, vencido o sin poder comprobar su estado | Suplantación | El verificador de firma convierte revocación, vencimiento y falta de datos de revocación en errores | ✅ `DssPadesSignerLtaTest` (revocado, vencido, sin revocación) |
| T3 | Usar el certificado de autenticación en lugar del de firma | Repudio | Solo se aceptan llaves con *non-repudiation*; el caso de uso lo exige antes de tocar la tarjeta | ✅ `ListSigningKeysUseCaseTest`, `SignDocumentUseCaseTest`, `DssSignatureTokenTest` |
| T4 | Captura o filtración del PIN | Divulgación | En Windows el PIN lo pide el sistema o el middleware (ADR 0005); con PKCS#11 se lee sin eco, no se guarda ni se registra, y el arreglo se llena de ceros apenas termina el inicio de sesión con la tarjeta, haya funcionado o no (SunPKCS11 borra su propia copia) En la ventana con una librería PKCS#11 elegida en Ajustes (Linux, macOS o Windows), el PIN se escribe en una ventana de Firmador: se copia del campo carácter por carácter sin crear un `String`, el campo se vacía al instante y el arreglo se borra como en la línea de comandos; el texto interno de JavaFX no se puede llenar de ceros, el límite de pedirlo en una ventana propia | ✅ `WipingPinTest` y `Pkcs11SoftHsmIntegrationTest` en la CI |
| T5 | Carga de una librería PKCS#11 plantada (*DLL hijacking*) | Elevación | Solo rutas absolutas de este equipo (nunca de red, que entregarían las credenciales de Windows) a archivos existentes cuyo nombre real es de librería (`.dll`, `.dylib`, `.so[.N]`), sin comillas ni caracteres de control que inyecten opciones en la configuración de SunPKCS11. En Windows, además, el archivo real debe tener una firma Authenticode incrustada y válida (`WinVerifyTrust` por FFM desde `System32`, sin descargas; un certificado que consta como revocado en la caché de Windows se rechaza); en Linux y macOS no puede ser modificable por el grupo ni por otros usuarios. Si no, no se carga. La `idoPKCS.dll` de la tarjeta está firmada por su fabricante. En Linux y macOS no se comprueba firma | ✅ `Pkcs11LibraryTest` y `AuthenticodeTest` (firmada, sin firma y alterada) |
| T6 | Raíz de confianza reemplazada o alterada | Suplantación | Raíz nacional empaquetada y fijada por SHA-256, cotejada con dos fuentes oficiales | ✅ `TrustAnchorsTest` |
| T7 | Respuesta de TSA u OCSP falsificada (por ejemplo, por HTTP), o direcciones de un documento ajeno usadas para atacar el equipo o la red (AIA, CRL y OCSP con `file://`, `ldap://`, `ftp://`, redes internas o respuestas enormes) | Suplantación / integridad / divulgación / denegación de servicio | Los sellos y las respuestas OCSP/CRL están firmados; DSS los valida contra la raíz. Las direcciones que vienen de los documentos solo se consultan por HTTP/HTTPS a direcciones públicas (el filtro está en la resolución de nombres de la propia conexión), sin redirecciones y con respuestas de 1 MiB como máximo (32 MiB las CRL); un sello de tiempo de una TSA revocada o vencida no se muestra como hora certificada; una respuesta OCSP vencida (pasado su `nextUpdate`) se descarta | ✅ `signatureFromAnotherPkiIsNotTrusted`, `SafeNetworkTest`, `CurrentOcspSourceTest` |
| T8 | Documento alterado después de firmarlo | Integridad | El validador detecta el cambio en el rango firmado (`TOTAL_FAILED`) | ✅ `detectsADocumentModifiedAfterSigning` |
| T9 | *Shadow attacks* y guardados incrementales maliciosos (se firma o valida algo distinto de lo que se ve) | Integridad | DSS analiza las modificaciones posteriores a la firma; la interfaz muestra las páginas renderizadas desde los mismos bytes que se firman | ✅ Vista previa con PDFBox; ✅ advertencia de contenido activo antes de firmar (JavaScript, adjuntos, acciones de inicio, XFA, acciones externas, multimedia y capas opcionales), buscada en todos los objetos alcanzables del PDF —también en campos, marcadores y en cada acción de una lista `/Next`— con un tope que, si se alcanza, se informa como revisión incompleta, `PdfBoxContentInspectorTest`; ✅ corpus de pdf-insecurity.org (USF, ISA, SWA, *shadow* y EAA), `PdfInsecurityCorpusTest` ([ataques-pdf.md](ataques-pdf.md)) |
| T10 | PDF hostil que agota memoria o cuelga el proceso | Denegación de servicio | Límite de 100 MiB y validación de la cabecera antes de procesar; las páginas sin un tamaño válido se rechazan con un mensaje. Al firmar, ampliar y validar, DSS trabaja con archivos temporales que se borran al terminar: un documento de 94 MiB completa el flujo con 640 MiB de heap | ✅ `PdfDocumentTest`, `PdfBoxPreviewTest`, `LargeDocumentsIntegrationTest`, `TemporaryFilesTest` ([documentos-grandes.md](documentos-grandes.md)); ✅ fuzzing con Jazzer de la lectura, el dibujo y la validación (`PdfParsingFuzzTest`, `SignatureValidationFuzzTest`, [fuzzing.md](fuzzing.md)) |
| T11 | Sobrescritura o corrupción del archivo de salida | Integridad | Escritura atómica; nunca sobrescribe sin `--sobrescribir`: sin permiso, el temporal se enlaza con el nombre final, lo que falla si el archivo existe también en Linux y macOS (mover con `ATOMIC_MOVE` lo reemplazaría). El original se reconoce también por enlaces y mayúsculas, y la ventana pregunta antes de reemplazar si se agregó la extensión `.pdf` después del diálogo | ✅ `OutputFilesTest`, `SameFileTest` |
| T12 | Trazas o registros que exponen rutas, cédulas o detalles internos | Divulgación | Errores sin trazas y sin el texto técnico de DSS; las causas solo con `--depurar`; DSS solo registra errores por defecto | ✅ `FirmadorCliTest` |
| T13 | Dependencia comprometida o sustituida | Integridad (cadena de suministro) | Versiones bloqueadas, sumas SHA-256 de cada artefacto, wrapper verificado, Dependabot, revisión de dependencias, CodeQL | ✅ CI |
| T14 | Workflow de CI abusado para obtener secretos o permisos | Elevación | Acciones fijadas por SHA, permisos mínimos, `persist-credentials: false`, sin `pull_request_target` | ✅ `.github/workflows`, OpenSSF Scorecard |
| T16 | Plantilla de sello manipulada para atacar el lector JSON (gadgets de deserialización, archivos enormes) | Manipulación / denegación de servicio | Lectura como árbol JSON sin enlace de clases, campos y versiones desconocidos rechazados, límite de 8 MiB | ✅ `StampTemplateJsonTest`, `JsonFilesFuzzTest` |
| T17 | Imagen del sello manipulada (bomba de descompresión, formato engañoso) | Denegación de servicio | Firma de archivo PNG/JPEG, máximo 2 MiB y 4096 px por lado, comprobados antes de decodificar; solo lectores de PNG y JPEG, dimensiones positivas, errores de decodificación como mensaje y sello de al menos un píxel | ✅ `StampModelTest`, `Java2dStampRendererTest` |
| T18 | El sello visible contradice la firma (por ejemplo, otro nombre o una fecha falsa) | Repudio | El nombre y la cédula salen del certificado, no los escribe el usuario; la fecha con valor legal es la del sello de tiempo y la muestra el validador | ✅ `SignDocumentUseCaseTest`; ⚠️ `{cargo}` lo indica el firmante |
| T19 | PDF hostil abierto en la vista previa (agotar memoria o disco) | Denegación de servicio | Caché en archivos temporales, escala máxima del 400 % y límite de 32 megapíxeles por página, contados por lado como los reserva PDFBox (una página en tira ya no lo burla); las páginas se cuentan recorriendo el árbol, hasta 10 000, sin fiarse de `/Count`; las imágenes se submuestrean al dibujar; PDF con contraseña rechazados | ✅ `PdfBoxPreviewTest`, `PdfParsingFuzzTest` |
| T20 | La interfaz se bloquea o usa una llave distinta de la elegida | Integridad | Trabajo lento fuera del hilo de la interfaz; antes de firmar se vuelve a leer la tarjeta y se exige el mismo certificado | ✅ `SignViewModelTest` |
| T21 | Un lote reintenta un PIN incorrecto documento tras documento hasta bloquear la tarjeta | Denegación de servicio | Los errores de la tarjeta (`TokenException`) detienen el lote; los documentos restantes no se intentan (ADR 0008) | ✅ `SignBatchUseCaseTest`, `BatchViewModelTest` |
| T22 | Ampliar a LTA «lava» una firma inválida o un documento alterado con un sello de tiempo nuevo | Integridad / repudio | Se rechaza si alguna firma es `TOTAL_FAILED`; el resultado se valida y se descarta si alguna firma no queda LTA válida | ✅ `ExtendToLongTermUseCaseTest`, `DssPadesExtenderTest` |
| T23 | Textos del PDF validado (nombres, mensajes) manipulados para engañar en el informe o romperlo | Manipulación | Se quitan los caracteres de control, de formato y de dirección del texto (U+202A–U+202E, U+2066–U+2069), también en el sello; cada texto externo se recorta por separado antes de componer la línea, para que un nombre largo nunca se lleve «· no válido» o la fecha de revocación; los controles de JavaFX no interpretan marcado | ✅ `PdfValidationReportExporterTest` |
| T24 | Informe que muestra como válida una firma cuyo documento cambió después de forma sospechosa | Integridad | Se advierten siempre, aunque el resultado global sea válido: los cambios no clasificados, las diferencias visuales, las anotaciones agregadas o cambiadas, los sellos de tiempo de documento visibles y los datos después del final del archivo (el archivo debe terminar exactamente en su última revisión: `startxref`, un desplazamiento válido y `%%EOF`). Con campos llenados después, la comparación visual cubre todas las páginas, no solo las 10 que DSS compara por omisión, hasta 1000; más allá se advierte que no se pudo comparar. Las firmas agregadas después se informan aparte y no la necesitan. Cofirmar no guarda el documento si una firma anterior desaparece, se invalida o suma cambios sospechosos, y ampliar no se hace sobre un documento con cambios sospechosos | ✅ `SignatureDetailsTest`, `DssValidationDetailsTest`, `PdfValidationReportExporterTest`, `PdfInsecurityCorpusTest`, `TrailingDataTest`, `LaterChangeMappingTest`, `VisibleDocumentTimestampsTest`, `SignDocumentUseCaseTest`, `ExtendToLongTermUseCaseTest` |
| T25 | Un lote reemplaza archivos o vuelve a firmar resultados anteriores | Integridad | Nombres libres (`-firmado (2).pdf`), escritura atómica sin reemplazo y carpetas sin los `-firmado` | ✅ `OutputFilesTest`, `Phase5IntegrationTest` |
| T26 | El usuario elige en Ajustes una TSA falsa o no reconocida para fechar firmas a conveniencia | Suplantación / repudio | Solo direcciones `http`/`https` con servidor, sin usuario ni fragmento; el sello de cualquier TSA se valida contra la raíz nacional y, si no encadena, la autoverificación rechaza la firma y no se guarda nada (ADR 0003) | ✅ `DssPadesSignerLtaTest`, `DssTrustServicesTest`, `SettingsTest` |
| T27 | Archivo de ajustes alterado para escribir fuera de la carpeta o romper el inicio | Manipulación / denegación de servicio | Se leen como máximo 64 KiB; cada valor se valida y, si no sirve, se usa el de fábrica; el sufijo no admite separadores de ruta ni caracteres reservados y la carpeta debe ser una ruta completa | ✅ `DesktopSettingsTest`, `SettingsTest`, `SettingsFileFuzzTest` |
| T28 | El historial revela qué documentos firmó el usuario a quien tenga acceso a su perfil | Divulgación de información | Solo se anotan nombre, rutas, fecha, firmante y SHA-256, nunca el contenido; el archivo queda en la carpeta de datos del usuario; se puede quitar cada fila, borrar todo y desactivarlo en Ajustes | ✅ `JsonSigningHistoryTest`, `HistoryViewModelTest` |
| T29 | Historial alterado para inventar firmas, inyectar texto o impedir firmar | Manipulación / denegación de servicio | Se leen como máximo 4 MiB y 1000 registros, y al escribir se quitan los más antiguos hasta caber en 4 MiB; un archivo ilegible se guarda aparte (`.danado-<fecha>`) en lugar de reemplazarlo; los cambios toman un candado entre procesos y en Linux y macOS la carpeta es solo del dueño; los registros con SHA-256 inválido o caracteres de control se omiten; si no se puede anotar, la firma igual se guarda. El historial es informativo: la prueba de una firma es el PDF validado, no la anotación | ✅ `SigningRecordTest`, `JsonSigningHistoryTest`, `SignViewModelTest` |
| T15 | Instalador alterado después del build | Integridad | Releases solo desde CI, con SHA-256, SBOM y atestaciones de procedencia. Firma Authenticode del `.exe` y el `.msi` con SignPath Foundation: solo en releases, con aprobación manual de cada solicitud y comprobación de la firma en la CI (ADR 0010, [política de firma de código](politica-firma-de-codigo.md)) | ✅ `release.yml` (SHA-256, SBOM y atestación, también publicada como `.intoto.jsonl` en cada release); ✅ pasos de firma y verificación en `release.yml`; ⏳ aprobación del proyecto en SignPath Foundation |

## Riesgos aceptados

- **Firmar y ampliar requieren internet.** Sin la TSA y sin OCSP/CRL no se puede producir LTA; la aplicación falla en lugar de degradar el nivel.
- **El informe de validación es técnico, no un dictamen legal.** Lo indica el propio informe, que remite al validador del BCCR para efectos oficiales.
- **El sistema operativo es de confianza.** Un equipo ya comprometido (malware con privilegios) queda fuera del alcance, como indica SECURITY.md.
- **El middleware de la tarjeta es de confianza.** Es software del fabricante, distribuido por el BCCR.
- **La librería PKCS#11 se comprueba y después se carga (T5).** Entre la comprobación y la carga, alguien que pudiera escribir en su carpeta podría cambiarla. Por eso en Linux y macOS se exige que la librería y cada carpeta hasta la raíz sean de root o del usuario y que nadie más pueda escribir en ellas (salvo carpetas con bit pegajoso, como `/tmp`), y en Windows la firma Authenticode se revisa sobre la ruta real, con `wintrust.dll` de la carpeta del sistema.
- **La TSA elegida en Ajustes puede estar en la red interna.** Una institución puede tener su propia TSA, así que su dirección no se filtra como las que traen los certificados de documentos ajenos; su conexión sí tiene tamaño máximo y no sigue redirecciones.
- **La comparación visual tiene límites.** Se comparan a ojo hasta 1000 páginas; un documento más largo con campos llenados después se marca como no comparado. Una cofirma visible que tapa contenido ya firmado no se detecta como tal: los sellos visibles son normales, y solo se advierte si cambia lo que se ve de las páginas.
- **Revisiones con flujo de referencias comprimido.** En una revisión agregada con tabla clásica se comprueba que todo objeto escrito esté en la tabla; con un flujo de referencias comprimido esa revisión no se hace (sí se exige que el último `startxref` apunte a la tabla de la última revisión).
- **Proxy opcional, apagado por defecto.** Las consultas no toman el proxy del sistema operativo: el usuario puede indicar uno en Ajustes > Red, y entonces todas (TSA, OCSP, CRL y AIA) salen por él. Con proxy, quien se conecta al destino es el proxy, así que el filtro de direcciones internas no puede actuar en la conexión: antes de cada consulta, el nombre del destino se resuelve en el equipo y se rechaza si alguna de sus direcciones no es pública (solo el nombre del proxy puede ser interno). Queda fuera de ese control un nombre que cambie de dirección entre la resolución local y la del proxy, o que el proxy resuelva distinto que el equipo; es el riesgo que acepta quien enciende el proxy. Si el equipo no puede resolver nombres de internet por su cuenta, las consultas de revocación fallan en lugar de hacerse sin control. No se admiten proxies con usuario y contraseña. La línea de comandos no usa el proxy, como tampoco usa los demás ajustes.
- **Sin *nonce* en OCSP ni en la TSA.** No todos los servidores lo admiten y, si el del BCCR no lo hiciera, firmar fallaría para todos. En la TSA no hace falta: su respuesta firmada trae el resumen exacto de la firma, así que una respuesta vieja no coincide. En OCSP, una respuesta vieja reenviada por la red podría ocultar una revocación reciente; para acotarlo, solo se aceptan respuestas vigentes: que no vengan del futuro y que no haya pasado su `nextUpdate`, o, si no lo traen, que sean de las últimas 24 horas, con 5 minutos de tolerancia de hora. Una respuesta vencida se descarta y se usa la CRL. Queda el margen que el propio servidor fija con su `nextUpdate`.
- **Respuestas de revocación recordadas cinco minutos.** Las CRL, las respuestas OCSP y los certificados de los emisores (AIA) se recuerdan en memoria durante cinco minutos: una firma LTA consulta las mismas cadenas al ampliar, al sellar y al validar el resultado, y bajarlas cada vez sumaba varios segundos por firma. Una revocación publicada dentro de esos cinco minutos podría no verse en la siguiente firma o validación; es mucho menos que las 24 horas que ya se toleran en una respuesta OCSP sin `nextUpdate`, y lo recordado pasa por las mismas comprobaciones de vigencia. No se guardan errores, el sello de tiempo nunca se recuerda y la memoria se vacía al cerrar el programa.
- **La tarjeta leída queda abierta (almacén de Windows).** Tras «Leer tarjeta», el almacén de certificados de Windows queda abierto hasta firmar, volver a leer la tarjeta, un error de la tarjeta o el cierre del programa, para no recorrerlo otra vez antes de cada firma. Esto no cambia cuándo se pide el PIN, porque lo decide el minidriver de la tarjeta igual que si el almacén se abriera de nuevo. Con PKCS#11 no se hace: una sesión iniciada firmaría sin volver a pedir el PIN.

## Próxima revisión

Antes de la versión 1.0, cuando SignPath Foundation apruebe el proyecto y se firme el primer release (T15). El fuzzing corre dos veces por semana y el corpus de ataques a PDF en cada compilación; cada hallazgo nuevo se agrega aquí.
