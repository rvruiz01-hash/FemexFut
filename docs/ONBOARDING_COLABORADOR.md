# FemexFut — Guía de incorporación para colaboradores

**Fecha**: 2026-11-28
**Para quién es**: la persona que va a avanzar el proyecto mientras el creador original no tiene tiempo. Se asume que **no conoces el código**, que sabes programar, y que tienes una Mac.
**Cómo se generó**: revisión directa del código (no del recuerdo de nadie) con Claude, el 2026-11-28. Cada afirmación de este documento se puede comprobar en el repositorio; donde algo **no se pudo verificar ejecutándolo**, se dice explícitamente (ver sección 13).

> **Orden de lectura recomendado**
> 1. Este documento (visión completa + cómo arrancar).
> 2. [`PROJECT_STATUS.md`](PROJECT_STATUS.md) — estado por módulo y plataforma, matriz de completitud.
> 3. [`ARCHITECTURE_ROLES.md`](ARCHITECTURE_ROLES.md) — el modelo de roles (la decisión de diseño más importante del proyecto).
> 4. [`SECURITY.md`](SECURITY.md) — lo que está protegido y la lista de lo que falta antes de producción.
> 5. [`SESSION_LOG.md`](SESSION_LOG.md) — bitácora cronológica de decisiones.
>
> El archivo `FemexFut_Arquitectura_v1.docx` de la raíz es el **diseño original de abril 2026**. Sirve como contexto histórico, pero está desactualizado (sección 5 explica en qué).

---

## 1. Qué es FemexFut

Plataforma para administrar **ligas de fútbol amateur y semi-profesional**: organizaciones (ligas), torneos, equipos, jugadores, calendario de partidos, árbitros, alineaciones, **cédula arbitral** (el acta oficial del partido, con eventos, firmas y PDF), sanciones disciplinarias y tabla de posiciones.

Es **multi-tenant**: varias organizaciones conviven en la misma instalación y ninguna puede ver los datos de otra. El "tenant" es el usuario administrador principal de cada organización (`ADMIN_L1`).

Se usa desde dos clientes en producción de desarrollo hoy:
- **Web admin** (React) — para administración de escritorio.
- **App Android** (Kotlin / Jetpack Compose) — pensada también para árbitros y DTs en la cancha.

Y existe una **app iOS que está congelada**; esa es, en buena parte, tu oportunidad (sección 7).

---

## 2. Los usuarios y su "nivel" — LA regla central del proyecto

Todo en FemexFut depende de **quién eres**. Hay 6 roles jerárquicos. Cualquier cosa nueva que se construya debe decidirse primero contra esta tabla.

| Rol | Quién es | Qué ve | Qué puede hacer | Lo crea |
|---|---|---|---|---|
| `SUPER_ADMIN` | Dueño de la plataforma | Sin "impersonar": solo la pantalla **Organizaciones** y su perfil. Impersonando una organización ("Ver como"): todo lo de esa organización. | Crear, inhabilitar (reversible) y **eliminar en cascada** (irreversible) organizaciones `ADMIN_L1`. | Seed de la base de datos |
| `ADMIN_L1` | Dueño de una organización (= el *tenant*) | Todo lo de su organización | Todo lo operativo + **es el único (junto al super admin) que crea `ADMIN_L2`** | `SUPER_ADMIN` |
| `ADMIN_L2` | Operativo del día a día | Exactamente lo mismo que otros L2 de su organización (hermanos) | Torneos, equipos, jugadores, usuarios operativos (DT, árbitro, visor), asigna árbitros a partidos (1 central + hasta 2 asistentes), sanciones. **No puede crear admins.** | `ADMIN_L1` |
| `DT` | Director técnico | Solo **sus equipos** asignados (`dt_teams`) | Cuerpo técnico, jugadores de su equipo, alineación del partido | Un admin |
| `ARBITRO` | Árbitro | Información general de **todos** los partidos de su organización (referencia) | **Edita solo los partidos donde está asignado** (`match_referees`): eventos, cédula, firmas | Un admin |
| `VISOR` | Solo lectura | Solo los **torneos que le asignaron** (`visor_tournaments`) | Nada (lectura de partidos y cédulas) | Un admin |

