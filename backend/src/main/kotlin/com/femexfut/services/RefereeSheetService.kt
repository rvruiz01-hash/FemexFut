package com.femexfut.services

import com.femexfut.config.AuthorizationException
import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

/**
 * Cédula arbitral por partido. Nace PENDING automáticamente con el match.
 *
 *  - Mientras está PENDING / IN_REVIEW: editan el árbitro asignado o admin (L1/L2/SUPER).
 *  - Al cerrar (CLOSED o DEFAULT): sólo admin puede modificar; cada cambio queda
 *    auditado en admin_modified_by/at.
 *
 * El primer evento que entra cuando la cédula está PENDING la transiciona
 * automáticamente a IN_REVIEW (la cédula "se abrió").
 */
class RefereeSheetService(
    private val suspensionService: PlayerSuspensionService = PlayerSuspensionService(),
    private val pdfGenerationService: PdfGenerationService = PdfGenerationService(),
    private val notificationService: CedulaNotificationService = CedulaNotificationService()
) {

    private val FULL_ADMIN_ROLES = setOf("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")

    /**
     * Devuelve la cédula del match, con sus events. Si por algún motivo no
     * existe (match viejo previo al backfill, race), la crea PENDING al vuelo.
     */
    fun getByMatch(matchId: UUID, ownerL1Id: UUID): RefereeSheetResponse = transaction {
        validateMatch(matchId, ownerL1Id)
        ensureSheet(matchId, null)
        loadSheet(matchId)
    }

    fun update(
        matchId: UUID,
        request: UpdateRefereeSheetRequest,
        actorId: UUID,
        actorRole: String,
        ownerL1Id: UUID
    ): RefereeSheetResponse = transaction {
        validateMatch(matchId, ownerL1Id)
        ensureSheet(matchId, actorId)
        val row = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }.first()
        val currentStatus = row[MatchRefereeSheets.status]

        if (!canEditSheet(matchId, actorId, actorRole, currentStatus)) {
            throw AuthorizationException("No autorizado a editar esta cédula")
        }

        val now = OffsetDateTime.now()
        val newStatus = if (currentStatus == "PENDING") "IN_REVIEW" else currentStatus
        val isAdmin = actorRole in FULL_ADMIN_ROLES
        val isAdminMod = isAdmin && (currentStatus == "CLOSED" || currentStatus == "DEFAULT")

        MatchRefereeSheets.update({ MatchRefereeSheets.matchId eq matchId }) {
            it[status] = newStatus
            request.summaryNotes?.let { v -> it[summaryNotes] = v }
            request.captainHomePlayerId?.let { v -> it[captainHomePlayerId] = UUID.fromString(v) }
            request.captainAwayPlayerId?.let { v -> it[captainAwayPlayerId] = UUID.fromString(v) }
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
            it[syncVersion] = row[MatchRefereeSheets.syncVersion] + 1L
            if (isAdminMod) {
                it[adminModifiedBy] = actorId
                it[adminModifiedAt] = now
            }
        }
        val trigger = if (isAdminMod) "SHEET_ADMIN_MODIFIED" else null
        regeneratePdf(matchId, ownerL1Id, trigger, actorId)
        loadSheet(matchId)
    }

    fun close(
        matchId: UUID,
        request: CloseRefereeSheetRequest,
        actorId: UUID,
        actorRole: String,
        ownerL1Id: UUID
    ): RefereeSheetResponse = transaction {
        validateMatch(matchId, ownerL1Id)
        ensureSheet(matchId, actorId)
        val row = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }.first()
        val currentStatus = row[MatchRefereeSheets.status]

        if (currentStatus == "CLOSED" || currentStatus == "DEFAULT") {
            throw IllegalArgumentException("La cédula ya está cerrada")
        }
        if (!canEditSheet(matchId, actorId, actorRole, currentStatus)) {
            throw AuthorizationException("No autorizado a cerrar esta cédula")
        }

        // D-2: validar firmas en payload (si vienen) antes de persistir.
        request.signatureReferee?.let { validateSignature(it, "árbitro") }
        request.signatureHomeCaptain?.let { validateSignature(it, "capitán local") }
        request.signatureAwayCaptain?.let { validateSignature(it, "capitán visitante") }

        // Resolver firmas finales = lo que ya estaba + lo que viene en este request.
        val finalRefereeSig = request.signatureReferee ?: row[MatchRefereeSheets.signatureReferee]
        val finalHomeCapSig = request.signatureHomeCaptain ?: row[MatchRefereeSheets.signatureHomeCaptain]
        val finalAwayCapSig = request.signatureAwayCaptain ?: row[MatchRefereeSheets.signatureAwayCaptain]

        val missing = buildList {
            if (finalRefereeSig.isNullOrBlank()) add("árbitro central")
            if (finalHomeCapSig.isNullOrBlank()) add("capitán local")
            if (finalAwayCapSig.isNullOrBlank()) add("capitán visitante")
        }
        if (missing.isNotEmpty()) {
            throw IllegalArgumentException("Faltan firmas: ${missing.joinToString(", ")}")
        }

        val now = OffsetDateTime.now()
        MatchRefereeSheets.update({ MatchRefereeSheets.matchId eq matchId }) {
            it[status] = "CLOSED"
            request.summaryNotes?.let { v -> it[summaryNotes] = v }
            request.captainHomePlayerId?.let { v -> it[captainHomePlayerId] = UUID.fromString(v) }
            request.captainAwayPlayerId?.let { v -> it[captainAwayPlayerId] = UUID.fromString(v) }
            request.signatureReferee?.let { v -> it[signatureReferee] = v }
            request.signatureHomeCaptain?.let { v -> it[signatureHomeCaptain] = v }
            request.signatureAwayCaptain?.let { v -> it[signatureAwayCaptain] = v }
            it[closedBy] = actorId
            it[closedAt] = now
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
            it[syncVersion] = row[MatchRefereeSheets.syncVersion] + 1L
        }
        // D-3: aplicar este partido a las suspensiones modo "partidos" de los
        // jugadores de ambos equipos. Sólo en CLOSED (no DEFAULT).
        suspensionService.applyMatchToSuspensions(matchId, ownerL1Id)
        regeneratePdf(matchId, ownerL1Id, "SHEET_CLOSED", actorId)
        loadSheet(matchId)
    }

    /**
     * D-2: persiste firmas en la cédula (parcial — sólo lo que venga non-null).
     * Mientras IN_REVIEW/PENDING: árbitro o admin. CLOSED/DEFAULT: sólo admin
     * (con audit en admin_modified_*).
     */
    fun saveSignatures(
        matchId: UUID,
        request: SaveSignaturesRequest,
        actorId: UUID,
        actorRole: String,
        ownerL1Id: UUID
    ): RefereeSheetResponse = transaction {
        validateMatch(matchId, ownerL1Id)
        ensureSheet(matchId, actorId)
        val row = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }.first()
        val currentStatus = row[MatchRefereeSheets.status]

        if (!canEditSheet(matchId, actorId, actorRole, currentStatus)) {
            throw AuthorizationException("No autorizado a editar las firmas de esta cédula")
        }

        request.signatureReferee?.let { validateSignature(it, "árbitro") }
        request.signatureHomeCaptain?.let { validateSignature(it, "capitán local") }
        request.signatureAwayCaptain?.let { validateSignature(it, "capitán visitante") }

        val now = OffsetDateTime.now()
        val newStatus = if (currentStatus == "PENDING") "IN_REVIEW" else currentStatus
        val isAdmin = actorRole in FULL_ADMIN_ROLES
        val isAdminMod = isAdmin && (currentStatus == "CLOSED" || currentStatus == "DEFAULT")

        MatchRefereeSheets.update({ MatchRefereeSheets.matchId eq matchId }) {
            it[status] = newStatus
            request.signatureReferee?.let { v -> it[signatureReferee] = v }
            request.signatureHomeCaptain?.let { v -> it[signatureHomeCaptain] = v }
            request.signatureAwayCaptain?.let { v -> it[signatureAwayCaptain] = v }
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
            it[syncVersion] = row[MatchRefereeSheets.syncVersion] + 1L
            if (isAdminMod) {
                it[adminModifiedBy] = actorId
                it[adminModifiedAt] = now
            }
        }
        val trigger = if (isAdminMod) "SHEET_ADMIN_MODIFIED" else null
        regeneratePdf(matchId, ownerL1Id, trigger, actorId)
        loadSheet(matchId)
    }

    /**
     * Acepta `data:image/png;base64,...` o raw base64. Rechaza > 200 KB.
     */
    private fun validateSignature(sig: String, label: String) {
        if (sig.isBlank()) throw IllegalArgumentException("Firma de $label vacía")
        if (sig.length > 200 * 1024) {
            throw IllegalArgumentException("Firma de $label demasiado grande (>200KB)")
        }
        val payload = if (sig.startsWith("data:image/")) {
            val comma = sig.indexOf(',')
            if (comma < 0) throw IllegalArgumentException("Firma de $label en formato inválido")
            sig.substring(comma + 1)
        } else sig
        // sanity: payload debería ser base64-ish
        if (payload.isBlank() || !payload.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' || it == '\n' || it == '\r' }) {
            throw IllegalArgumentException("Firma de $label no es base64 válido")
        }
    }

    fun markDefault(
        matchId: UUID,
        request: DefaultRefereeSheetRequest,
        actorId: UUID,
        actorRole: String,
        ownerL1Id: UUID
    ): RefereeSheetResponse = transaction {
        validateMatch(matchId, ownerL1Id)
        ensureSheet(matchId, actorId)
        val row = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }.first()
        val currentStatus = row[MatchRefereeSheets.status]

        if (currentStatus == "CLOSED" || currentStatus == "DEFAULT") {
            throw IllegalArgumentException("La cédula ya está cerrada")
        }
        if (!canEditSheet(matchId, actorId, actorRole, currentStatus)) {
            throw AuthorizationException("No autorizado a marcar DEFAULT esta cédula")
        }
        if (request.defaultReason.isBlank()) {
            throw IllegalArgumentException("Tenés que indicar el motivo del DEFAULT")
        }

        val now = OffsetDateTime.now()
        MatchRefereeSheets.update({ MatchRefereeSheets.matchId eq matchId }) {
            it[status] = "DEFAULT"
            it[defaultReason] = request.defaultReason
            it[closedBy] = actorId
            it[closedAt] = now
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
            it[syncVersion] = row[MatchRefereeSheets.syncVersion] + 1L
        }

        // Aún cuando el partido se decide por DEFAULT, la jornada cuenta como
        // cumplida para los jugadores suspendidos: estuvieron sancionados de
        // todos modos esa fecha (no podían jugar). Decisión confirmada por el
        // owner: tanto ganar como perder por default consume un partido de
        // sanción para los players de ambos equipos.
        suspensionService.applyMatchToSuspensions(matchId, ownerL1Id)

        regeneratePdf(matchId, ownerL1Id, "SHEET_DEFAULT", actorId)
        loadSheet(matchId)
    }

    /** Reabrir: SÓLO admin. */
    fun reopen(matchId: UUID, actorId: UUID, actorRole: String, ownerL1Id: UUID): RefereeSheetResponse = transaction {
        if (actorRole !in FULL_ADMIN_ROLES) {
            throw AuthorizationException("Sólo admin puede reabrir una cédula cerrada")
        }
        validateMatch(matchId, ownerL1Id)
        ensureSheet(matchId, actorId)
        val row = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }.first()
        val currentStatus = row[MatchRefereeSheets.status]
        if (currentStatus != "CLOSED" && currentStatus != "DEFAULT") {
            throw IllegalArgumentException("Sólo se puede reabrir una cédula CLOSED o DEFAULT")
        }
        val now = OffsetDateTime.now()
        MatchRefereeSheets.update({ MatchRefereeSheets.matchId eq matchId }) {
            it[status] = "IN_REVIEW"
            it[adminModifiedBy] = actorId
            it[adminModifiedAt] = now
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
            it[syncVersion] = row[MatchRefereeSheets.syncVersion] + 1L
        }
        loadSheet(matchId)
    }

    // ── Events CRUD ──

    fun addEvent(
        matchId: UUID,
        request: MatchEventRefereeRequest,
        actorId: UUID,
        actorRole: String,
        ownerL1Id: UUID
    ): MatchEventRefereeResponse = transaction {
        validateMatch(matchId, ownerL1Id)
        ensureSheet(matchId, actorId)
        val sheetRow = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }.first()
        val currentStatus = sheetRow[MatchRefereeSheets.status]

        if (!canEditSheet(matchId, actorId, actorRole, currentStatus)) {
            throw AuthorizationException("No autorizado a editar esta cédula")
        }

        val now = OffsetDateTime.now()
        val eventId = MatchEvents.insert {
            it[MatchEvents.matchId] = matchId
            it[type] = request.type
            it[playerId] = request.playerId?.let { p -> UUID.fromString(p) }
            it[teamId] = UUID.fromString(request.teamId)
            it[minute] = request.minute
            it[half] = request.half
            it[extraPlayerId] = request.extraPlayerId?.let { p -> UUID.fromString(p) }
            it[reason] = request.reason
            it[goalType] = request.goalType
            it[extraData] = request.extraData ?: "{}"
            it[createdAt] = now
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[createdBy] = actorId
            it[lastModifiedBy] = actorId
        } get MatchEvents.id

        bumpSheetActivity(matchId, actorId, actorRole, currentStatus, now)
        val isAdminMod = actorRole in FULL_ADMIN_ROLES &&
            (currentStatus == "CLOSED" || currentStatus == "DEFAULT")
        val trigger = if (isAdminMod) "SHEET_ADMIN_MODIFIED" else null
        regeneratePdf(matchId, ownerL1Id, trigger, actorId)

        MatchEvents.selectAll().where { MatchEvents.id eq eventId }.first().toEventResponse()
    }

    fun updateEvent(
        matchId: UUID,
        eventId: UUID,
        request: MatchEventRefereeRequest,
        actorId: UUID,
        actorRole: String,
        ownerL1Id: UUID
    ): MatchEventRefereeResponse = transaction {
        validateMatch(matchId, ownerL1Id)
        val sheetRow = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }.firstOrNull()
            ?: throw NotFoundException("Cédula no encontrada")
        val currentStatus = sheetRow[MatchRefereeSheets.status]

        if (!canEditSheet(matchId, actorId, actorRole, currentStatus)) {
            throw AuthorizationException("No autorizado a editar esta cédula")
        }

        val existing = MatchEvents.selectAll()
            .where { (MatchEvents.id eq eventId) and (MatchEvents.matchId eq matchId) }
            .firstOrNull() ?: throw NotFoundException("Evento no encontrado")
        if (existing[MatchEvents.isDeleted]) throw NotFoundException("Evento no encontrado")

        val now = OffsetDateTime.now()
        MatchEvents.update({ MatchEvents.id eq eventId }) {
            it[type] = request.type
            it[playerId] = request.playerId?.let { p -> UUID.fromString(p) }
            it[teamId] = UUID.fromString(request.teamId)
            it[minute] = request.minute
            it[half] = request.half
            it[extraPlayerId] = request.extraPlayerId?.let { p -> UUID.fromString(p) }
            it[reason] = request.reason
            it[goalType] = request.goalType
            it[extraData] = request.extraData ?: "{}"
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
            it[syncVersion] = existing[MatchEvents.syncVersion] + 1L
        }

        bumpSheetActivity(matchId, actorId, actorRole, currentStatus, now)
        val isAdminMod = actorRole in FULL_ADMIN_ROLES &&
            (currentStatus == "CLOSED" || currentStatus == "DEFAULT")
        val trigger = if (isAdminMod) "SHEET_ADMIN_MODIFIED" else null
        regeneratePdf(matchId, ownerL1Id, trigger, actorId)

        MatchEvents.selectAll().where { MatchEvents.id eq eventId }.first().toEventResponse()
    }

    fun deleteEvent(
        matchId: UUID,
        eventId: UUID,
        actorId: UUID,
        actorRole: String,
        ownerL1Id: UUID
    ) = transaction {
        validateMatch(matchId, ownerL1Id)
        val sheetRow = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }.firstOrNull()
            ?: throw NotFoundException("Cédula no encontrada")
        val currentStatus = sheetRow[MatchRefereeSheets.status]
        if (!canEditSheet(matchId, actorId, actorRole, currentStatus)) {
            throw AuthorizationException("No autorizado a editar esta cédula")
        }
        val existing = MatchEvents.selectAll()
            .where { (MatchEvents.id eq eventId) and (MatchEvents.matchId eq matchId) }
            .firstOrNull() ?: throw NotFoundException("Evento no encontrado")

        val now = OffsetDateTime.now()
        MatchEvents.update({ MatchEvents.id eq eventId }) {
            it[isDeleted] = true
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
        }
        bumpSheetActivity(matchId, actorId, actorRole, currentStatus, now)
        val isAdminMod = actorRole in FULL_ADMIN_ROLES &&
            (currentStatus == "CLOSED" || currentStatus == "DEFAULT")
        val trigger = if (isAdminMod) "SHEET_ADMIN_MODIFIED" else null
        regeneratePdf(matchId, ownerL1Id, trigger, actorId)
        Unit
    }

    // ── Permisos ──

    fun canEditSheet(matchId: UUID, actorId: UUID, actorRole: String, currentStatus: String): Boolean {
        // Admin siempre puede.
        if (actorRole in FULL_ADMIN_ROLES) return true
        // Árbitro asignado puede mientras NO esté cerrada.
        if ((currentStatus == "PENDING" || currentStatus == "IN_REVIEW") && actorRole == "ARBITRO") {
            return transaction {
                MatchReferees.selectAll().where {
                    (MatchReferees.matchId eq matchId) and (MatchReferees.userId eq actorId)
                }.any()
            }
        }
        return false
    }

    // ── Helpers ──

    private fun validateMatch(matchId: UUID, ownerL1Id: UUID) {
        Matches.selectAll()
            .where { (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id) and (Matches.isDeleted eq false) }
            .firstOrNull() ?: throw NotFoundException("Partido no encontrado")
    }

    /** Asegura que exista la cédula para el match (legacy / safety). */
    private fun ensureSheet(matchId: UUID, actorId: UUID?) {
        val exists = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }.any()
        if (!exists) {
            val now = OffsetDateTime.now()
            MatchRefereeSheets.insert {
                it[MatchRefereeSheets.matchId] = matchId
                it[status] = "PENDING"
                it[createdAt] = now
                it[updatedAt] = now
                it[lastModifiedAt] = now
                it[createdBy] = actorId
                it[lastModifiedBy] = actorId
            }
        }
    }

    /**
     * Bump status PENDING→IN_REVIEW si aplica, actualiza audit, y si el actor
     * es admin y la cédula estaba cerrada, registra admin_modified_by/at.
     */
    private fun bumpSheetActivity(
        matchId: UUID,
        actorId: UUID,
        actorRole: String,
        currentStatus: String,
        now: OffsetDateTime
    ) {
        val isAdmin = actorRole in FULL_ADMIN_ROLES
        val isAdminMod = isAdmin && (currentStatus == "CLOSED" || currentStatus == "DEFAULT")
        val newStatus = if (currentStatus == "PENDING") "IN_REVIEW" else currentStatus
        MatchRefereeSheets.update({ MatchRefereeSheets.matchId eq matchId }) {
            it[status] = newStatus
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
            if (isAdminMod) {
                it[adminModifiedBy] = actorId
                it[adminModifiedAt] = now
            }
        }
    }

    /**
     * D-4: regenera el PDF si la cédula está CLOSED/DEFAULT. No falla la
     * transacción padre si algo va mal — el PDF no es crítico para el flujo.
     *
     * D-5: si el PDF se regenera OK y [triggerEvent] no es null, dispara
     * la notificación por email a los DTs de ambos equipos (async).
     */
    private fun regeneratePdf(
        matchId: UUID,
        ownerL1Id: UUID,
        triggerEvent: String? = null,
        actorId: UUID? = null
    ) {
        val row = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }.firstOrNull() ?: return
        val status = row[MatchRefereeSheets.status]
        if (status != "CLOSED" && status != "DEFAULT") return
        val sheetId = row[MatchRefereeSheets.id]
        var pdfOk = false
        try {
            val path = pdfGenerationService.generate(sheetId, matchId, ownerL1Id)
            MatchRefereeSheets.update({ MatchRefereeSheets.matchId eq matchId }) {
                it[pdfUrl] = path
            }
            pdfOk = true
        } catch (e: Exception) {
            org.slf4j.LoggerFactory.getLogger("PdfRegen")
                .error("Failed to regenerate PDF for sheet $sheetId: ${e.message}", e)
        }
        if (pdfOk && triggerEvent != null) {
            notificationService.notifySheetClosedAsync(matchId, ownerL1Id, triggerEvent, actorId)
        }
    }

    private fun loadSheet(matchId: UUID): RefereeSheetResponse {
        val row = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }.first()
        val events = MatchEvents.selectAll()
            .where { (MatchEvents.matchId eq matchId) and (MatchEvents.isDeleted eq false) }
            .orderBy(MatchEvents.minute)
            .map { it.toEventResponse() }
        return row.toSheetResponse(events)
    }

    private fun ResultRow.toEventResponse() = MatchEventRefereeResponse(
        id = this[MatchEvents.id].toString(),
        matchId = this[MatchEvents.matchId].toString(),
        type = this[MatchEvents.type],
        teamId = this[MatchEvents.teamId].toString(),
        playerId = this[MatchEvents.playerId]?.toString(),
        minute = this[MatchEvents.minute],
        half = this[MatchEvents.half],
        extraPlayerId = this[MatchEvents.extraPlayerId]?.toString(),
        reason = this[MatchEvents.reason],
        goalType = this[MatchEvents.goalType],
        extraData = this[MatchEvents.extraData],
        createdBy = this[MatchEvents.createdBy]?.toString(),
        createdAt = this[MatchEvents.createdAt].toString()
    )

    private fun ResultRow.toSheetResponse(events: List<MatchEventRefereeResponse>) = RefereeSheetResponse(
        id = this[MatchRefereeSheets.id].toString(),
        matchId = this[MatchRefereeSheets.matchId].toString(),
        status = this[MatchRefereeSheets.status],
        defaultReason = this[MatchRefereeSheets.defaultReason],
        summaryNotes = this[MatchRefereeSheets.summaryNotes],
        pdfUrl = this[MatchRefereeSheets.pdfUrl],
        signatureReferee = this[MatchRefereeSheets.signatureReferee],
        signatureHomeCaptain = this[MatchRefereeSheets.signatureHomeCaptain],
        signatureAwayCaptain = this[MatchRefereeSheets.signatureAwayCaptain],
        captainHomePlayerId = this[MatchRefereeSheets.captainHomePlayerId]?.toString(),
        captainAwayPlayerId = this[MatchRefereeSheets.captainAwayPlayerId]?.toString(),
        closedBy = this[MatchRefereeSheets.closedBy]?.toString(),
        closedAt = this[MatchRefereeSheets.closedAt]?.toString(),
        adminModifiedBy = this[MatchRefereeSheets.adminModifiedBy]?.toString(),
        adminModifiedAt = this[MatchRefereeSheets.adminModifiedAt]?.toString(),
        lastModifiedBy = this[MatchRefereeSheets.lastModifiedBy]?.toString(),
        lastModifiedAt = this[MatchRefereeSheets.lastModifiedAt].toString(),
        events = events,
        syncVersion = this[MatchRefereeSheets.syncVersion]
    )
}
