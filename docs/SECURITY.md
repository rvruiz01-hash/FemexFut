# 🛡️ FemexFut — Plan de Seguridad

**Última actualización:** 2026-05-09
**Estado:** plan documentado, ejecución pendiente para "Fase Security Hardening de Código"
**Responsable de la decisión:** owner del proyecto

---

## Filosofía

El proyecto se va a desplegar a producción más adelante. **Compromiso explícito**: el código debe quedar blindado ANTES del deploy. Cuando llegue el momento, solo restará trabajo de infraestructura (HTTPS, firewall, backups, WAF). No habrá filtraciones por la estructura del código.

Este documento es el **registro de deuda técnica de seguridad** y se va tachando a medida que se cierra cada item.

---

## Estado actual (al 2026-05-09)

### ✅ Lo que YA está protegido

| Protección | Detalle |
|---|---|
| Passwords con BCrypt cost 12 | Reversión costosa incluso con DB filtrada |
| JWT con HMAC256 | Tokens firmados, no falsificables sin secret |
| Refresh tokens | Access token expira en 15 min |
| Multi-tenancy por `ownerL1Id` | L1 no ve datos de otro L1 (validado backend en cada query) |
| Scope por rol | DT/ÁRBITRO/VISOR solo ven lo asignado vía helpers `requireFullAdmin`, `canSeeTeam`, `canSeeTournament` |
| `NotFoundException` en vez de `403` | Evita enumeración de recursos ajenos |
| Exposed ORM con queries parametrizadas | Protege contra SQL injection clásico |
| EncryptedSharedPreferences en Android | Tokens cifrados con Android Keystore |
| React escapa HTML por default | Protege XSS básico |
| Auth con Bearer header (no cookies) | Inmune a CSRF clásico |
| CHECK constraints en DB | Datos válidos por enum (roles, status, etc.) |
| Refresh token automático en cliente | Ktor Auth Bearer plugin + axios interceptor |
| Audit trail en mutaciones | `createdBy`, `lastModifiedBy` en todas las tablas mutables |
| Impersonation header solo honra SUPER_ADMIN | Validado server-side, no fabricable desde otros roles |

### ⚠️ Lo que NO está protegido aún — ver checklist abajo

---

## 📋 Checklist — Security Hardening de Código

**Cuándo**: después de cerrar la cédula arbitral (estimación: 2-4 sesiones dedicadas).

### 🔴 Backend Kotlin/Ktor — críticos

