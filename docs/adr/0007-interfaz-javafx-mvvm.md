# 0007. Interfaz JavaFX con MVVM, vistas en código y servicios inyectados

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto y problema

La fase 4 agrega la interfaz gráfica: abrir un PDF, ver sus páginas, colocar el sello arrastrándolo, elegir el certificado, firmar y validar. La interfaz tiene que respetar la arquitectura hexagonal (ADR 0002), probarse sin depender de una persona frente a la pantalla y no bloquearse mientras la tarjeta, la TSA o el OCSP responden.

## Decisión

1. **MVVM:** los ViewModels (`SignViewModel`, `ValidationViewModel`) son Java puro con propiedades observables de `javafx.base`. Las vistas solo se enlazan a ellas. Toda la lógica de la pantalla (posición por defecto del sello, que no se salga de la página, volver a leer la tarjeta antes de firmar) vive en los ViewModels.
2. **Vistas en código, sin FXML:** con JPMS, FXML exige abrir paquetes a la reflexión de `javafx.fxml`. Las vistas en código son verificables por el compilador, Error Prone y SpotBugs.
3. **Servicios inyectados:** `UiServices` lleva los casos de uso y tres puertos propios de la interfaz (`TokenProvider`, `DocumentFiles`, `TemplateCatalog`). La interfaz nunca conoce DSS, PDFBox ni la tarjeta; lo verifica ArchUnit.
4. **Trabajo lento fuera del hilo de la interfaz:** `UiExecutor` ejecuta en segundo plano y entrega el resultado en el hilo de JavaFX. En las pruebas, un ejecutor síncrono permite probar los ViewModels sin pantalla.
5. **Encapsulación:** la clase `Application` vive en un paquete no exportado, abierto solo a `javafx.graphics`; `FirmadorDesktop` es el único punto de entrada público.
6. **Pruebas:** ViewModels con dobles de prueba, y una prueba de humo que abre la ventana real, recorre el flujo principal y guarda capturas (`build/ui-snapshots`). En Linux se ejecuta bajo Xvfb; si no hay pantalla, se salta.

## Consecuencias

- ✅ La lógica de la interfaz tiene pruebas rápidas y deterministas.
- ✅ La interfaz se puede reemplazar sin tocar el dominio ni los adaptadores.
- ⚠️ Las vistas en código son más largas que su equivalente en FXML.
- ⚠️ JavaFX 25 no trae plataforma *headless*; las pruebas de ventana necesitan una pantalla (real o Xvfb).
- ⚠️ SpotBugs marca como "exposición de representación" las propiedades públicas de los ViewModels, que es justamente el diseño MVVM. La exclusión está acotada al paquete `viewmodel` y a `UiServices`, y documentada en `config/spotbugs/main-exclude.xml`.