**Principios que no se negocian** (están en el código y el `CLAUDE.md` los repite para la IA):
1. **El backend es la autoridad.** Las pantallas ocultan botones por comodidad; la seguridad real vive en `TenantMiddleware.kt` (helpers `requireFullAdmin`, `requireDtOrFullAdmin`, `requireArbitroOrFullAdmin`, `canSeeTeam`, `canSeeTournament`).
2. **Toda consulta filtra por `ownerL1Id`.** El `ownerL1Id` sale del token JWT, nunca del cuerpo de la petición.
3. **Recurso ajeno → 404, no 403.** Para no revelar que existe (evita enumeración).
4. **Toda tabla mutable lleva auditoría**: `createdBy`, `lastModifiedBy`, fechas.
5. **El super admin sin impersonar no tiene scope de organización.** Para operar una organización manda el header `X-Impersonate-L1: <uuid del L1>`; el backend solo lo respeta si el token es de `SUPER_ADMIN`.
6. **Las migraciones ya aplicadas no se editan** — se crea una nueva (`V9__...sql`).

---

## 3. Qué está construido hoy

### 3.1 Resumen por módulo

| Módulo | Carpeta | Tecnología | Estado |
|---|---|---|---|
| Backend / API | `backend/` | Kotlin 2.0.21, Ktor 3.0.3, Exposed 0.56, PostgreSQL, Flyway, JWT + BCrypt | ✅ Completo para el alcance actual. ~16 grupos de rutas bajo `/api/v1`. |
| Código compartido (KMP) | `shared/` | Kotlin Multiplatform, Ktor Client, Koin, SQLDelight | ✅ Clientes de red + repositorios de **todas** las features. ⚠️ Repositorios en modo **solo HTTP** (sin caché/offline). |
| App Android | `androidApp/` | Jetpack Compose, Material 3, Koin, Navigation Compose | ✅ En paridad con el backend. Navegación y pantallas por rol. |
| Web admin | `web-admin/` | React 18, TypeScript, Vite 6, Tailwind, React Query, Zustand | ✅ En paridad casi total con Android (ver 3.3). |
| App iOS | `iosApp/` | SwiftUI (Swift puro) | ❌ Congelada desde el 2026-04-05. No tiene proyecto Xcode, ni roles, ni cédula. Ver sección 7. |

### 3.2 Funcionalidades

| Funcionalidad | Backend | Android | Web | iOS |
|---|:---:|:---:|:---:|:---:|
| Login, refresh de token, sesión persistente | ✅ | ✅ | ✅ | ⚠️ versión vieja |
| Organizaciones (alta, inhabilitar, eliminar, "Ver como") | ✅ | ✅ | ✅ | ❌ |
| Usuarios y roles jerárquicos | ✅ | ✅ | ✅ | ❌ |
| Perfil / cambio de contraseña propio | ✅ | ✅ | ✅ | ❌ |
| Torneos (CRUD) | ✅ | ✅ | ✅ | ⚠️ |
| Equipos (CRUD, **replicar a otro torneo**) | ✅ | ✅ | ✅ | ⚠️ |
| Jugadores (CRUD) | ✅ | ✅ | ✅ | ⚠️ |
| Cuerpo técnico del equipo (staff) | ✅ | ✅ | ✅ (en detalle de equipo) | ❌ |
| Partidos (CRUD, eventos) | ✅ | ✅ | ✅ | ⚠️ |
| Asignación de árbitros (central + 2 asistentes, con o sin cuenta) | ✅ | ✅ | ✅ | ❌ |
| **Generar calendario/jornadas** de un torneo | ✅ | ✅ | ❌ **falta en web** | ❌ |
| Tabla de posiciones | ✅ | ✅ | ✅ | ⚠️ |
| Alineaciones (titulares/suplentes, formato por torneo/partido) | ✅ | ✅ | ✅ | ❌ |
| **Cédula arbitral** (D-1 a D-5, ver 5.3) | ✅ | ✅ | ✅ | ❌ |
| Sanciones / suspensiones de jugadores (bloquean la alineación) | ✅ | ✅ | ✅ | ❌ |
| PDF de la cédula | ✅ | ✅ (descarga) | ✅ (descarga) | ❌ |
| Email de la cédula (SMTP real o modo log) | ✅ | n/a | n/a | n/a |
| Dashboard con estadísticas | ✅ | ✅ | ✅ | ⚠️ |
| Offline / sincronización | ⚠️ endpoints existen | ❌ apagado | n/a | ❌ |

✅ completo · ⚠️ parcial / versión vieja · ❌ no existe

### 3.3 Brechas conocidas entre plataformas
- **Generar calendario** (`POST /tournaments/{id}/generate-fixtures`) solo tiene botón en Android (`TournamentsScreen.kt`). La web no lo llama. Es una tarea pequeña y autocontenida para empezar.

---

## 4. Arquitectura

### 4.1 Vista general

