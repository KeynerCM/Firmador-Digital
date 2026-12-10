# 0002. Arquitectura hexagonal en módulos JPMS

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto y problema

El producto empieza como firmador y crecerá a editor de PDF. Más adelante podría sumar otra forma de firmar (por ejemplo, GAUDI Móvil a través de la API del BCCR). Las librerías de firma, PDF e interfaz deben poder cambiarse o actualizarse sin reescribir la lógica, y la lógica debe poder probarse sin tarjeta ni interfaz gráfica.

## Opciones consideradas

1. Aplicación monolítica en capas tradicionales (UI → servicio → librerías).
2. **Arquitectura hexagonal (puertos y adaptadores)** con un módulo Gradle y JPMS por capa.

## Decisión

**Opción 2.**

| Módulo | Responsabilidad | Puede depender de |
|---|---|---|
| `firmador-domain` | Modelo (niveles de firma, documento, certificado, plantilla) y **puertos** (interfaces) | Solo el JDK |
| `firmador-application` | Casos de uso (firmar, validar, gestionar plantillas) | `domain` |
| `firmador-adapter-dss` | Implementa los puertos de firma y validación con EU DSS | `domain` |
| `firmador-adapter-token` | Acceso a la tarjeta (MSCAPI y PKCS#11) | `domain` |
| `firmador-adapter-pdfbox` | Render y sello visual con PDFBox | `domain` |
| `firmador-adapter-infra` | Configuración, historial y anclas de confianza | `domain` |
| `firmador-ui` | JavaFX con MVVM | `application` |
| `firmador-app` | Raíz de composición: crea los adaptadores y los inyecta en los casos de uso | Todos |

Las reglas se hacen cumplir en dos niveles:

- **JPMS:** cada módulo declara en `module-info.java` qué requiere y qué exporta, y el compilador rechaza accesos no declarados.
- **ArchUnit** (`firmador-app/src/test/.../ArchitectureTest.java`): el dominio solo usa el JDK; los casos de uso no conocen adaptadores ni UI; los adaptadores no dependen entre sí; la UI no usa DSS ni PDFBox; y no hay ciclos.

## Consecuencias

- ✅ El dominio y los casos de uso se prueban con dobles de prueba, sin hardware.
- ✅ Agregar otra forma de firmar es agregar un adaptador.
- ✅ Los límites son verificables, no solo una convención.
- ⚠️ Más módulos y más código de enlace (mapeo entre tipos del dominio y de las librerías).
