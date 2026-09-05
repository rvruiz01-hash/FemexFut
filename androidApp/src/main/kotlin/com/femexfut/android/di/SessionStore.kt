package com.femexfut.android.di

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Persistencia de sesión cifrada en EncryptedSharedPreferences (AES256_GCM).
 *
 * Guarda todo lo necesario para que el usuario no tenga que loguearse de nuevo
 * después de cerrar la app:
 *  - Tokens (access + refresh)
 *  - Datos del user (id, email, name, role, ownerL1Id) — necesarios para
 *    restaurar `AuthUiState` sin pegarle al backend en cada cold start
 *  - Impersonación (orgId + orgName) — solo aplica para SUPER_ADMIN
 *
 * Migración: el archivo plano viejo se llamaba "femexfut_session". Ahora usamos
 * "femexfut_session_secure" cifrado. Si existe el archivo viejo, copiamos sus
 * valores al nuevo y borramos el viejo (one-time migration). Esto evita el
 * problema clásico de inicializar EncryptedSharedPreferences sobre un archivo
 * con datos sin cifrar (falla con InvalidProtocolBufferException).
 *
 * Fallback: si la inicialización del crypto falla (keystore corrupto entre
 * reinstalls, dispositivos con bugs de Android Keystore), borramos el archivo
 * cifrado y reintentamos UNA vez. Si vuelve a fallar, caemos a SharedPreferences
 * planos para que la app no quede inutilizable — el usuario tendrá que loguearse
 * otra vez pero la app sigue funcionando.
 */
class SessionStore(context: Context) {

    private val prefs: SharedPreferences = openSecurePrefs(context)

    private companion object {
        const val TAG = "SessionStore"
        const val PREFS_NAME_LEGACY = "femexfut_session"
        const val PREFS_NAME_SECURE = "femexfut_session_secure"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_REFRESH_TOKEN = "refresh_token"
        const val KEY_USER_ID = "user_id"
        const val KEY_USER_EMAIL = "user_email"
        const val KEY_USER_NAME = "user_name"
        const val KEY_USER_ROLE = "user_role"
        const val KEY_OWNER_L1_ID = "owner_l1_id"
        const val KEY_IMP_ORG_ID = "impersonated_org_id"
        const val KEY_IMP_ORG_NAME = "impersonated_org_name"

        fun openSecurePrefs(context: Context): SharedPreferences {
            val secure = tryCreateEncrypted(context)
                ?: run {
                    Log.w(TAG, "EncryptedSharedPreferences init failed, deleting and retrying")
                    context.deleteSharedPreferences(PREFS_NAME_SECURE)
                    tryCreateEncrypted(context)
                }
                ?: run {
                    Log.e(TAG, "EncryptedSharedPreferences unavailable, falling back to plain prefs")
                    context.getSharedPreferences(PREFS_NAME_SECURE, Context.MODE_PRIVATE)
                }
            migrateLegacyIfNeeded(context, secure)
            return secure
        }

        private fun tryCreateEncrypted(context: Context): SharedPreferences? = try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME_SECURE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (t: Throwable) {
            Log.w(TAG, "tryCreateEncrypted failed: ${t.message}")
            null
        }

        /**
         * Si existen prefs planos viejos (instalación previa anterior al cifrado),
         * copiamos los valores al store cifrado y borramos el archivo viejo.
         * Sólo migramos las keys que conocemos (no copiamos basura).
         */
        private fun migrateLegacyIfNeeded(context: Context, target: SharedPreferences) {
            val legacy = context.getSharedPreferences(PREFS_NAME_LEGACY, Context.MODE_PRIVATE)
            if (legacy.all.isEmpty()) return
            try {
                target.edit().apply {
                    legacy.getString(KEY_ACCESS_TOKEN, null)?.let { putString(KEY_ACCESS_TOKEN, it) }
                    legacy.getString(KEY_REFRESH_TOKEN, null)?.let { putString(KEY_REFRESH_TOKEN, it) }
                    legacy.getString(KEY_USER_ID, null)?.let { putString(KEY_USER_ID, it) }
                    legacy.getString(KEY_USER_EMAIL, null)?.let { putString(KEY_USER_EMAIL, it) }
                    legacy.getString(KEY_USER_NAME, null)?.let { putString(KEY_USER_NAME, it) }
                    legacy.getString(KEY_USER_ROLE, null)?.let { putString(KEY_USER_ROLE, it) }
                    legacy.getString(KEY_OWNER_L1_ID, null)?.let { putString(KEY_OWNER_L1_ID, it) }
                    legacy.getString(KEY_IMP_ORG_ID, null)?.let { putString(KEY_IMP_ORG_ID, it) }
                    legacy.getString(KEY_IMP_ORG_NAME, null)?.let { putString(KEY_IMP_ORG_NAME, it) }
                }.apply()
                legacy.edit().clear().apply()
                context.deleteSharedPreferences(PREFS_NAME_LEGACY)
                Log.i(TAG, "Migrated legacy session prefs to encrypted store")
            } catch (t: Throwable) {
                Log.w(TAG, "Legacy migration failed: ${t.message}")
            }
        }
    }

