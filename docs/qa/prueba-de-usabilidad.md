# Prueba de usabilidad (fase 6)

Comprueba que una persona que firma documentos en su trabajo puede instalar Firmador y usarlo sin ayuda, con la [guía de usuario](../guia/README.md) como único apoyo. Es parte del cierre de la fase 6, antes de la versión 1.0.

## Participantes

- **Cuántas:** 5 personas, suficientes para encontrar la mayoría de los problemas graves.
- **Perfil:** tienen tarjeta de firma digital y firman documentos con alguna frecuencia; al menos 2 no son de áreas técnicas.
- **Experiencia previa:** ninguna con Firmador.
- **Equipo:** cada persona usa su propio equipo con Windows, su lector y su tarjeta. La moderadora o el moderador **nunca** escribe ni ve el PIN.
- **Documentos:** de prueba, que se entregan a la persona: `contrato.pdf`, `acta.pdf` y `anexo.pdf`, más un firmado sin sello de tiempo para la tarea 5. Nunca documentos reales de la persona.

## Sesión (unos 40 minutos)

1. **Bienvenida (3 min):** se explica que se prueba el programa, no a la persona, y que piense en voz alta.
2. **Tareas (25 min):** se leen una a una; no se ayuda salvo que la persona lleve más de 3 minutos bloqueada, y eso se anota.
3. **Cuestionario SUS (5 min)** y **preguntas abiertas (5 min).**

Se anota el tiempo de cada tarea, si se completó sin ayuda, con ayuda o no se completó, y los momentos de duda.

## Tareas

| N.º | Tarea que se lee | Se completa cuando | Tiempo esperado |
|---|---|---|---|
| 1 | «Instale Firmador con este instalador.» | Firmador abre desde el ícono | 3 min |
| 2 | «Firme `contrato.pdf` con un sello visible abajo a la derecha de la última página.» | Existe `contrato-firmado.pdf` con el sello en esa posición | 4 min |
| 3 | «Cree un sello con su nombre y su cargo, y úselo para firmar `acta.pdf`.» | La plantilla está guardada y `acta-firmado.pdf` la lleva | 6 min |
| 4 | «Firme `contrato.pdf`, `acta.pdf` y `anexo.pdf` de una sola vez.» | Los tres firmados en Lote | 4 min |
| 5 | «Revise si la firma de `firmado-sin-sello.pdf` es válida y, si hace falta, déjela válida a largo plazo.» | Existe `…-lta.pdf` y la validación sale en verde | 4 min |
| 6 | «Guarde un informe en PDF de esa validación.» | Existe el informe | 2 min |
| 7 | «Haga que los firmados se guarden en la carpeta Firmados del escritorio.» | Ajustes guardados con esa carpeta | 2 min |

## Cuestionario SUS

Escala de 1 (muy en desacuerdo) a 5 (muy de acuerdo):

1. Creo que me gustaría usar este programa con frecuencia.
2. Encontré el programa innecesariamente complejo.
3. Pensé que el programa era fácil de usar.
4. Creo que necesitaría ayuda de una persona técnica para poder usarlo.
5. Encontré que las funciones del programa estaban bien integradas.
6. Pensé que había demasiadas inconsistencias en el programa.
7. Me imagino que la mayoría de las personas aprendería a usarlo muy rápido.
8. Encontré el programa muy incómodo de usar.
9. Me sentí muy seguro o segura usando el programa.
10. Necesité aprender muchas cosas antes de poder usarlo.

**Cálculo:**

- a las preguntas impares se les resta 1;
- a 5 se le resta la respuesta de las pares;
- se suman los diez resultados y la suma se multiplica por 2,5.

El resultado va de 0 a 100; por encima de 68 es mejor que el promedio.

**Preguntas abiertas:**

- ¿Qué le costó más?
- ¿Qué esperaba que hiciera el programa y no hizo?
- ¿Usaría Firmador en lugar de lo que usa hoy? ¿Por qué?

## Criterios de aceptación

- Cada tarea se completa sin ayuda en al menos 4 de 5 sesiones.
- El SUS promedio es de 75 o más.
- Ningún problema **grave** queda abierto. Un problema es grave si impide terminar una tarea o lleva a firmar algo distinto de lo que la persona quería.

## Registro de resultados

| Fecha | Participante | Versión | Tareas sin ayuda | SUS | Problemas encontrados |
|---|---|---|---|---|---|
| — | — | — | — | — | Pendiente |

Los participantes se anotan como P1 a P5, sin nombres ni datos personales. Cada problema encontrado se registra como un issue con la etiqueta `usabilidad` y su gravedad.
