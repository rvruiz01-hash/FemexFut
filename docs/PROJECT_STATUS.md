# FemexFut — Estado del Proyecto (fuente de verdad)

**Fecha de esta revisión**: 2026-09-04
**Por qué existe este archivo**: ver sección 0.
**Reemplaza en vigencia** (no se borra, queda como registro histórico) a `FemexFut_Arquitectura_v1.docx` (abril 2026) para todo lo que ese doc dice sobre el estado actual del proyecto — el docx describe el **diseño original**, no lo que hay hoy.
**Se complementa con**: `docs/ARCHITECTURE_ROLES.md` (modelo de roles) y `docs/SECURITY.md` (checklist de seguridad). Los tres juntos son la fuente de verdad. Léelos en ese orden si estás retomando el proyecto sin contexto previo.

---

## 0. Por qué existe este archivo

El proyecto no tiene Engram (memoria persistente entre sesiones de IA) instalado. El 2026-09-04 se perdió el acceso a una conversación previa donde se habían discutido decisiones de arquitectura importantes — la única razón por la que esas decisiones no se perdieron del todo es que quedaron escritas en `docs/ARCHITECTURE_ROLES.md` y `docs/SECURITY.md`. Este archivo generaliza esa práctica: **cualquier decisión de arquitectura, cambio de rumbo, o corte de fase debe quedar escrito acá**, no solo en el chat. Si en algún momento se instala Engram, este archivo sigue siendo válido como respaldo offline.

**Regla para cualquier sesión futura (humana o IA)**: antes de asumir el estado del proyecto, leer este archivo primero. Si algo contradice lo que ves en el código, confiá en el código y corregí este archivo.

---

## 1. Qué es FemexFut, en una línea

Plataforma multi-tenant para administrar ligas de fútbol amateur/semi-profesional: organizaciones, torneos, equipos, jugadores, partidos, árbitros, cédulas arbitrales (acta oficial de partido) y sanciones disciplinarias. Web admin + app Android en uso activo; app iOS congelada desde el día 1 (decisión consciente, ver sección 5).

---

## 2. Arquitectura real (vs. la del docx original)

| Capa | Diseño original (docx, abril 2026) | Realidad verificada (2026-09-04) |
|---|---|---|
| Backend | Kotlin + Ktor + PostgreSQL | ✅ Igual. 8 migraciones Flyway (esquema re-baseado, sin DB de producción todavía), ~15 grupos de rutas, todas registradas y activas en `Application.kt`. |
| Módulo compartido (`shared/`) | KMP con SQLite local como única fuente de verdad + `SyncEngine` offline-first | ⚠️ Existe el módulo KMP y compila para Android/iOS, pero los repositorios son **HTTP-only**: pegan directo al backend, sin cache local activo. `SyncManager`, SQLDelight y las tablas `sync_status` existen en el código pero no están conectados al flujo real. Confirmado como decisión consciente (sección 5), no bug. |
| Android | Jetpack Compose consumiendo `shared` | ✅ Es la plataforma más completa junto al backend. Navegación con guardas por rol, impersonación de SUPER_ADMIN, deep links a cédula/alineación/detalle de equipo. |
| iOS | SwiftUI consumiendo el mismo `shared` vía Kotlin/Native | ❌ Nunca pasó. Es una app Swift independiente (URLSession a mano, modelos propios) tocada una sola vez el 2026-04-05 (commit `77f72df`, "Phase 1"). Apunta a `localhost:8080` hardcodeado. No tiene ninguna feature posterior a esa fecha. |
| Web Admin | React + TypeScript | ✅ En paridad total de features con Android — mismas guardas de rol, mismas pantallas. |
| Multi-tenancy | `tenant_id` plano por tabla | Reemplazado por el modelo de 6 roles jerárquicos (`ownerL1Id`) — ver `docs/ARCHITECTURE_ROLES.md`. **Implementado end-to-end**, confirmado en esta revisión (sección 3). |

---

## 3. Historia de fases — qué se hizo y en qué orden

### Fase 1-6 originales (docx v1.0, abril 2026)
El plan original de 6 fases (Fundamentos → Móvil Base → Offline+Sync → Torneos → Web+Imágenes → Producción) se usó solo para arrancar. A partir de ahí el proyecto pivotó hacia un modelo de producto más rico (roles jerárquicos + cédula arbitral) que el docx no contempla. **No se sigue ese plan de fases**; se sigue el de abajo.

### Migración de roles jerárquicos (`ARCHITECTURE_ROLES.md`, confirmado 2026-04-23)
Plan de 8 pasos top-down. Verificado en código el 2026-09-04:

