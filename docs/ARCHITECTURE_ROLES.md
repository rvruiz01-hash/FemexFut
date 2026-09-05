# FemexFut — Modelo de Roles y Multi-Tenancy

**Fecha**: 2026-04-23
**Estado**: ✅ Implementado (verificado en código el 2026-09-04 — ver `docs/PROJECT_STATUS.md` para el detalle de qué se confirmó)
**Engram**: no instalado — este archivo es la fuente de verdad

---

## Resumen en una línea

Plataforma multi-tenant donde el **tenant real es el ADMIN_L1** (owner de organización). Todos los L2s bajo un L1 comparten la misma data. Jerarquía estricta de 6 roles. Auditoría completa con `userId` en cada mutación.

---

## Los 6 roles

### 1. SUPER_ADMIN
- Dueño de la plataforma (nosotros).
- Ve y gestiona **todo** de todos los tenants.
- UI: **mismo web-admin** con selector "ver como admin X".
- Crea y elimina/inhabilita ADMIN_L1s.
- Puede operar en nombre de cualquier admin si hace falta.

### 2. ADMIN_L1 (dueño de organización / "tenant owner")
- Es el **tenant** lógico. Todos los L2s bajo él comparten su `ownerL1Id`.
- **Puede operar todo** (crear torneos, equipos, jugadores, asignar árbitros, etc.) — **pero en teoría no debería**. Su rol principal es administrativo.
- **Es el ÚNICO** (aparte del SUPER_ADMIN) que puede **crear ADMIN_L2s**.
- Acceso total a toda la data bajo su organización.

### 3. ADMIN_L2 (operativo)
- Hace el laburo día a día: torneos, equipos, jugadores, DTs, árbitros, visores.
- Todos los L2s bajo un mismo L1 **ven exactamente la misma data** (hermanos operativos).
- **NO puede crear otros admins** (ni L2s ni L1s). Solo usuarios operativos (DT, árbitro, visor).
- Asigna árbitros a partidos (central + hasta 2 asistentes = máx 3 por partido).

### 4. DT (director técnico)
- Bloqueado a su tenant L1. No puede cruzar a otro tenant (si se va a otro, necesita credenciales nuevas).
- Sube info del equipo, cuerpo técnico, documentos, alineación pre-partido.
- Scope: solo su(s) equipo(s) asignado(s).

### 5. ARBITRO
- Bloqueado a su tenant L1.
- **Ve información general de TODOS los partidos** del tenant (como referencia).
- **Edita SOLO los partidos donde fue asignado** (central o asistente).
- No todos los árbitros necesitan cuenta: puede haber un partido con 1 árbitro con login y 2 sin login (solo nombre registrado).

### 6. VISOR (read-only)
- Bloqueado a su tenant L1.
- **Scope restringido por torneo**: el creador del visor le asigna uno o más torneos específicos. No ve automáticamente todo el tenant.
- Solo lectura de cédulas y partidos.

---

## Jerarquía de creación

```
SUPER_ADMIN
    └── crea → ADMIN_L1  (puede también crear cualquier cosa debajo)
                 └── crea → ADMIN_L2 (solo L1 crea L2s)
                             └── crea → DT, ARBITRO, VISOR
```

**Regla clave**: un ADMIN_L2 **NO** puede crear otros admins. Solo roles operativos.

---

## Modelo de datos — cambios vs. estado actual

### Renombres

| Actual | Nuevo | Razón |
|--------|-------|-------|
| `tenantId` (en todas las tablas) | `ownerL1Id` | Claridad: apunta al user del ADMIN_L1. Agregar comentarios en código explicando el modelo. |

### Nuevas tablas / columnas

- `users.role`: enum `SUPER_ADMIN | ADMIN_L1 | ADMIN_L2 | DT | ARBITRO | VISOR`
- `users.parentUserId`: quién creó este usuario (audit trail jerárquico)
- `users.isActive`: boolean para **inhabilitar** sin borrar (ver abajo)
- `visor_tournaments`: tabla pivote `(userId, tournamentId)` — torneos asignados a un visor
- `dt_teams`: pivote `(userId, teamId)` — equipos asignados a un DT
- `match_referees`: pivote `(matchId, userId, role)` donde `role = CENTRAL | ASSISTANT_1 | ASSISTANT_2`. Puede tener `userId NULL` + `name` para árbitros sin cuenta.