- [ ] **Rate limiting** en `/auth/login`, `/auth/register`, `/auth/refresh`: máx. 5 intentos/IP/minuto
- [ ] **Password policy estricta**: mín. 10 chars + mayúscula + número + símbolo + lista de passwords comunes bloqueados (rockyou top 1000)
- [ ] **JWT secret desde variable de entorno**, no hardcoded en `application.conf`. Rotación documentada.
- [ ] **SMTP credentials via env vars only** (Fase D-5): `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `EMAIL_FROM` nunca commiteados. Default `EMAIL_PROVIDER=log` no manda emails reales en dev. Documentar el set completo en el README de deploy.
- [ ] **Refresh token con rotación**: cada uso genera uno nuevo + invalida el anterior (one-time use)
- [ ] **Revocación de tokens al logout**: tabla `revoked_tokens` con TTL + cleanup job
- [ ] **Refactor `exec("DELETE WHERE id = '$id'")` a Exposed DSL** en `OrganizationService.deleteCascade` (UUIDs validados pero patrón inseguro)
- [ ] **Validación de tamaño de payloads**: máx. 100KB en auth/admin, máx. 1MB en operaciones normales. Configurable por endpoint.
- [ ] **Validación estricta de inputs**: longitudes máx, formatos (email regex, UUID parse, slugs), whitelist de caracteres en strings críticos
- [ ] **CORS restrictivo configurable**: lista blanca por env var en producción (`anyHost()` solo en dev)
- [ ] **Headers de seguridad** en todas las respuestas: `Strict-Transport-Security`, `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: same-origin`
- [ ] **Audit log a archivo separado** (`audit.log`): todos los logins (exitosos/fallidos con email + IP), cambios de roles, DELETE de orgs/usuarios, asignación/desasignación de árbitros
- [ ] **Email verification al crear usuarios**: token de un solo uso, expira en 24h. Sin verificar → cuenta queda en estado `PENDING_VERIFICATION`
- [ ] **Logout from all devices**: invalida todos los refresh tokens del user en una sola acción
- [ ] **Constant-time comparison** en checks sensibles (BCrypt ya lo hace; verificar otros si los hay)
- [ ] **Sanitización defensiva** de strings antes de DB (Exposed protege pero defense-in-depth)
- [ ] **Limit de filas en queries de lista**: máx. 1000 por default + paginación obligatoria

### 🟠 Backend — importantes

- [ ] **2FA opcional** (TOTP / Google Authenticator) para SUPER_ADMIN y ADMIN_L1 (mín.). Opt-in para otros roles.
- [ ] **Política de cambio de password**: forzar cambio cada 90 días (opcional por config)
- [ ] **Bloqueo temporal de cuenta** tras 5 logins fallidos: 15 min de cooldown
- [ ] **Email de notificación** en login desde nueva IP/dispositivo
- [ ] **Sesiones activas visibles** en `/profile`: ver dispositivos + revocar individualmente

### 🟡 Web admin React — importantes

- [ ] **`npm audit fix` + Dependabot** activado en repo GitHub
- [ ] **Content Security Policy estricta** en `index.html`: `default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; ...`
- [ ] **Auditar todo `dangerouslySetInnerHTML`** (revisar que no haya, o que esté sanitizado con DOMPurify)
- [ ] **No exponer info sensible en `console.log`** en producción (Vite quita por default pero verificar)
- [ ] **Validación client-side defensiva** que nunca reemplaza la del backend
- [ ] **Evaluar `sessionStorage` vs `localStorage` para tokens**: sessionStorage más seguro contra XSS persistente, peor UX (logout al cerrar tab). Decidir según trade-off — combinar con CSP estricto si quedamos en localStorage.
- [ ] **Indicador visual de impersonación inalterable** (banner amarillo ya existe ✅, verificar que no se pueda ocultar por DOM injection)
- [ ] **Logout en cierre de tab opcional** por configuración

### 🔵 Android — importantes

- [ ] **Network Security Config restrictivo**: solo HTTPS en producción, `10.0.2.2` y loopback solo en debug builds
- [ ] **Certificate pinning** para el backend (al deployar, no antes — necesita cert real)
- [ ] **ProGuard/R8 minify + obfuscation** activo en release builds. Reglas keep para Kotlin Serialization.
- [ ] **Bloquear screenshots** en pantallas sensibles: login, change-password, vistas con datos personales. `WindowManager.LayoutParams.FLAG_SECURE`
- [ ] **Bloquear backup automático de tokens**: `android:allowBackup="false"` o `data_extraction_rules.xml` excluyendo SessionStore
- [ ] **Detectar root/emulador** opcional (más estricto, decisión de producto)
- [ ] **Validar firma del APK** al startup (anti-tampering básico)
- [ ] **Biometric prompt** opcional para abrir la app (huella/face) — feature de producto + seguridad

### 🟢 Shared KMP — buenas prácticas

- [ ] **No leakear stack traces** en logs de errores al backend (filtrar antes de enviar)
- [ ] **Sanitización en deserialización**: kotlinx.serialization con `ignoreUnknownKeys = true` ya activo, verificar que no haya endpoints sensibles que loggeen el JSON raw

### 📐 Estructura / Arquitectura / DevSecOps

- [ ] **Tests de seguridad automatizados**:
  - Auth bypass tests (intentar acceder sin token)
  - Scope violation tests (DT accediendo a otro team → 404)
  - Injection tests (SQL injection attempts en cada input string)
  - Rate limit tests (1000 requests rápidas → bloqueo)
- [ ] **Linting de seguridad**:
  - Detekt con reglas `kotlin-security`
  - SpotBugs en Gradle
  - ESLint `eslint-plugin-security` para web admin
- [ ] **Pre-commit hooks**:
  - **gitleaks**: detecta secrets en commits antes del push
  - ktlint y prettier para consistencia
- [ ] **`.gitignore` revisado**: ningún `application.conf` con secrets reales, ningún `.env`, ningún `local.properties`, ningún `*.keystore` ni `*.jks`
- [ ] **Secrets a vault o env vars**: nunca commiteados. Documentar qué secrets necesita la app.
- [ ] **CHANGELOG.md con sección "Security"** para cada release

---

## 🏗️ Infraestructura — pendiente para deploy

**No bloqueante para esta fase pero hay que tener el plan claro.** Cuando se elija hosting:

### Decisiones a tomar
- [ ] **Dónde hostear backend**: VPS (Hetzner / DigitalOcean), PaaS (Render / Fly.io / Railway), AWS (EC2 / ECS / Lambda), GCP, etc.
- [ ] **Base de datos**: managed (RDS, Cloud SQL, Supabase) vs self-hosted en mismo server
- [ ] **DNS y dominio**
- [ ] **CDN y WAF**: Cloudflare (Pro $20/mes mínimo)
- [ ] **Email transaccional**: SendGrid, Postmark, AWS SES, Resend
- [ ] **Storage de archivos** (logos, fotos): S3, Cloudflare R2, Backblaze B2
- [ ] **Monitoring**: UptimeRobot (free) mínimo, Sentry (errors), DataDog/Grafana (métricas)
- [ ] **CI/CD**: GitHub Actions

### Configuración de infraestructura
- [ ] HTTPS con cert real (Let's Encrypt automatizado o cert de la PaaS)
- [ ] Reverse proxy (nginx, Caddy, o el de la PaaS) con HSTS preload
- [ ] Firewall: solo 22/443 abiertos al mundo. DB no expuesta.
- [ ] fail2ban en server
- [ ] Backups DB automatizados diarios → bucket externo, **probados** mensualmente (restore drill)
- [ ] Backups de archivos subidos por users (cuando exista feature)
- [ ] Logs centralizados (papertrail, loggly, o stack ELK)
- [ ] Alertas de errores (Sentry → Slack/email)
- [ ] Alertas de uptime (UptimeRobot → email/SMS)
- [ ] WAF reglas: bloquear paths comunes de explotación (`/wp-admin`, `/.env`, etc.)
- [ ] DDoS protection (Cloudflare cubre bien)
- [ ] Penetration testing profesional ANTES del primer cliente real (~$1500-3000 USD)

---

## 📊 Métricas de progreso

Al cerrar cada item, marcarlo con la fecha:

```
- [x] Item completado (2026-MM-DD)
```

**Próxima revisión**: cuando se cierre la cédula arbitral, abrir este doc y empezar por 🔴.

---

## 📞 Notas

- Cualquier vulnerabilidad encontrada en el camino se anota acá en una sección "Vulnerabilidades descubiertas" con fecha + descripción + fix aplicado.
- Si se decide saltar un item, documentar el motivo y la mitigación alternativa.
- Este doc se versiona junto con el código en `docs/SECURITY.md`.