| # | Paso | Estado verificado |
|---|---|---|
| 1 | Migración DB: `tenantId`→`ownerL1Id`, `role`, `parentUserId`, `isActive`, audit trail | ✅ `V1__initial_schema.sql` + `Tables.kt` |
| 2 | Super admin UI: crear/listar/inhabilitar/eliminar ADMIN_L1 | ✅ `OrganizationsPage.tsx` / `OrganizationsScreen.kt`, `OrganizationService.deleteCascade` + toggle `isActive` |
| 3 | ADMIN_L1 UI: gestionar ADMIN_L2 | ✅ `UsersPage.tsx` / `UsersScreen.kt` |
| 4 | ADMIN_L2 UI: torneos, equipos, jugadores, DTs, árbitros, visores + replicar equipo | ✅ `TeamRoutes` tiene endpoint `replicateTeam` |
| 5 | DT UI: equipo, cuerpo técnico, alineación pre-partido | ✅ `TeamStaffScreen`, `MatchLineupScreen`/`Page` |
| 6 | ARBITRO UI: lista general + edición de partidos asignados | ✅ `match_referees` (pivote), scope validado en middleware |
| 7 | VISOR UI: read-only por torneo asignado | ✅ `visor_tournaments` (pivote) |
| 8 | Cédula arbitral: modelado + flujo completo | ✅ Ver "Fase D" abajo — completa |

**Conclusión: los 8 pasos de la migración de roles están implementados.** El campo "Estado" de `ARCHITECTURE_ROLES.md` se actualizó para reflejar esto.

### Fase D — Cédula arbitral (sub-fases internas, sin fecha de inicio documentada, cerradas hacia mayo 2026)

| Sub-fase | Qué es | Estado verificado |
|---|---|---|
| D-1 | CRUD base de la cédula (V6 migration) | ✅ `RefereeSheetService`/`Routes`, 562 líneas, no es un stub |
| D-2 | Firmas obligatorias al cerrar (`status=CLOSED`) | ✅ Backend valida firmas; Android tiene `SignaturePad.kt` wireado en `RefereeSheetScreen`; Web tiene sección de firmas en `RefereeSheetPage.tsx` |
| D-3 | Suspensiones de jugadores (V7) integradas — bloquear suspendidos en alineación | ✅ `PlayerSuspensionService`, `MatchLineupService` bloquea jugadores suspendidos, `RefereeSheetService` aplica suspensiones "modo partidos" al cerrar cédula |
| D-4 | Descarga/regeneración de PDF de la cédula | ✅ `PdfGenerationService` (610 líneas, librería real, no placeholder) |
| D-5 | Notificaciones por email (V8, email log) | ✅ `EmailService` tiene implementación SMTP real (`simplejavamail`) además del modo log-only de dev. `EmailLogRoutes` para auditar envíos. |

**Conclusión: la cédula arbitral está funcionalmente completa en backend, Android y Web.** Es el feature que `SECURITY.md` marcaba como el gate para arrancar el hardening de seguridad ("próxima revisión: cuando se cierre la cédula arbitral") — según esta verificación, **ese gate ya se cumplió**.

---

## 4. Deuda técnica y cabos sueltos reales (no fases completas, detalles puntuales)

- `AuthService.kt:30` — `TODO(FASE-2): tighten authorization`. El endpoint de registro está abierto a propósito para poder bootstrapear el primer usuario, pero eso significa que **hoy cualquiera podría pegarle a `/auth/register`** sin restricción. Hay que cerrarlo antes de producción (se relaciona con el checklist de `SECURITY.md`).
- `OrganizationService.deleteCascade` usa `exec("DELETE WHERE id = '$id'")` con interpolación de string (UUID validado antes, pero el patrón es frágil). Ya está anotado en `SECURITY.md` como pendiente de refactor a Exposed DSL.
- ✅ (resuelto 2026-11-28) Faltaba `README.md`: ahora existen `README.md`, `CLAUDE.md`, `docs/ONBOARDING_COLABORADOR.md` y `docs/SESSION_LOG.md`.
- **Tests del backend no corren** (verificado por lectura 2026-11-28, no ejecutado): `application-test.conf` usa H2 pero `backend/build.gradle.kts` no tiene la dependencia, y los tests aún citan `tenant` (esquema previo a los roles).
- **CI** (`.github/workflows/build.yml`): la rama principal se renombró a `main` (2026-11-28) y el workflow corre `:backend:build -x test` porque los tests no funcionan. Quitar `-x test` al arreglarlos.
- **URL del backend hardcodeada**: Android `10.0.2.2:8080` (`shared/.../network/ApiClient.kt:15`), iOS `localhost:8080`. Falta hacerla configurable por entorno.
- **Credenciales de desarrollo en el repo**: JWT secret por defecto (`application.conf`), password de DB (`application.conf`, `docker-compose.yml`), pgAdmin `admin/admin`, y la contraseña del super admin en un comentario de `V1__initial_schema.sql`. Aceptable solo en repo **privado** y solo en desarrollo; rotar antes de producción.
- ✅ (resuelto 2026-11-28) `gradlew` estaba en git sin bit de ejecución (fallaba en macOS/Linux); ya lo tiene.
- **Discrepancia diseño vs. código (por verificar):** `ARCHITECTURE_ROLES.md` pide que eliminar un torneo borre en cascada equipos, jugadores, partidos y cédulas. La ruta actual (`TournamentRoutes.kt:109`) solo hace *soft delete* del torneo (`isDeleted = true`). Hay que comprobar qué ven las demás pantallas de equipos/partidos de un torneo borrado y decidir si se implementa la cascada.
- **PDFs de cédulas en disco local** (`data/pdfs/<id>.pdf`, `PdfGenerationService.kt`); el bloque `storage` (R2) de `application.conf` no lo lee ningún código. Para producción, mover a almacenamiento externo.
- Brecha de paridad: la web no tiene botón para **generar calendario** (`POST /tournaments/{id}/generate-fixtures` existe y Android lo usa).
- El `.docx` original quedó desactualizado y probablemente genera confusión si alguien lo lee sin saber que existe este archivo — considerar agregarle una nota de una línea al inicio ("ver docs/PROJECT_STATUS.md para el estado actual") o directamente archivarlo.

