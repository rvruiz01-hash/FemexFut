package com.femexfut.routes

import com.femexfut.middleware.getOwnerL1Id
import com.femexfut.middleware.requireFullAdmin
import com.femexfut.models.ApiResponse
import com.femexfut.models.EmailLog
import com.femexfut.models.EmailLogResponse
import com.femexfut.models.Users
import io.ktor.server.auth.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID

/**
 * Endpoint admin para inspeccionar el log de emails de cédula (Fase D-5).
 *
 *   GET /admin/email-log?matchId=&status=&limit=50  — full admin only
 */
fun Route.emailLogRoutes() {
    authenticate("auth-jwt") {
        route("/admin/email-log") {
            get {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val matchId = call.request.queryParameters["matchId"]?.let { UUID.fromString(it) }
                val statusFilter = call.request.queryParameters["status"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 500) ?: 50

                val rows = transaction {
                    val raw = EmailLog.selectAll()
                        .where {
                            var cond = EmailLog.ownerL1Id eq ownerL1Id
                            if (matchId != null) cond = cond and (EmailLog.matchId eq matchId)
                            if (!statusFilter.isNullOrBlank()) cond = cond and (EmailLog.status eq statusFilter)
                            cond
                        }
                        .orderBy(EmailLog.attemptedAt, SortOrder.DESC)
                        .limit(limit)
                        .toList()

                    raw.map { row ->
                        val userName = row[EmailLog.recipientUserId]?.let { uid ->
                            Users.selectAll().where { Users.id eq uid }
                                .firstOrNull()?.get(Users.name)
                        }
                        EmailLogResponse(
                            id = row[EmailLog.id].toString(),
                            matchId = row[EmailLog.matchId]?.toString(),
                            sheetId = row[EmailLog.sheetId]?.toString(),
                            recipientEmail = row[EmailLog.recipientEmail],
                            recipientUserName = userName,
                            subject = row[EmailLog.subject],
                            triggerEvent = row[EmailLog.triggerEvent],
                            status = row[EmailLog.status],
                            errorMessage = row[EmailLog.errorMessage],
                            hasAttachment = row[EmailLog.hasAttachment],
                            attachmentSizeBytes = row[EmailLog.attachmentSizeBytes],
                            attemptedAt = row[EmailLog.attemptedAt].toString(),
                            sentAt = row[EmailLog.sentAt]?.toString()
                        )
                    }
                }
                call.respond(ApiResponse(success = true, data = rows))
            }
        }
    }
}