```
                 ┌──────────────┐   ┌──────────────┐   ┌──────────────┐
                 │  Web admin   │   │ App Android  │   │   App iOS    │
                 │ React + TS   │   │   Compose    │   │ SwiftUI (*)  │
                 └──────┬───────┘   └──────┬───────┘   └──────┬───────┘
                        │                  │ usa              │ (*) hoy NO usa
                        │                  ▼                  │     el módulo shared
                        │          ┌──────────────┐           │
                        │          │ shared (KMP) │           │
                        │          │ Ktor Client, │           │
                        │          │ repositorios │           │
                        │          └──────┬───────┘           │
                        └─────────────────┼───────────────────┘
                                          ▼  HTTP + JWT  (/api/v1)
                                ┌────────────────────┐
                                │  Backend Ktor      │  rutas → servicios → Exposed
                                │  (middleware de    │  filtra SIEMPRE por ownerL1Id
                                │   rol y tenant)    │
                                └─────────┬──────────┘
                                          ▼
                                ┌────────────────────┐
                                │ PostgreSQL + Flyway│  migraciones al arrancar
                                └────────────────────┘
```

### 4.2 Flujo de una petición
1. El cliente manda `Authorization: Bearer <accessToken>` (vive 15 min; el refresh token 30 días). Si el servidor responde 401, el cliente renueva solo (`/auth/refresh`).
2. Ktor valida el JWT (`JwtConfig.kt`). El token trae `userId`, `role` y `ownerL1Id` (este último **ausente** para `SUPER_ADMIN`).
3. La ruta llama a los helpers de `TenantMiddleware.kt` para resolver el tenant efectivo y validar el rol/scope.
4. El **servicio** (`backend/.../services/`) hace las consultas con Exposed filtrando por `ownerL1Id`.
5. Todas las respuestas usan el sobre `ApiResponse<T>`: `{ "success": true|false, "data": ..., "error": ... }`. Los errores también (StatusPages los envuelve).

### 4.3 Decisiones de diseño que conviene entender
- **Backend en capas**: `routes/` (HTTP) → `services/` (reglas de negocio) → `models/Tables.kt` (esquema Exposed). `DTOs.kt` define los contratos.
- **Migraciones Flyway** en `backend/src/main/resources/db/migration/` (V1–V8). Corren automáticamente al arrancar el backend (`DatabaseFactory.kt`). V1 es un esquema "re-basado" porque aún no había base de producción.
- **Cédula arbitral**: ver 5.3. El PDF se genera con OpenPDF (`PdfGenerationService`) y se guarda en disco local en `data/pdfs/<id>.pdf`, relativo a la carpeta desde la que corre el backend (con `./gradlew :backend:run` es `backend/data/pdfs/`). En un hosting con disco efímero hay que moverlo a almacenamiento externo antes de producción (el bloque `storage` de `application.conf` con claves R2 está previsto, pero **ningún código lo lee todavía**). El email se manda con simple-java-mail; por defecto `EMAIL_PROVIDER=log` (no manda nada real, solo imprime).
- **KMP (`shared/`)**: contiene entidades, clientes HTTP (`network/`) y repositorios (`data/repository/`). Los repositorios son **HTTP-only**; existe código de SQLDelight y un `SyncManager` pensados para offline, **pero no están conectados** (decisión consciente, ver 5.4).
- **DI** con Koin (`SharedModule.kt` y `androidApp/.../di/AppModule.kt`). El estado de pantalla vive en `ViewModel`s de Android (no hay ViewModels compartidos en `shared/`).

### 4.4 Versiones
Kotlin 2.0.21 · Gradle 8.10.2 (wrapper) · AGP 8.5.2 · Ktor 3.0.3 · Exposed 0.56.0 · Flyway 10.22 · PostgreSQL 16 (docker-compose) · Koin 4.0.0 · SQLDelight 2.0.2 · Compose BOM 2024.10.01 · compileSdk/targetSdk 35, minSdk 26 · JVM target 17 · Node: usa 20 LTS o superior · React 18.3 · Vite 6 · TypeScript 5.6.

---

## 5. Historia, decisiones y proyección

### 5.1 El plan original (docx, abril 2026)
Seis fases: fundamentos → móvil base → offline+sync → torneos/partidos → web admin+imágenes → producción. Con **KMP compartido entre Android e iOS**, SwiftUI en iOS y offline-first como principio central.

### 5.2 Lo que realmente pasó (y por qué el docx quedó viejo)
- Se construyó primero backend + Android + web (abril 2026). iOS se creó **una sola vez** (2026-04-05, "Phase 1") como prototipo y no se volvió a tocar.
- Los repositorios se simplificaron a **solo HTTP** para avanzar rápido ("Phase 1: all screens use HTTP-only implementations", comentario en `SharedModule.kt`). El offline quedó como "Phase 2" planeada.
- El producto pivotó hacia algo más rico que el docx no contempla: **modelo de 6 roles jerárquicos** (docs/ARCHITECTURE_ROLES.md, 2026-04-23) y **cédula arbitral**.
- Entre el 2026-04-23 y el 2026-09-04 se trabajó **sin hacer commits**; todo se rescató en un solo commit de snapshot (`a22fba7`). Por eso el historial de git no refleja el orden real de construcción.

