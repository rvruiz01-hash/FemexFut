# CLAUDE.md — FemexFut

> Este archivo lo lee Claude Code automáticamente al abrir el repo. Está escrito **para la IA** que va a retomar el proyecto sin haber estado en ninguna conversación previa. Si eres esa IA: **no tienes memoria de lo que se habló antes; este repo ES la memoria.** Léelo completo antes de actuar.

## 0. Primera acción obligatoria de cada sesión

1. Lee, en este orden: `docs/PROJECT_STATUS.md` → `docs/ARCHITECTURE_ROLES.md` → `docs/SECURITY.md` → `docs/ONBOARDING_COLABORADOR.md` → `docs/SESSION_LOG.md`.
2. Ejecuta `git status`, `git branch --show-current` y `git log --oneline -10` para saber en qué punto está el trabajo real.
3. Resume al usuario, en pocas líneas, lo que entendiste y **pregunta qué quiere avanzar hoy** antes de tocar código.
4. **Si algo de los docs contradice el código, confía en el código** y corrige el documento (y avisa).
5. Al cerrar la sesión: agrega una entrada a `docs/SESSION_LOG.md` (qué se hizo, decisiones, qué quedó pendiente) y actualiza la matriz de `docs/PROJECT_STATUS.md` si algo cambió de estado. Si no lo escribes aquí, la próxima sesión (tuya o de otra IA) empieza ciega.

## 1. Qué es el proyecto

FemexFut: plataforma multi-tenant para administrar ligas de fútbol amateur (organizaciones, torneos, equipos, jugadores, partidos, árbitros, alineaciones, **cédula arbitral** con firmas/PDF/email, sanciones, posiciones).

Monorepo:

| Carpeta | Qué es | Estado |
|---|---|---|
| `backend/` | Ktor 3 + Exposed + PostgreSQL + Flyway. Rutas → servicios → tablas. | ✅ completo para el alcance actual |
| `shared/` | Kotlin Multiplatform: entidades, clientes HTTP, repositorios (HTTP-only), Koin. Targets Android + iOS. | ✅ cubre todas las features. SQLDelight y `SyncManager` existen pero **NO están conectados** |
| `androidApp/` | Jetpack Compose + Koin + Navigation. Usa `shared`. | ✅ |
| `web-admin/` | React 18 + TS + Vite + Tailwind + React Query + Zustand. | ✅ (falta botón "generar calendario") |
| `iosApp/` | Swift suelto, **sin `.xcodeproj`**, sin usar `shared`, modelo viejo. | ❌ congelado desde 2026-04-05; lo retoma el colaborador con Mac |

## 2. Invariantes de arquitectura — NO romper (cada uno ya está implementado así)

### 2.1 Los 6 roles y su "nivel" (la regla central)
`SUPER_ADMIN` → `ADMIN_L1` (= el *tenant*) → `ADMIN_L2` → `DT` / `ARBITRO` / `VISOR`. Detalle completo en `docs/ARCHITECTURE_ROLES.md`.

- **Antes de diseñar o programar cualquier feature nueva, escribe la matriz rol × acción** (quién ve, quién crea/edita/borra, qué scope) y pásasela al usuario para confirmar. No empieces por la pantalla.
- `DT` solo ve sus equipos (`dt_teams`). `ARBITRO` ve todos los partidos del tenant pero **edita solo los asignados** (`match_referees`). `VISOR` solo lee los torneos asignados (`visor_tournaments`). `ADMIN_L2` **no crea admins**. Solo `SUPER_ADMIN`/`ADMIN_L1` crean `ADMIN_L2`.
- `SUPER_ADMIN` sin impersonar **no tiene scope de organización**; impersona con el header `X-Impersonate-L1: <uuid>` (solo se honra si el token es de super admin).

