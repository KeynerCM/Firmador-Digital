# 0004. Modelo de ramas main, dev y ramas de trabajo

- **Estado:** aceptada
- **Fecha:** 2026-12-10

## Contexto y problema

El repositorio es público y forma parte de un portafolio. Se necesita un historial legible, una rama siempre publicable y un lugar donde integrar el trabajo antes de publicarlo.

## Opciones consideradas

1. *Trunk-based*: todo se integra directo en `main`.
2. **Git Flow simplificado**: `main` para versiones publicadas, `dev` para integración y ramas de trabajo cortas.
3. Git Flow completo, con ramas `release/*` permanentes.

## Decisión

**Opción 2.**

- `main` solo recibe PR de release desde `dev` (o `hotfix/*`), y cada merge se etiqueta `vX.Y.Z`.
- `dev` recibe PR de ramas `feat/*`, `fix/*`, `docs/*`, `chore/*`, `ci/*`, `refactor/*` y `test/*`.
- Los `hotfix/*` nacen de `main`, se integran en `main` y luego se llevan a `dev`.
- Commits con Conventional Commits, un cambio lógico por commit.
- La CI corre en todo PR hacia `dev` y `main`.

El detalle operativo está en [CONTRIBUTING.md](../../CONTRIBUTING.md).

## Consecuencias

- ✅ `main` siempre corresponde a una versión publicada.
- ✅ El historial por commits muestra cómo se construyó cada funcionalidad.
- ⚠️ Un paso más (dev → main) para publicar.
- ⚠️ Requiere protección de ramas en GitHub para que no haya push directo a `main` ni a `dev`.