### 5.3 Fases ya completadas
**A. Migración al modelo de roles** — los 8 pasos de `ARCHITECTURE_ROLES.md` están implementados y verificados en código: renombre `tenantId→ownerL1Id`, organizaciones, usuarios jerárquicos, replicar equipo, staff/alineaciones, árbitros asignados, visores por torneo, auditoría.

**B. Cédula arbitral (sub-fases internas "D-x")**

| Fase | Contenido | Dónde mirar |
|---|---|---|
| D-1 | CRUD de la cédula, eventos del partido (V6) | `RefereeSheetService.kt`, `RefereeSheetRoutes.kt` |
| D-2 | Firmas obligatorias para cerrar (`CLOSED`) | `SignaturePad.kt` (Android), sección de firmas en `RefereeSheetPage.tsx` |
| D-3 | Sanciones de jugadores (V7); los suspendidos se bloquean en la alineación; se descuentan partidos al cerrar la cédula | `PlayerSuspensionService.kt`, `MatchLineupService.kt` |
| D-4 | Generación/descarga del PDF | `PdfGenerationService.kt` |
| D-5 | Notificación por email + bitácora de envíos (V8) | `EmailService.kt`, `CedulaNotificationService.kt`, `EmailLogRoutes.kt` |

Estados de la cédula (`RefereeSheetStatus`): `PENDING` (recién creada) → `IN_REVIEW` (el árbitro carga eventos) → `CLOSED` (firmada y cerrada) o `DEFAULT` (el partido no se jugó; se guarda el motivo). Una cédula cerrada se puede **reabrir**.

### 5.4 Decisiones conscientes (NO son olvidos)
- **Offline-first pausado.** La app necesita internet. El objetivo original (árbitros en cancha sin señal) no está resuelto hoy; se bajó la prioridad para ganar velocidad. Si vuelve a ser prioridad, el punto de partida es `shared/.../sync/SyncManager.kt` y los `*LocalDataSource` + `.sq`.
- **iOS pausado** hasta ahora. Tú lo retomas (sección 7).
- **Seguridad "de producción" pospuesta a propósito**: el plan está en `SECURITY.md`. La idea acordada es endurecer el código **antes** de desplegar.

---

## 6. Lo que falta, y por qué — priorizado

### P0 — Antes de que exista cualquier despliegue real (todo en `SECURITY.md`)
Por qué: hoy el sistema es seguro "para desarrollo" y se nota. Lo más importante:
- **Rate limiting** en login/registro/refresh (hoy no hay).
- **`/auth/register` está abierto** (`AuthService.kt:30`, `TODO(FASE-2)`): se dejó así para crear el primer usuario. Hay que cerrarlo.
- **Secretos**: el JWT secret tiene un valor por defecto en `application.conf` y el seed del super admin tiene su contraseña **en texto plano en un comentario** de `V1__initial_schema.sql`. En producción: variables de entorno, secret distinto, contraseña obligatoria de cambiar.
- CORS `anyHost()`, sin headers de seguridad, refresh tokens sin rotación, sin revocación.
- Refactor de `OrganizationService.deleteCascade` (SQL con interpolación de string).

### P1 — Calidad y repetibilidad (conviene hacerlo pronto, es corto)
- **Tests del backend rotos (verificado por lectura, no ejecutado)**: `application-test.conf` usa base H2 pero `backend/build.gradle.kts` **no tiene la dependencia H2**, y `TestSetup.kt` y otros tests aún mencionan `tenant` (esquema viejo anterior a los roles). Además las migraciones usan sintaxis de PostgreSQL. Decidir: arreglar con H2 en modo PostgreSQL, o mejor, usar **Testcontainers/Postgres** real.
- **CI** (`.github/workflows/build.yml`): dispara en `main`/`develop` y corre `:backend:build`. Se dejó con **`-x test`** a propósito (decisión del 2026-11-28) para que el check no salga rojo por los tests rotos. **Cuando arregles los tests, quita ese flag.**
- **URL del backend hardcodeada**: Android usa `http://10.0.2.2:8080/api/v1` por defecto (`shared/.../network/ApiClient.kt:15`) y iOS `localhost:8080`. Falta hacerla configurable por entorno (BuildConfig / xcconfig) y usar HTTPS fuera de desarrollo.
- Botón **Generar calendario** en la web.
- `application.conf` + secretos: pasar todo a variables de entorno y documentarlas.