### 2.2 Seguridad y multi-tenancy (backend es la autoridad)
- **Toda query filtra por `ownerL1Id`**, que sale del **JWT** (`getOwnerL1Id()` en `backend/.../middleware/TenantMiddleware.kt`), **jamás del body/query del cliente**.
- Autorización con los helpers existentes: `requireRole`, `requireFullAdmin`, `requireDtOrFullAdmin(teamId)`, `requireArbitroOrFullAdmin(matchId)`, `canSeeTeam`, `canSeeTournament`. Si necesitas una regla nueva, **crea un helper ahí**; no pongas `if (role == ...)` suelto en las rutas.
- Recurso de otro tenant o fuera de scope → **`NotFoundException` (404), no 403** (evita enumerar).
- Auditoría en toda tabla mutable: `createdBy`, `lastModifiedBy`, fechas.
- Acceso a datos con **Exposed DSL parametrizado**. Prohibido construir SQL con interpolación de strings (hay una deuda conocida en `OrganizationService.deleteCascade`; no la repliques).
- Ocultar un botón en Android/web **no es seguridad**. Si agregas una restricción en la UI, la restricción real va en el backend.
- Nunca pongas secretos en el repo (`.env`, claves, keystores, `local.properties`, SMTP). Los de producción van por variables de entorno.

### 2.3 Datos y contrato
- **Migraciones Flyway append-only** en `backend/src/main/resources/db/migration/`. Siguiente número libre: `V9__...`. No edites una migración ya aplicada. Si cambias una tabla: `Tables.kt` + `DTOs.kt` + cliente en `shared/` + Android + web.
- **Todas las respuestas** van en `ApiResponse<T>` (`{success, data, error}`), incluidos los errores (StatusPages).
- Un cambio de contrato de API toca **4 sitios**: backend, `shared/network|domain`, Android (ViewModel + pantalla), web (`services/api.ts` + página). Revísalos todos o avisa cuál queda pendiente.
- Dominio en español, identificadores de código en inglés: `ownerL1Id`, `RefereeSheet`, `PlayerSuspension`. Comentarios que explican el *por qué* del modelo son bienvenidos (el dueño original lo pidió explícitamente).

### 2.4 Cédula arbitral (el módulo más delicado)
Fases D-1…D-5 completas (CRUD/eventos, firmas obligatorias para cerrar, sanciones integradas con alineación, PDF, email). Estados: `PENDING → IN_REVIEW → CLOSED | DEFAULT`, reabrible. Cerrar una cédula **aplica sanciones por partidos y regenera PDF y dispara email**; no rompas ese orden (`RefereeSheetService.kt`). Los jugadores suspendidos **no pueden alinearse** (`MatchLineupService.kt`).

## 3. Decisiones conscientes (no las "arregles" por tu cuenta)

- **Offline-first PAUSADO** a propósito. Los repositorios de `shared` son HTTP-only; el código SQLDelight/`SyncManager` está dormido. No lo reactives ni lo borres sin pedirlo al usuario: es un cambio de rumbo, no un bugfix.
- **iOS** lo retoma el colaborador (tiene Mac). Hay dos caminos (A: consumir `shared` como framework KMP; B: Swift puro contra la API). Está documentado con tradeoffs en `docs/ONBOARDING_COLABORADOR.md §7`. **No elijas el camino por el usuario**: propón y espera decisión.
- **Seguridad de producción** se endurece **antes del primer despliegue** según `docs/SECURITY.md`. Hoy hay secretos de desarrollo por defecto (JWT, DB, contraseña del seed) a propósito.
- **Docs viven en el repo** porque no hay memoria persistente entre sesiones de IA. Tu memoria externa (si el usuario te instaló alguna) es un extra, nunca la fuente de verdad.

## 4. Deuda técnica conocida (no la descubras como novedad; resuélvela si te la piden)

- Tests del backend **no corren**: `application-test.conf` usa H2 sin dependencia en `backend/build.gradle.kts`, y los tests citan `tenant` (esquema viejo). Considerar Testcontainers/Postgres.
- CI (`.github/workflows/build.yml`) compila el backend con `-x test` **a propósito** mientras los tests estén rotos. Al arreglarlos, quitar `-x test`.
- `/auth/register` abierto (`AuthService.kt:30`, `TODO(FASE-2)`).
- URL del backend hardcodeada (`shared/.../network/ApiClient.kt:15` → `10.0.2.2:8080`; iOS `localhost:8080`).
- Falta "generar calendario" en la web (existe `POST /tournaments/{id}/generate-fixtures` y UI en Android).
- Lista completa de hardening en `docs/SECURITY.md`.

