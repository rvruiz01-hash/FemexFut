# FemexFut — Bitácora de sesiones y decisiones

Registro cronológico, **la entrada más nueva arriba**. Una entrada por sesión de trabajo (humana o con IA). Formato: fecha · quién · qué se hizo · decisiones · pendiente.
Regla: si tomaste una decisión que alguien más podría cuestionar mañana, escríbela aquí con su porqué.

---

## 2026-11-28 · dueño original + Claude · preparación para colaborador
**Hecho**
- Se creó la documentación de traspaso: `README.md`, `CLAUDE.md` (para la IA del colaborador), `docs/ONBOARDING_COLABORADOR.md`, esta bitácora; se actualizó `docs/PROJECT_STATUS.md`.
- Auditoría previa a subir a GitHub (por lectura del código, **sin ejecutar builds**). Hallazgos:
  - `gradlew` está en git sin bit de ejecución (fallaría en macOS).
  - Tests de backend no pueden correr (H2 sin dependencia + referencias a `tenant`).
  - CI dispara en `main`/`develop`; la rama real era `master`.
  - Credenciales de desarrollo en el repo (JWT secret por defecto, password de DB, password del super admin en comentario de `V1`) → el repo debe ser **privado**.
  - Sin `.gitattributes` con `core.autocrlf=true` en Windows → se agregó `.gitattributes`; se agregó `data/pdfs/` y `backend/data/` (PDFs generados) a `.gitignore`.
  - La web no tiene botón "generar calendario" (solo Android).
- Se confirmó que el código de la rama `wip/session-snapshot-2026-09-04` contiene todo el trabajo real; `master` seguía en el commit de abril.
**Decisiones**
- iOS pasa a manos del colaborador (tiene Mac). Camino A (KMP) vs B (Swift puro) queda **por decidir** tras un spike de 1 día (ver `ONBOARDING_COLABORADOR.md §7`).
**Pendiente**
- Crear el repo **privado** en GitHub, `git push -u origin main` y dar acceso (rol Write) al colaborador.
- Arreglar los tests del backend y quitar `-x test` del CI (tarea P1 del colaborador).
- (Ya aplicado el mismo día: bit de ejecución de `gradlew`, rama principal renombrada a `main`, CI con `-x test`, y quitadas del historial local las líneas `Co-Authored-By` de los 2 commits de septiembre, que nunca se habían publicado.)
- Hardening de seguridad (`SECURITY.md`) — siguiente fase natural.

## 2026-09-04 · dueño original + Claude · rescate y auditoría
**Hecho**
- Se descubrió que habían pasado ~4 meses (desde 2026-04-23) sin un solo commit; se rescató todo en la rama `wip/session-snapshot-2026-09-04` (167 archivos, ~22 mil líneas, commit `a22fba7`).
- Se verificó en código que la migración de roles (8 pasos) y la cédula arbitral (D-1…D-5) están completas.
- Se escribió `docs/PROJECT_STATUS.md` como fuente de verdad.
**Decisiones**
- Offline-first pausado a propósito (priorizar velocidad).
- iOS pausado a propósito (foco en Android + Web).
- Hardening de seguridad después de cerrar la cédula (ya cerrada → toca).
**Pendiente**: ver `PROJECT_STATUS.md §7`.

## 2026-04-23 · diseño del modelo de roles
- Se documentó `docs/ARCHITECTURE_ROLES.md`: 6 roles jerárquicos, `tenantId` → `ownerL1Id`, auditoría obligatoria, cascada de borrado por torneo, inhabilitar vs eliminar organización. Se autorizó **wipe de la base de desarrollo** (migraciones re-basadas en un V1 nuevo).

## 2026-04-05 · origen
- Commit `77f72df`: monorepo inicial (backend, web-admin, Android, iOS — "Phase 1") según `FemexFut_Arquitectura_v1.docx`. Último momento en que se tocó `iosApp/`.