### P2 — iOS (tu área, sección 7)

### P3 — Offline-first
Retomar solo si el caso de uso "cancha sin señal" vuelve a ser requisito. Es trabajo grande y transversal (caché local, cola de cambios, resolución de conflictos, imágenes).

### P4 — Producto nuevo (ideas, nada empezado)
Notificaciones push (estaba en el plan original), estadísticas avanzadas por jugador, exportación de reportes, métricas entre organizaciones para el super admin, sesiones activas en el perfil, 2FA opcional (ya listado en `SECURITY.md`).

---

## 7. iOS — la parte que te toca (por tener Mac)

### 7.1 Estado real hoy (verificado)
- `iosApp/` contiene **solo archivos Swift** (~30) + `Info.plist`. **No hay proyecto Xcode** (`.xcodeproj`) en el repositorio: hay que crearlo.
- Es Swift puro con `URLSession` (`Services/APIClient.swift`), con **sus propios modelos duplicados** y **sin usar el módulo `shared`**. URL: `http://localhost:8080/api/v1`.
- Es de la "Phase 1": tiene login, equipos, jugadores, torneos, partidos, posiciones y dashboard **del modelo viejo** (sin roles jerárquicos, sin organizaciones, alineaciones, cédula ni sanciones).
- `shared/build.gradle.kts` ya declara los targets `iosArm64()` e `iosSimulatorArm64()` y tiene `iosMain`, **pero no configura la salida como framework** (`binaries.framework`), así que Xcode todavía no puede consumirlo.

### 7.2 Dos caminos (decídelo tú con quien administra el proyecto)

| | **A — Consumir `shared` (KMP)** | **B — Swift puro contra la API REST** |
|---|---|---|
| Idea | Compilar `shared` como framework y usar sus repositorios/clientes desde SwiftUI | Reescribir/actualizar los modelos y servicios Swift a mano |
| A favor | Es el diseño original. `shared` **ya tiene** clientes y repositorios de TODAS las features nuevas (orgs, usuarios, alineaciones, cédula, sanciones). La lógica no se duplica; cuando cambie el backend se actualiza una vez. | Menos piezas nuevas. Cero dependencia de la toolchain Kotlin/Native en el Mac. Más fácil de depurar para alguien que viene de iOS. |
| En contra | Hay que configurar el framework; los `Flow` de Kotlin no se consumen cómodos desde Swift sin una librería puente (p. ej. SKIE o KMP-NativeCoroutines); los ViewModels hay que escribirlos en Swift. **Riesgo de compatibilidad: Kotlin 2.0.21 con la versión de Xcode del Mac** (puede requerir subir Kotlin). | Cada cambio de API se replica a mano en Swift (y también en Android/web ya existe por separado). Es justo la duplicación que se quería evitar. |
| Recomendación | Mi recomendación técnica **si el objetivo es una sola base de lógica**. | Razonable si quieres salir rápido o si el spike de A falla. |

**Cualquiera sea el camino, el primer paso es el mismo: un spike de 1 día.**

### 7.3 Plan de arranque sugerido
1. **Haz que el backend corra en tu Mac** (sección 8) y entra a la web para entender el producto como usuario.
2. **Spike A** (≤1 día): en `shared/build.gradle.kts` añade `binaries.framework { baseName = "Shared" }` dentro de los targets iOS; prueba `./gradlew :shared:linkDebugFrameworkIosSimulatorArm64`. Si compila → camino A es viable. Si choca con Xcode/Kotlin → sube Kotlin o cambia a B. *Nada de esto se ha probado jamás en un Mac.*
3. **Crea el proyecto Xcode** (SwiftUI App, iOS 16+, bundle id sugerido `com.femexfut.ios`) dentro de `iosApp/` e incorpora los archivos existentes o empieza limpio y usa los viejos como referencia visual.
4. **Orden de pantallas** (de menor a mayor riesgo): Login → selección de rol/home → Equipos → Jugadores → Torneos → Partidos → Posiciones → Alineación → Cédula (la más compleja: eventos, firmas, PDF) → Sanciones → Organizaciones/Usuarios (admin; baja prioridad en móvil).
5. **Respeta los roles desde la primera pantalla**: la navegación por rol está resuelta en Android en `androidApp/.../ui/navigation/Navigation.kt` (`navItemsForRole`, `startDestinationForRole`). Es el espejo exacto de lo que debe hacer iOS.
6. En el simulador de iOS, `localhost` **sí** llega al backend de tu Mac (a diferencia del emulador de Android, que usa `10.0.2.2`). En un iPhone físico necesitas la IP de tu Mac en la red local + permitir HTTP en desarrollo (App Transport Security).
7. Al terminar cada hito, actualiza la matriz de `PROJECT_STATUS.md` y agrega una línea a `SESSION_LOG.md`.

