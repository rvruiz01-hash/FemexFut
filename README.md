# FemexFut

Plataforma multi-tenant para administrar ligas de fútbol amateur y semi-profesional: organizaciones, torneos, equipos, jugadores, calendario, árbitros, alineaciones, **cédula arbitral** (eventos, firmas, PDF, email), sanciones y posiciones.

| Módulo | Carpeta | Tecnología |
|---|---|---|
| API | `backend/` | Kotlin, Ktor, Exposed, PostgreSQL, Flyway |
| Código compartido | `shared/` | Kotlin Multiplatform (Android + iOS) |
| App Android | `androidApp/` | Jetpack Compose |
| Web admin | `web-admin/` | React, TypeScript, Vite, Tailwind |
| App iOS | `iosApp/` | SwiftUI (congelada, pendiente de retomar) |

## Empieza aquí

- **Soy una persona nueva en el proyecto** → [`docs/ONBOARDING_COLABORADOR.md`](docs/ONBOARDING_COLABORADOR.md) (qué hay, qué falta, cómo correrlo paso a paso).
- **Soy una IA (Claude Code)** → [`CLAUDE.md`](CLAUDE.md), que te manda a leer todo `docs/`.
- Estado actual por módulo y plataforma → [`docs/PROJECT_STATUS.md`](docs/PROJECT_STATUS.md)
- Modelo de roles (la regla central) → [`docs/ARCHITECTURE_ROLES.md`](docs/ARCHITECTURE_ROLES.md)
- Seguridad y pendientes antes de producción → [`docs/SECURITY.md`](docs/SECURITY.md)
- Bitácora de sesiones y decisiones → [`docs/SESSION_LOG.md`](docs/SESSION_LOG.md)

## Arranque rápido (desarrollo)

```bash
docker compose up -d postgres
./gradlew :backend:run
cd web-admin && npm install && npm run dev
```

Web en http://localhost:3000, API en http://localhost:8080/api/v1. Android: abrir la raíz en Android Studio y ejecutar `androidApp`. Detalle y solución de problemas en la guía de incorporación.

> Repositorio **privado**. Contiene credenciales de desarrollo por defecto (ver `docs/SECURITY.md`); no deben usarse en ningún entorno real.