### Audit trail (obligatorio en CADA mutación)

Toda tabla mutable debe tener:
- `createdBy: UUID` (userId del creador)
- `lastModifiedBy: UUID` (userId del último editor)
- `createdAt`, `updatedAt`, `lastModifiedAt` — ya existen

### Email global único

- `users.email` con unique constraint **global** (no por tenant).
- Login estándar: email + password → resuelve tenant automáticamente vía `ownerL1Id`.

---

## Reglas de negocio

### Equipos
- Un equipo pertenece a **UN SOLO torneo** a la vez.
- Feature **"replicar equipo"**: copiar equipo + jugadores a otro torneo (crea nueva entidad Team con mismos datos, NO compartida).

### Cascade delete por torneo
Eliminar un torneo elimina en cascada:
- Equipos del torneo
- Jugadores de esos equipos
- Partidos del torneo
- Cédulas arbitrales
- Asignaciones de cuerpo técnico

(Posiblemente soft delete por default; confirmar al implementar.)

### Eliminación de ADMIN_L1
Dos opciones mutuamente excluyentes en la UI:

1. **Inhabilitar** (`isActive = false`):
   - Oculta toda la data del L1 y sus descendientes.
   - Bloquea todos los accesos (login rechazado).
   - La información **se conserva** en DB.
   - Reversible: el super admin puede rehabilitar.

2. **Eliminar** (hard delete):
   - **Borra TODO sin rastro ni posibilidad de recuperación**: L2s, DTs, árbitros, visores, torneos, equipos, jugadores, partidos, cédulas, archivos.
   - Irreversible.

### Referees
- Asignados por ADMIN_L2 al partido.
- Máximo 3 por partido: 1 central + 2 asistentes.
- Mezcla válida de árbitros con y sin cuenta (mínimo 0, máximo 3 con login).

### Cédula arbitral
- **Campos NO se definen en esta fase** (son muchos y muy detallados: alineaciones, suplentes, eventos por minuto, tarjetas, expulsiones, sustituciones, observaciones, firmas, etc.).
- Se modelará en la fase correspondiente.

---

## Estrategia de implementación (step-by-step)

El usuario pidió **top-down, paso a paso** para no perder nada:

1. **Migración de DB**: renombrar `tenantId` → `ownerL1Id`, agregar `role`, `parentUserId`, `isActive` a `users`. Auditoría en todas las tablas.
2. **Super admin UI**: pantalla para crear/listar/inhabilitar/eliminar ADMIN_L1s.
3. **ADMIN_L1 UI**: crear/gestionar ADMIN_L2s (y ve todo lo de abajo).
4. **ADMIN_L2 UI**: torneos, equipos, jugadores, DTs, árbitros, visores. Feature replicar equipo.
5. **DT UI** (app Android + web): su equipo, cuerpo técnico, alineación pre-partido.
6. **ARBITRO UI**: lista general + edición solo de partidos asignados.
7. **VISOR UI**: read-only de torneos asignados.
8. **Cédula arbitral**: modelado de campos + flujo completo (fase final).

### DB existente
El usuario autorizó: **adaptar si es posible, sino wipe**. Como estamos muy temprano, probablemente sea más limpio wipe + seed inicial.

---

## Notas técnicas

- **Backend**: agregar middleware que inyecte `ownerL1Id` según el `role` del JWT. Para SUPER_ADMIN, permitir query param `?asL1Id=xxx` para el selector "ver como".
- **Autorización**: política por role + scope (ej: ARBITRO solo edita partidos donde `match_referees.userId = currentUser.id`).
- **Comentarios en código**: agregar bloques explicando el modelo de tenant en migraciones, entidades y servicios clave. El usuario lo pidió explícitamente para futuras revisiones.