---

## 8. Poner el proyecto a correr (paso a paso)

### 8.1 Herramientas necesarias
| Herramienta | Versión | Para qué |
|---|---|---|
| Git | cualquiera reciente | clonar |
| **JDK 17 o 21** | 17 recomendado (el proyecto compila a `jvmTarget 17`) | backend + Android |
| **Docker Desktop** | reciente | PostgreSQL local (y pgAdmin opcional) |
| **Node.js** | 20 LTS o superior | web admin |
| **Android Studio** | Koala (2024.1.1) o superior | app Android; trae el SDK y el emulador. Si propone actualizar AGP/Gradle, **rechaza** la actualización automática. |
| Android SDK | plataforma 35 (compileSdk) | se instala desde Android Studio → SDK Manager |
| **Xcode** | el que soporte tu macOS | solo para iOS (sección 7) |

En macOS (con [Homebrew](https://brew.sh)):
```bash
brew install --cask temurin@17 docker
brew install node@20 git
```
(Instala Android Studio y Xcode desde su sitio / App Store.)

### 8.2 Clonar
```bash
git clone https://github.com/<DUEÑO>/FemexFut.git
cd FemexFut
chmod +x gradlew   # solo si te da "permission denied" (ver 12)
```

### 8.3 Base de datos (PostgreSQL)
```bash
docker compose up -d postgres
```
Levanta PostgreSQL 16 en `localhost:5432` con base `femexfut`, usuario `femexfut` y la contraseña de desarrollo definida en `docker-compose.yml` y `application.conf`. (`docker compose up -d` sin nombre levanta también pgAdmin en http://localhost:5050.)

> Si ya tienes **otro PostgreSQL** ocupando el puerto 5432, o lo detienes, o cambias el mapeo de puerto en `docker-compose.yml` (`"5433:5432"`) y exportas `DATABASE_URL=jdbc:postgresql://localhost:5433/femexfut`.

### 8.4 Backend
```bash
./gradlew :backend:run
```
(Windows: `gradlew.bat :backend:run`.) La primera vez descarga dependencias (varios minutos). Al arrancar **Flyway crea todo el esquema y el super admin automáticamente**. Queda escuchando en `http://localhost:8080`; la API vive en `/api/v1`.

Variables de entorno opcionales (todas tienen valor de desarrollo por defecto): `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `JWT_SECRET`, `PORT`, `EMAIL_PROVIDER` (`log` por defecto; `smtp` con `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `EMAIL_FROM`).

**Comprobación rápida** (debe devolver un JSON con `success`, tokens y el usuario):
```bash
curl -X POST http://localhost:8080/api/v1/auth/login -H "Content-Type: application/json" -d '{"email":"super@femexfut.com","password":"<ver credenciales abajo>"}'
```

### 8.5 Credenciales de desarrollo
El único usuario sembrado es el super admin: **`super@femexfut.com`**. Su contraseña de desarrollo está escrita en el comentario del seed, `backend/src/main/resources/db/migration/V1__initial_schema.sql` (sección "STEP 11", ~línea 391). **Es solo para desarrollo** y es deuda de seguridad conocida (sección 6, P0). Todos los demás usuarios los creas desde la interfaz (sección 9).

### 8.6 Web admin
```bash
cd web-admin
npm install
npm run dev
```
Abre **http://localhost:3000**. Vite redirige `/api` a `localhost:8080` (`vite.config.ts`), así que el backend debe estar corriendo. Entra con el super admin: llegarás a **Organizaciones**.

### 8.7 App Android
1. Abre Android Studio → **Open** → elige la carpeta raíz `FemexFut/` (no `androidApp/`). Espera el *Gradle Sync*. Android Studio crea `local.properties` solo (está ignorado en git, cada máquina tiene el suyo).
2. Crea un emulador (Device Manager) con API 26 o superior (recomendado API 34/35).
3. Selecciona la configuración **`androidApp`** y pulsa ▶ Run.
4. El **emulador** llega al backend de tu máquina por `10.0.2.2:8080` (ya es el valor por defecto y `network_security_config.xml` lo permite).
5. **Dispositivo físico**: hoy requiere editar a mano la URL por defecto en `shared/src/commonMain/kotlin/com/femexfut/network/ApiClient.kt` (línea 15) a la IP de tu máquina en la red local, y añadir ese dominio en `androidApp/src/main/res/xml/network_security_config.xml`. *(Es una de las tareas P1: volverlo configurable.)*

### 8.8 Verlo todo funcionando
Backend arriba → web en `localhost:3000` y/o app en el emulador → inicia sesión con el super admin → sigue el recorrido de la sección 9.

---

## 9. Recorrido de prueba de punta a punta

No hay datos de ejemplo; se construyen desde cero. Este recorrido ejercita casi todo el sistema (hazlo en web y repite lo posible en Android):

1. **Super admin** → *Organizaciones* → crear organización: nombre, *slug*, y los datos del `ADMIN_L1` (nombre, correo, contraseña de 8+ caracteres).
2. En esa fila usa **"Ver como"** → ahora operas dentro de esa organización. (O cierra sesión y entra como el L1 recién creado.)
3. *Usuarios* → crea un `ADMIN_L2`, un `DT`, dos `ARBITRO` y un `VISOR`.
4. *Torneos* → crea un torneo (define formato de alineación: titulares/suplentes).
5. *Equipos* → crea 4 equipos en ese torneo (asigna un DT a uno). Prueba **Replicar** a otro torneo.
6. *Jugadores* → agrega jugadores a cada equipo.
7. **Generar calendario** del torneo (hoy **solo desde Android**, `TournamentsScreen`).
8. *Partidos* → asigna árbitros a un partido (central + asistentes; uno puede ser solo un nombre sin cuenta).
9. Entra como el **DT**: carga la **alineación** de su equipo. Verifica que solo ve *sus* equipos.
10. Entra como el **árbitro asignado**: abre la **cédula**, registra eventos (gol, tarjeta), **firma** y **cierra**. Prueba que un árbitro **no** asignado no puede editarla.
11. Descarga el **PDF**. En consola del backend verás el "MOCK EMAIL" de la notificación (modo log).
12. Entra como el **VISOR**: solo ve el torneo que le asignaron y no puede editar nada.
13. *Sanciones*: crea una suspensión y comprueba que el jugador queda bloqueado en la siguiente alineación.
14. Verifica el **aislamiento entre organizaciones**: crea una segunda organización y confirma que no ve nada de la primera.

Si algo de esto no se comporta así, **es un bug** y el comportamiento correcto está descrito arriba.

---

## 10. Cómo trabajar en el repo

- **Rama principal**: `main` (producto estable). **Nunca** trabajes directo en ella.
- Una rama por tarea: `feature/<tema>`, `fix/<tema>`, `docs/<tema>`. Abre **Pull Request** hacia `main`.
- **Commits convencionales**: `feat(android): ...`, `fix(backend): ...`, `docs: ...`, `chore: ...`, `refactor: ...`.
- **Migraciones**: para cambiar el esquema crea `V9__descripcion.sql` (siguiente número libre). **Nunca edites una migración ya aplicada** en algún entorno. Si cambias una tabla, actualiza también `models/Tables.kt`, `models/DTOs.kt`, el cliente de `shared/` y las pantallas.
- **Un cambio de contrato de API toca 4 sitios**: backend (DTO + ruta + servicio), `shared/network` + `shared/domain`, Android (ViewModel + pantalla) y web (`services/api.ts` + página). Revísalos todos.
- **Secretos**: nunca subas `.env`, `local.properties`, claves, keystores ni credenciales reales. Los valores por defecto de desarrollo ya están en el repo; los de producción no deben estarlo jamás.
- **Documenta lo que decidas**: cualquier decisión de arquitectura, cambio de rumbo o fase cerrada se anota en `docs/` (`PROJECT_STATUS.md` para estado; `SESSION_LOG.md` para la bitácora). Este proyecto ya perdió una conversación entera de decisiones una vez; lo escrito en el repo es la única memoria confiable.
- **Tu IA (Claude Code)**: abre la terminal **en la raíz del repo** y ejecuta `claude`. Leerá `CLAUDE.md` automáticamente. Primer mensaje sugerido: *"Lee CLAUDE.md y todo docs/, y resúmeme en tus palabras qué es el proyecto, qué está hecho y qué falta, antes de tocar nada."*

---

## 11. Mapa del código (dónde vive cada cosa)

```
FemexFut/
├─ backend/src/main/kotlin/com/femexfut/
│  ├─ Application.kt            ← arranque: servicios + registro de rutas
│  ├─ config/                   ← DatabaseFactory (Flyway), JwtConfig, Plugins (CORS/StatusPages)
│  ├─ middleware/TenantMiddleware.kt  ← ⭐ roles, tenant, impersonación, scope
│  ├─ models/                   ← Tables.kt (Exposed), DTOs.kt (contratos), JsonbColumnType
│  ├─ routes/                   ← un archivo por grupo de endpoints
│  └─ services/                 ← reglas de negocio (RefereeSheetService, MatchLineupService…)
├─ backend/src/main/resources/db/migration/   ← V1…V8 (Flyway)
├─ shared/src/commonMain/kotlin/com/femexfut/
│  ├─ network/                  ← ApiClient (JWT + refresh) y un *Api por recurso
│  ├─ data/repository/          ← interfaces + impl/ (HTTP-only)
│  ├─ domain/entities, engine/  ← entidades; FixtureGenerator, StandingsCalculator, MatchEngine
│  ├─ data/local + sqldelight/  ← caché local (NO conectado)
│  ├─ sync/SyncManager.kt       ← sincronización (NO conectada)
│  └─ di/SharedModule.kt        ← Koin
├─ androidApp/src/main/kotlin/com/femexfut/android/
│  ├─ ui/navigation/Navigation.kt   ← ⭐ navegación por rol
│  ├─ ui/screens/ , ui/viewmodel/   ← una pantalla + ViewModel por feature
│  ├─ ui/components/SignaturePad.kt ← firma de la cédula
│  └─ di/ (AppModule, SessionStore) ← DI y sesión persistente cifrada
├─ web-admin/src/
│  ├─ App.tsx                   ← ⭐ rutas y guardas por rol
│  ├─ pages/ , components/      ← una página por feature
│  ├─ services/api.ts           ← cliente axios (+ header de impersonación)
│  └─ store/authStore.ts        ← sesión (Zustand)
├─ iosApp/                      ← Swift suelto, sin .xcodeproj (sección 7)
├─ docs/                        ← fuente de verdad (esta carpeta)
├─ docker-compose.yml           ← PostgreSQL (+ pgAdmin) de desarrollo
└─ .github/workflows/build.yml  ← CI (hoy desalineado, ver sección 6 P1)
```

Resumen de endpoints (`/api/v1`): `auth/*` · `admin/organizations` · `admin/users` · `me/password` · `teams` (+ `/{id}/replicate`, `/{teamId}/staff`) · `players` · `tournaments` (+ `/{id}/generate-fixtures`, `/standings`) · `matches` (+ eventos, `/referees`, `/lineups/{teamId}`, `/referee-sheet/*` con `pdf`, `close`, `default`, `signatures`, `reopen`, `events`) · `admin/suspensions` · `players/{id}/suspensions` · `admin/email-log` · `dashboard/*` · `sync/*` (existe, sin uso).

---

## 12. Problemas frecuentes

| Síntoma | Causa y solución |
|---|---|
| `./gradlew: Permission denied` (macOS/Linux) | Ya está corregido en el repo (2026-11-28). Si te pasa igual (clon viejo), `chmod +x gradlew`. |
| Backend: `Connection refused` / `FATAL: password authentication failed` | PostgreSQL no está arriba, o hay otro Postgres en 5432. Revisa `docker ps`; ver nota en 8.3. |
| Backend falla en Flyway por *checksum* | Alguien editó una migración ya aplicada en tu base. En desarrollo: `docker compose down -v` (borra el volumen) y vuelve a levantar. **Nunca** lo hagas en una base con datos reales. |
| Android: `Unable to resolve host` / timeout en login | El backend no corre, o estás en dispositivo físico (sección 8.7). El emulador usa `10.0.2.2`. |
| Android: `Cleartext HTTP traffic not permitted` | El dominio no está en `network_security_config.xml`. |
| Web: pantalla en blanco / 502 en `/api` | Backend apagado; el proxy de Vite apunta a `localhost:8080`. |
| Web: te redirige siempre a `/organizations` | Eres `SUPER_ADMIN` sin impersonar. Usa "Ver como" en una organización. |
| Cambios de fin de línea enormes en el diff | Falta normalización; el repo trae `.gitattributes`. En Windows evita `core.autocrlf=true` sin él. |

---

## 13. Lo que NO está verificado (honestidad)

Esta guía y los documentos hermanos se escribieron **leyendo** el código, no ejecutándolo. En concreto, **no se ha comprobado en esta revisión**:
- Que `./gradlew :backend:run`, el build de Android o `npm run dev` arranquen limpios en una máquina nueva (los comandos salen de los archivos de configuración, pero no se ejecutaron).
- Que los tests del backend pasen (por lectura, **no pueden**: ver sección 6 P1).
- Que el CI de GitHub funcione.
- Cualquier cosa relativa a iOS/Xcode/Kotlin Native: **nunca se ha compilado en un Mac**.
- Que `docker compose up -d postgres` conviva con otros Postgres locales.

Si algo de esto falla en tu máquina, **no asumas que hiciste algo mal**: anótalo en `SESSION_LOG.md` y corrige el documento. Esa es exactamente la información que el proyecto necesita.