---

## 5. Decisiones conscientes (esto NO es deuda técnica, es prioridad elegida)

Confirmadas por el usuario el 2026-09-04:

- **Offline-first pausado**: la app requiere conexión a internet para funcionar hoy. El objetivo original ("árbitros cargando resultados sin señal en la cancha") no está resuelto, pero es una prioridad bajada a propósito para ganar velocidad de desarrollo, no un olvido.
- **iOS pausado** (actualizado 2026-11-28: lo retomará el colaborador que tiene Mac; plan, caminos A/B y riesgos en `docs/ONBOARDING_COLABORADOR.md §7`, camino aún por decidir): hasta entonces no se toca. Foco en Android + Web. Cuando se retome, la recomendación técnica es consumir el módulo `shared` real vía Kotlin/Native (como estaba planeado originalmente) en vez de seguir duplicando lógica en Swift puro — cuanto más se espere, más caro sale migrar lo que ya se escribió a mano.

---

## 6. Matriz de completitud rápida (para no tener que releer todo esto de nuevo)

| Feature | Backend | Android | Web Admin | iOS |
|---|:---:|:---:|:---:|:---:|
| Auth + JWT + refresh | ✅ | ✅ | ✅ | ⚠️ (propio, desactualizado) |
| Organizaciones (ADMIN_L1) | ✅ | ✅ | ✅ | ❌ |
| Usuarios / roles jerárquicos | ✅ | ✅ | ✅ | ❌ |
| Torneos / equipos / jugadores | ✅ | ✅ | ✅ | ⚠️ (versión vieja, sin roles) |
| Partidos + posiciones | ✅ | ✅ | ✅ | ⚠️ (versión vieja) |
| Staff de equipo | ✅ | ✅ | — | ❌ |
| Alineaciones (lineup) | ✅ | ✅ | ✅ | ❌ |
| Cédula arbitral completa (D-1 a D-5) | ✅ | ✅ | ✅ | ❌ |
| Suspensiones de jugadores | ✅ | ✅ | ✅ | ❌ |
| Offline / sync local | ⚠️ (motor existe, no conectado) | ❌ | N/A | ❌ |
| Seguridad hardening (SECURITY.md) | ⚠️ pendiente | ⚠️ pendiente | ⚠️ pendiente | N/A |

✅ completo · ⚠️ parcial o pausado a propósito · ❌ no existe

---

## 7. Opciones para la próxima sesión (a decidir por el usuario, ninguna arrancada todavía)

No hay nada "a medias" en el sentido de roto o inconsistente — lo que hay son fases completas y fases explícitamente no arrancadas. Las opciones reales, en orden de lo que el propio proyecto ya venía priorizando:

1. **Seguridad hardening** (`SECURITY.md`, sección 🔴): es lo que el proyecto mismo dice que toca ahora que la cédula arbitral cerró. Rate limiting, secrets por env var, CORS restrictivo, headers de seguridad — todo antes de pensar en desplegar a producción.
2. **Cerrar el TODO(FASE-2) de auth** y el refactor del `deleteCascade` — son chicos, rápidos, y reducen riesgo real.
3. **Retomar offline-first** si en algún momento vuelve a ser prioridad (árbitros en cancha sin señal).
4. **Retomar iOS** consumiendo `shared` de verdad.
5. **Features de producto nuevas** no exploradas todavía: notificaciones push (mencionadas en el docx original, Fase 6, nunca implementadas), estadísticas avanzadas de jugadores, exportación de reportes, dashboard de métricas para SUPER_ADMIN entre organizaciones.

---

## 8. Higiene de proceso — para que esto no se repita

- Commitear con frecuencia razonable (no hace falta perfección, con que no pasen meses alcanza). El 2026-09-04 se rescataron 4 meses de trabajo sin commitear en la rama `wip/session-snapshot-2026-09-04`. **Actualizado 2026-11-28**: ya se fusionó; la rama principal pasó a llamarse `main` y contiene todo. La rama `wip/session-snapshot-2026-09-04` apunta al mismo commit y se puede borrar.
- Cualquier decisión de arquitectura o cambio de rumbo → anotarla en este archivo o en uno nuevo dentro de `docs/`, con fecha.
- Si se instala Engram en algún momento, mantener este archivo igual — es más portable (viaja con el repo, no con la cuenta de IA).