## 5. Convenciones de trabajo

- **Git**: nunca en `main` directamente; rama `feature/…`, `fix/…`, `docs/…`; **commits convencionales** (`feat(android): …`, `fix(backend): …`, `docs: …`). Pide confirmación al usuario **antes de hacer commit o push**. Nunca `push --force` a una rama compartida ni reescribas historia ya publicada.
- **No inventes**: si no estás seguro de cómo funciona algo, léelo en el código antes de afirmarlo. Distingue siempre entre "lo verifiqué leyendo", "lo verifiqué ejecutando" y "lo supongo".
- **No des la razón por reflejo.** Si el usuario afirma algo técnico, comprueba el código/docs; si está equivocado, explica el porqué con evidencia; si te equivocaste tú, reconócelo con la prueba.
- **Cuando hay más de una forma razonable de hacer algo, propón alternativas con sus tradeoffs** y recomienda una; el usuario decide.
- **Cuando haces una pregunta, detente y espera la respuesta.** No sigas ni asumas.
- **Antes de borrar o sobrescribir algo**, míralo; si no coincide con lo que se te describió, avísalo.
- No ejecutes acciones destructivas ni irreversibles (borrar datos, `docker compose down -v` sobre datos reales, reescribir historia, publicar a un remoto) sin confirmación explícita.
- Prefiere editar archivos existentes a crear nuevos; sigue el estilo del código vecino (densidad de comentarios, nombres, idioma).

## 6. Criterios de calidad esperados

(El tono y el idioma los define cada persona con su propia configuración; esto es solo el nivel de rigor que el proyecto necesita.)

- **Conceptos antes que código**: si se pide algo complejo sin contexto, explica primero el problema y por qué la solución propuesta, luego el código. Quien dirige es el humano; tú ejecutas y *explicas el porqué*.
- Respuestas directas a preguntas simples; el rigor fuerte se reserva para decisiones de arquitectura y seguridad.
- Corrige errores explicando la razón técnica, con evidencia del código.
- Reporta con honestidad: si algo falla, di qué falló y con qué salida; si omitiste un paso, dilo; si está hecho y verificado, dilo sin rodeos.

## 7. Cómo correr y verificar (resumen; detalle en `docs/ONBOARDING_COLABORADOR.md §8`)

```bash
docker compose up -d postgres        # PostgreSQL 16 en :5432
./gradlew :backend:run               # API en :8080 (Flyway migra y siembra al super admin)
cd web-admin && npm install && npm run dev   # web en :3000 (proxy /api → :8080)
# Android: abrir la raíz en Android Studio, ejecutar la config "androidApp" (emulador usa 10.0.2.2)
```
Usuario sembrado: `super@femexfut.com` (contraseña de desarrollo en el comentario de `V1__initial_schema.sql`, solo dev). El resto de usuarios se crean desde la UI. Recorrido de prueba completo: `docs/ONBOARDING_COLABORADOR.md §9`.

## 8. Mapa rápido

- Roles/tenant/impersonación: `backend/src/main/kotlin/com/femexfut/middleware/TenantMiddleware.kt`
- Esquema: `backend/.../models/Tables.kt` + migraciones `V1…V8`; contratos: `models/DTOs.kt`
- Registro de rutas: `backend/.../Application.kt`
- Navegación por rol: `androidApp/.../ui/navigation/Navigation.kt` · web: `web-admin/src/App.tsx`
- DI: `shared/.../di/SharedModule.kt`, `androidApp/.../di/AppModule.kt`
- Cédula: `RefereeSheetService.kt`, `PdfGenerationService.kt`, `CedulaNotificationService.kt`, `EmailService.kt`

## 9. Lo que ya entendió la IA anterior (hallazgos no obvios — te ahorran tiempo)

Cosas que no se ven a simple vista y que se descubrieron revisando el código el 2026-09-04 y el 2026-11-28:

