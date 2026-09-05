package com.femexfut.services

import com.femexfut.models.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import java.io.File
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Orquesta el envío del PDF de la cédula por mail a los DTs de ambos
 * equipos, y deja un registro en `email_log` por cada destinatario.
 *
 * Async — `notifySheetClosedAsync` no bloquea al caller. Si falla, queda
 * registrado pero no rompe el flow del cierre.
 */
class CedulaNotificationService(
    private val emailService: EmailService = EmailServiceFactory.fromEnv(),
    @Suppress("unused") private val pdfGenerationService: PdfGenerationService = PdfGenerationService()
) {

    private val logger = org.slf4j.LoggerFactory.getLogger("CedulaNotification")
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /**
     * Fire-and-forget. Lanza la notificación en background.
     */
    fun notifySheetClosedAsync(
        matchId: UUID,
        ownerL1Id: UUID,
        triggerEvent: String,
        actorId: UUID?
    ) {
        scope.launch {
            try {
                notifySheetClosed(matchId, ownerL1Id, triggerEvent, actorId)
            } catch (e: Exception) {
                logger.error("Failed to send cédula notification for match $matchId", e)
            }
        }
    }

    private fun notifySheetClosed(
        matchId: UUID,
        ownerL1Id: UUID,
        triggerEvent: String,
        actorId: UUID?
    ) {
        // 1. Cargar contexto en una sola transacción
        val ctx = transaction { loadContext(matchId, ownerL1Id) } ?: run {
            logger.warn("No se encontró match/sheet para $matchId — skip notificación")
            return
        }

        if (ctx.pdfUrl.isNullOrBlank()) {
            logger.warn("Sheet de match $matchId no tiene pdfUrl — skip notificación")
            return
        }

        // 2. Leer el PDF
        val pdfFile = File(ctx.pdfUrl)
        if (!pdfFile.exists()) {
            logger.warn("PDF no existe en disco: ${ctx.pdfUrl} — skip notificación")
            return
        }
        val pdfBytes = pdfFile.readBytes()
        val shortId = matchId.toString().take(8)
        val attachmentName = "cedula-$shortId.pdf"

        // 3. Recolectar destinatarios (DTs con email)
        val recipients = ctx.dtRecipients.filter { !it.email.isNullOrBlank() }
        if (recipients.isEmpty()) {
            logger.warn("Ningún DT con email para match $matchId — skip notificación")
            return
        }

        val isUpdate = triggerEvent == "SHEET_ADMIN_MODIFIED"
        val baseSubject = "Cédula del partido ${ctx.homeTeamName} vs ${ctx.awayTeamName}" +
            (ctx.matchday?.let { " - Jornada $it" } ?: "")
        val subject = if (isUpdate) "[Actualizada] $baseSubject" else baseSubject

        // 4. Enviar a cada destinatario y persistir log
        for (r in recipients) {
            val body = buildHtmlBody(ctx, r.userName, isUpdate)
            val attemptedAt = OffsetDateTime.now()
            var status = if (emailService.providerName == "log") "MOCKED" else "SENT"
            var errorMessage: String? = null
            var sentAt: OffsetDateTime? = null

            try {
                emailService.send(
                    to = listOf(r.email!!),
                    subject = subject,
                    bodyHtml = body,
                    attachmentName = attachmentName,
                    attachmentBytes = pdfBytes
                )
                sentAt = if (status == "SENT") OffsetDateTime.now() else null
            } catch (e: Exception) {
                status = "FAILED"
                errorMessage = e.message?.take(2000) ?: e.javaClass.simpleName
                logger.error("Fallo enviando cédula a ${r.email} (match $matchId)", e)
            }

            try {
                transaction {
                    EmailLog.insert {
                        it[EmailLog.ownerL1Id] = ownerL1Id
                        it[EmailLog.matchId] = matchId
                        it[EmailLog.sheetId] = ctx.sheetId
                        it[recipientEmail] = r.email!!
                        it[recipientUserId] = r.userId
                        it[EmailLog.subject] = subject
                        it[bodySummary] = body.take(500)
                        it[EmailLog.triggerEvent] = triggerEvent
                        it[hasAttachment] = true
                        it[attachmentSizeBytes] = pdfBytes.size
                        it[EmailLog.status] = status
                        it[EmailLog.errorMessage] = errorMessage
                        it[EmailLog.attemptedAt] = attemptedAt
                        it[EmailLog.sentAt] = sentAt
                        it[createdBy] = actorId
                    }
                }
            } catch (e: Exception) {
                logger.error("Falló persistir email_log para match $matchId / ${r.email}", e)
            }
        }
    }

    // ── Loading & rendering ──

    private data class DtRecipient(val userId: UUID?, val email: String?, val userName: String)

    private data class Context(
        val sheetId: UUID,
        val status: String,
        val pdfUrl: String?,
        val tournamentName: String,
        val matchday: Int?,
        val matchDate: OffsetDateTime?,
        val homeTeamName: String,
        val awayTeamName: String,
        val homeScore: Int,
        val awayScore: Int,
        val dtRecipients: List<DtRecipient>
    )

    private fun loadContext(matchId: UUID, ownerL1Id: UUID): Context? {
        val matchRow = Matches.selectAll()
            .where { (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id) }
            .firstOrNull() ?: return null
        val sheetRow = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }
            .firstOrNull() ?: return null

        val homeTeamId = matchRow[Matches.homeTeamId]
        val awayTeamId = matchRow[Matches.awayTeamId]
        val homeName = Teams.selectAll().where { Teams.id eq homeTeamId }
            .firstOrNull()?.get(Teams.name) ?: "Local"
        val awayName = Teams.selectAll().where { Teams.id eq awayTeamId }
            .firstOrNull()?.get(Teams.name) ?: "Visitante"
        val tournamentName = Tournaments.selectAll()
            .where { Tournaments.id eq matchRow[Matches.tournamentId] }
            .firstOrNull()?.get(Tournaments.name) ?: "—"

        val dts = mutableListOf<DtRecipient>()
        for (teamId in listOf(homeTeamId, awayTeamId)) {
            val dtRows = DtTeams.selectAll().where { DtTeams.teamId eq teamId }.toList()
            if (dtRows.isEmpty()) {
                logger.warn("Equipo $teamId no tiene DT asignado — skip destinatario")
                continue
            }
            for (dtRow in dtRows) {
                val userId = dtRow[DtTeams.userId]
                val userRow = Users.selectAll().where { Users.id eq userId }.firstOrNull()
                if (userRow == null) {
                    logger.warn("DT user $userId no encontrado")
                    continue
                }
                val email = userRow[Users.email]
                val name = userRow[Users.name]
                if (email.isBlank()) {
                    logger.warn("DT $userId ($name) no tiene email — skip")
                    continue
                }
                dts.add(DtRecipient(userId = userId, email = email, userName = name))
            }
        }

        return Context(
            sheetId = sheetRow[MatchRefereeSheets.id],
            status = sheetRow[MatchRefereeSheets.status],
            pdfUrl = sheetRow[MatchRefereeSheets.pdfUrl],
            tournamentName = tournamentName,
            matchday = matchRow[Matches.matchday],
            matchDate = matchRow[Matches.matchDate],
            homeTeamName = homeName,
            awayTeamName = awayName,
            homeScore = matchRow[Matches.homeScore],
            awayScore = matchRow[Matches.awayScore],
            dtRecipients = dts
        )
    }

    private fun buildHtmlBody(ctx: Context, dtName: String, isUpdate: Boolean): String {
        val fecha = ctx.matchDate?.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) ?: "—"
        val resultado = if (ctx.status == "CLOSED") "${ctx.homeScore} - ${ctx.awayScore}" else "—"
        val statusLabel = when (ctx.status) {
            "CLOSED" -> "Cerrada"
            "DEFAULT" -> "DEFAULT"
            else -> ctx.status
        }
        val updateNote = if (isUpdate) {
            """<p style="color: orange;"><strong>Nota:</strong> Esta cédula fue modificada por la administración después de su cierre original.</p>"""
        } else ""

        return """
<html>
<body style="font-family: Arial, sans-serif; max-width: 600px;">
  <h2>Cédula del partido</h2>
  <p>Estimado/a <strong>${escapeHtml(dtName)}</strong>,</p>
  <p>Adjuntamos la cédula arbitral del partido:</p>
  <ul>
    <li><strong>Torneo:</strong> ${escapeHtml(ctx.tournamentName)}</li>
    <li><strong>Jornada:</strong> ${ctx.matchday?.toString() ?: "—"}</li>
    <li><strong>Fecha:</strong> $fecha</li>
    <li><strong>Local:</strong> ${escapeHtml(ctx.homeTeamName)}</li>
    <li><strong>Visitante:</strong> ${escapeHtml(ctx.awayTeamName)}</li>
    <li><strong>Resultado:</strong> $resultado</li>
    <li><strong>Estado:</strong> $statusLabel</li>
  </ul>
  $updateNote
  <p>Ante cualquier observación, comunicate con el organizador.</p>
  <hr/>
  <p style="font-size: 12px; color: gray;">FemexFut — Cédula generada automáticamente.</p>
</body>
</html>
        """.trimIndent()
    }

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