    // ── Tokens ─────────────────────────────────────────────────────────────
    var accessToken: String?
        get() = prefs.getString(KEY_ACCESS_TOKEN, null)
        set(value) { prefs.edit().putString(KEY_ACCESS_TOKEN, value).apply() }

    var refreshToken: String?
        get() = prefs.getString(KEY_REFRESH_TOKEN, null)
        set(value) { prefs.edit().putString(KEY_REFRESH_TOKEN, value).apply() }

    // ── User info ──────────────────────────────────────────────────────────
    var userId: String?
        get() = prefs.getString(KEY_USER_ID, null)
        set(value) { prefs.edit().putString(KEY_USER_ID, value).apply() }

    var userEmail: String?
        get() = prefs.getString(KEY_USER_EMAIL, null)
        set(value) { prefs.edit().putString(KEY_USER_EMAIL, value).apply() }

    var userName: String?
        get() = prefs.getString(KEY_USER_NAME, null)
        set(value) { prefs.edit().putString(KEY_USER_NAME, value).apply() }

    var userRole: String?
        get() = prefs.getString(KEY_USER_ROLE, null)
        set(value) { prefs.edit().putString(KEY_USER_ROLE, value).apply() }

    var ownerL1Id: String?
        get() = prefs.getString(KEY_OWNER_L1_ID, null)
        set(value) { prefs.edit().putString(KEY_OWNER_L1_ID, value).apply() }

    // ── Impersonación ──────────────────────────────────────────────────────
    var impersonatedOrgId: String?
        get() = prefs.getString(KEY_IMP_ORG_ID, null)
        set(value) { prefs.edit().putString(KEY_IMP_ORG_ID, value).apply() }

    var impersonatedOrgName: String?
        get() = prefs.getString(KEY_IMP_ORG_NAME, null)
        set(value) { prefs.edit().putString(KEY_IMP_ORG_NAME, value).apply() }

    // ── Helpers ────────────────────────────────────────────────────────────

    /** Hay sesión persistida si tenemos al menos accessToken + userId + role. */
    val hasPersistedSession: Boolean
        get() = !accessToken.isNullOrBlank() &&
                !userId.isNullOrBlank() &&
                !userRole.isNullOrBlank()

    /** Guarda en una sola transacción la info completa del user después del login. */
    fun saveSession(
        accessToken: String,
        refreshToken: String,
        userId: String,
        userEmail: String,
        userName: String,
        userRole: String,
        ownerL1Id: String?
    ) {
        prefs.edit().apply {
            putString(KEY_ACCESS_TOKEN, accessToken)
            putString(KEY_REFRESH_TOKEN, refreshToken)
            putString(KEY_USER_ID, userId)
            putString(KEY_USER_EMAIL, userEmail)
            putString(KEY_USER_NAME, userName)
            putString(KEY_USER_ROLE, userRole)
            putString(KEY_OWNER_L1_ID, ownerL1Id)
            // Login NUEVO siempre limpia impersonación previa.
            remove(KEY_IMP_ORG_ID)
            remove(KEY_IMP_ORG_NAME)
        }.apply()
    }

    /** Persiste impersonación. */
    fun saveImpersonation(orgId: String, orgName: String) {
        prefs.edit().apply {
            putString(KEY_IMP_ORG_ID, orgId)
            putString(KEY_IMP_ORG_NAME, orgName)
        }.apply()
    }

    fun clearImpersonation() {
        prefs.edit().apply {
            remove(KEY_IMP_ORG_ID)
            remove(KEY_IMP_ORG_NAME)
        }.apply()
    }

    /** Limpia TODO al cerrar sesión. */
    fun clearAll() {
        prefs.edit().clear().apply()
    }
}