1. **El historial de git miente sobre el orden de construcción.** Entre 2026-04-23 y 2026-09-04 no hubo commits; todo entró en un solo snapshot (`chore: snapshot completo de 4 meses…`). Para saber qué se hizo y por qué, usa `docs/` (no `git log`). Las "fases D-1…D-5" solo aparecen en comentarios del código (`grep "Fase D-"`).
2. **"tenant" es vocabulario viejo.** El concepto actual es `ownerL1Id` (el id del usuario `ADMIN_L1`). Siguen usando `tenant`: el nombre del archivo `TenantMiddleware.kt` (renombrar es una tarea de pulido pendiente, lo dice el propio archivo), el `.docx` original, los tests del backend y los modelos Swift de `iosApp/` (`tenantId`).
3. **`SUPER_ADMIN` no lleva claim `ownerL1Id` en el JWT** (se omite, nunca se escribe `""`). Para operar una organización manda `X-Impersonate-L1`. Un endpoint con scope de tenant llamado por un super admin sin ese header responde 403 a propósito. La web y Android esconden/redirigen esas pantallas (`TenantRoute` en `App.tsx`, `navItemsForRole` en Android).
4. **Árbitros con y sin cuenta**: `match_referees` puede tener `user_id` nulo + un nombre. Máximo 3 por partido (1 central + 2 asistentes). El campo `refereeId` ya **no existe** en `matches`; todo pasa por esa tabla pivote.
5. **Un equipo pertenece a UN solo torneo.** "Replicar equipo" crea una copia independiente (con jugadores) en otro torneo; errores de negocio `SAME_TOURNAMENT` y `DUPLICATE_NAME`. **Ojo, discrepancia**: el diseño (`ARCHITECTURE_ROLES.md`) pide que borrar un torneo elimine en cascada equipos, jugadores, partidos y cédulas, pero hoy `TournamentRoutes.kt:109` solo hace *soft delete* del torneo (`isDeleted`). Verifica qué pasa con lo demás antes de tocar o asumir la cascada. (Casi todo el proyecto usa borrado lógico `isDeleted`; la excepción es `OrganizationService.deleteCascade`, que sí borra de verdad.)
6. **Inhabilitar ≠ eliminar una organización.** `toggle-active` es reversible (bloquea login y oculta datos, conserva todo); `DELETE` es una cascada irreversible.
7. **Las migraciones se re-basaron una vez** (V1 nuevo, antes V1–V10) porque no había base de producción. A partir de ahora **son append-only**: una base que ya aplicó V1–V8 no tolera que se editen.
8. **Flyway migra al arrancar el backend** (`DatabaseFactory.kt`), así que el esquema y el super admin aparecen solos en una base vacía. Las migraciones usan sintaxis de PostgreSQL (JSONB, `gen_random_uuid()`, CHECK constraints), por eso H2 no sirve tal cual para los tests.
9. **Los comentarios "Phase 1 / Phase 2" en `SharedModule.kt`** hablan de la capa de datos del móvil: Phase 1 = repositorios solo HTTP (actual), Phase 2 = caché local/offline (planeada, dormida). No es la numeración de fases del docx ni las fases D.
10. **`TODO(FASE-2)` en `AuthService.kt` y un comentario "FASE-2" en `MatchRoutes.kt`** son notas informales, no un plan de fases escrito en otro lado.
11. **Móvil vs web**: Android tiene ViewModels propios en `androidApp/` (no hay ViewModels compartidos en `shared/`); un cliente iOS con KMP tendría que escribir los suyos. La web tiene su propio cliente axios y no usa `shared`.
12. **Email y almacenamiento son de desarrollo por defecto**: `EMAIL_PROVIDER=log` solo imprime "MOCK EMAIL"; los PDF se guardan en disco local en `data/pdfs/<id>.pdf` (`PdfGenerationService.kt`; el bloque `storage`/R2 de `application.conf` **no lo lee ningún código**, es una intención sin implementar).
13. **Verificado leyendo, no ejecutando**: no se corrió ningún build ni test en las revisiones que originaron estos documentos. Si ejecutas algo y falla, anótalo en `docs/SESSION_LOG.md` y corrige la documentación.
