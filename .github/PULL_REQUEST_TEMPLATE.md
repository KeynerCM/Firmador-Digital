## Qué cambia y por qué

<!-- Resumen del cambio y el problema que resuelve. Enlaza el issue: Closes #N -->

## Tipo de cambio

- [ ] `feat`: nueva funcionalidad
- [ ] `fix`: corrección de un defecto
- [ ] `docs`, `test`, `refactor`, `build`, `ci` o `chore`
- [ ] `security`: corrección o endurecimiento de seguridad

## Cómo se probó

<!-- Pruebas automatizadas agregadas o actualizadas y verificaciones manuales. -->

## Lista de verificación

- [ ] La rama sale de `dev` (o de `main` si es un `hotfix/*`) y los commits siguen Conventional Commits.
- [ ] `./gradlew build` pasa en local.
- [ ] Hay pruebas para el cambio y la cobertura del núcleo sigue en 80 % o más.
- [ ] Actualicé `CHANGELOG.md` y, si hubo una decisión de arquitectura, agregué un ADR.

### Seguridad

- [ ] Se validan las entradas nuevas (archivos, rutas, tamaños, imágenes).
- [ ] No se registran ni se guardan el PIN, cédulas, documentos ni otros datos sensibles.
- [ ] No hay secretos, certificados ni documentos reales en el diff.
- [ ] Las dependencias nuevas están justificadas y se actualizaron los lockfiles y `verification-metadata.xml`.
- [ ] Si toca la firma: el resultado valida en PAdES-BASELINE-LTA y se verificó en GAUDI.
