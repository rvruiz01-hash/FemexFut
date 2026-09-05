package com.femexfut.services

import com.femexfut.models.*
import com.lowagie.text.Chunk
import com.lowagie.text.Document
import com.lowagie.text.Element
import com.lowagie.text.Font
import com.lowagie.text.FontFactory
import com.lowagie.text.PageSize
import com.lowagie.text.Paragraph
import com.lowagie.text.Phrase
import com.lowagie.text.Rectangle
import com.lowagie.text.pdf.PdfPCell
import com.lowagie.text.pdf.PdfPTable
import com.lowagie.text.pdf.PdfPageEventHelper
import com.lowagie.text.pdf.PdfWriter
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import java.io.File
import java.io.FileOutputStream
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID

/**
 * Genera el PDF de una cédula arbitral CERRADA o DEFAULT.
 *
 * Salida: `data/pdfs/{sheetId}.pdf` (relativo al working dir del backend).
 * No cachea — sobrescribe en cada llamada.
 */
class PdfGenerationService {

    private val pdfDir = File("data/pdfs")

    private val titleFont: Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16f)
    private val sectionFont: Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12f)
    private val labelFont: Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10f)
    private val bodyFont: Font = FontFactory.getFont(FontFactory.HELVETICA, 10f)
    private val smallFont: Font = FontFactory.getFont(FontFactory.HELVETICA, 8f)

    fun generate(sheetId: UUID, matchId: UUID, ownerL1Id: UUID): String {
        if (!pdfDir.exists()) pdfDir.mkdirs()

        val data = transaction { loadData(matchId, ownerL1Id) }
        if (data.status != "CLOSED" && data.status != "DEFAULT") {
            throw IllegalStateException("No se puede generar PDF de cédula en estado ${data.status}")
        }

        val outFile = File(pdfDir, "$sheetId.pdf")
        FileOutputStream(outFile).use { out ->
            val doc = Document(PageSize.A4, 40f, 40f, 60f, 50f)
            val writer = PdfWriter.getInstance(doc, out)
            writer.pageEvent = FooterEvent(smallFont)
            doc.open()
            renderHeader(doc, data)
            renderMatchInfo(doc, data)
            if (data.status == "DEFAULT") {
                renderDefault(doc, data)
            } else {
                renderResult(doc, data)
                renderLineup(doc, "Alineación Local — ${data.homeTeamName}", data.homeLineup)
                renderLineup(doc, "Alineación Visitante — ${data.awayTeamName}", data.awayLineup)
                renderReferees(doc, data)
                renderEvents(doc, data)
                renderObservations(doc, data)
                renderSignatures(doc, data)
            }
            doc.close()
        }
        return "data/pdfs/$sheetId.pdf"
    }

    fun resolveFile(pdfUrl: String): File? {
        val f = File(pdfUrl)
        return if (f.exists() && f.isFile) f else null
    }

    // ── Rendering ──

    private fun renderHeader(doc: Document, data: SheetData) {
        val table = PdfPTable(2).apply {
            widthPercentage = 100f
            setWidths(floatArrayOf(1f, 1f))
        }
        table.addCell(cell(data.orgName ?: "—", labelFont, Element.ALIGN_LEFT, border = false))
        table.addCell(cell("CÉDULA ARBITRAL", titleFont, Element.ALIGN_RIGHT, border = false))
        doc.add(table)
        doc.add(Paragraph("Generado: ${formatTs(OffsetDateTime.now())}", smallFont))
        doc.add(spacer(8f))
    }

    private fun renderMatchInfo(doc: Document, data: SheetData) {
        doc.add(Paragraph("Datos del partido", sectionFont))
        doc.add(spacer(4f))
        val t = PdfPTable(2).apply {
            widthPercentage = 100f
            setWidths(floatArrayOf(1f, 3f))
        }
        kvRow(t, "Torneo", data.tournamentName)
        kvRow(t, "Jornada", data.matchday?.toString() ?: "—")
        kvRow(t, "Fecha", formatTs(data.matchDate))
        kvRow(t, "Local", data.homeTeamName)
        kvRow(t, "Visitante", data.awayTeamName)
        kvRow(t, "Estado", statusLabel(data.status))
        doc.add(t)
        doc.add(spacer(10f))
    }

    private fun renderDefault(doc: Document, data: SheetData) {
        doc.add(Paragraph("DEFAULT", sectionFont))
        doc.add(spacer(4f))
        doc.add(Paragraph("Motivo: ${data.defaultReason ?: "—"}", bodyFont))
    }

    private fun renderResult(doc: Document, data: SheetData) {
        doc.add(Paragraph("Resultado", sectionFont))
        doc.add(spacer(4f))
        doc.add(Paragraph(
            "${data.homeTeamName}  ${data.homeScore}  —  ${data.awayScore}  ${data.awayTeamName}",
            bodyFont
        ))
        doc.add(spacer(10f))
    }

    private fun renderLineup(doc: Document, title: String, lineup: TeamLineupData?) {
        doc.add(Paragraph(title, sectionFont))
        doc.add(spacer(4f))
        if (lineup == null) {
            doc.add(Paragraph("Sin alineación cargada", bodyFont))
            doc.add(spacer(10f))
            return
        }

        doc.add(Paragraph("Titulares", labelFont))
        val starters = PdfPTable(4).apply {
            widthPercentage = 100f
            setWidths(floatArrayOf(1f, 4f, 2f, 3f))
        }
        starters.addCell(headerCell("#"))
        starters.addCell(headerCell("Jugador"))
        starters.addCell(headerCell("Pos."))
        starters.addCell(headerCell("Notas"))
        if (lineup.starters.isEmpty()) {
            val empty = cell("Sin titulares", bodyFont, Element.ALIGN_CENTER)
            empty.colspan = 4
            starters.addCell(empty)
        } else {
            lineup.starters.forEach { p ->
                starters.addCell(cell(p.jerseyNumber?.toString() ?: "—", bodyFont))
                starters.addCell(cell(p.name, bodyFont))
                starters.addCell(cell(p.position, bodyFont))
                val notes = buildList {
                    if (p.id == lineup.captainPlayerId) add("Capitán")
                    if (p.id == lineup.goalkeeperPlayerId) add("Portero")
                }.joinToString(", ")
                starters.addCell(cell(notes, bodyFont))
            }
        }
        doc.add(starters)
        doc.add(spacer(6f))

        doc.add(Paragraph("Suplentes", labelFont))
        val subs = PdfPTable(4).apply {
            widthPercentage = 100f
            setWidths(floatArrayOf(1f, 4f, 2f, 3f))
        }
        subs.addCell(headerCell("#"))
        subs.addCell(headerCell("Jugador"))
        subs.addCell(headerCell("Pos."))
        subs.addCell(headerCell("Notas"))
        if (lineup.substitutes.isEmpty()) {
            val empty = cell("Sin suplentes", bodyFont, Element.ALIGN_CENTER)
            empty.colspan = 4
            subs.addCell(empty)
        } else {
            lineup.substitutes.forEach { p ->
                subs.addCell(cell(p.jerseyNumber?.toString() ?: "—", bodyFont))
                subs.addCell(cell(p.name, bodyFont))
                subs.addCell(cell(p.position, bodyFont))
                subs.addCell(cell(if (p.isBackupGoalkeeper) "Portero suplente" else "", bodyFont))
            }
        }
        doc.add(subs)
        doc.add(spacer(6f))

        doc.add(Paragraph("Cuerpo técnico", labelFont))
        if (lineup.staff.isEmpty()) {
            doc.add(Paragraph("Sin cuerpo técnico cargado", bodyFont))
        } else {
            val staff = PdfPTable(2).apply {
                widthPercentage = 100f
                setWidths(floatArrayOf(3f, 2f))
            }
            staff.addCell(headerCell("Nombre"))
            staff.addCell(headerCell("Rol"))
            lineup.staff.forEach { s ->
                staff.addCell(cell(s.name, bodyFont))
                staff.addCell(cell(s.role, bodyFont))
            }
            doc.add(staff)
        }
        doc.add(spacer(10f))
    }

    private fun renderReferees(doc: Document, data: SheetData) {
        doc.add(Paragraph("Árbitros asignados", sectionFont))
        doc.add(spacer(4f))
        if (data.referees.isEmpty()) {
            doc.add(Paragraph("Sin árbitros asignados", bodyFont))
        } else {
            val t = PdfPTable(3).apply {
                widthPercentage = 100f
                setWidths(floatArrayOf(2f, 3f, 2f))
            }
            t.addCell(headerCell("Rol"))
            t.addCell(headerCell("Nombre"))
            t.addCell(headerCell("Licencia"))
            data.referees.forEach { r ->
                t.addCell(cell(refereeRoleLabel(r.role), bodyFont))
                t.addCell(cell(r.name ?: "—", bodyFont))
                t.addCell(cell(r.licenseNumber ?: "—", bodyFont))
            }
            doc.add(t)
        }
        doc.add(spacer(10f))
    }

    private fun renderEvents(doc: Document, data: SheetData) {
        doc.add(Paragraph("Eventos", sectionFont))
        doc.add(spacer(4f))
        if (data.events.isEmpty()) {
            doc.add(Paragraph("Sin eventos registrados", bodyFont))
        } else {
            val t = PdfPTable(5).apply {
                widthPercentage = 100f
                setWidths(floatArrayOf(1f, 2f, 3f, 2f, 3f))
            }
            t.addCell(headerCell("Min"))
            t.addCell(headerCell("Tipo"))
            t.addCell(headerCell("Jugador"))
            t.addCell(headerCell("Equipo"))
            t.addCell(headerCell("Notas"))
            data.events.forEach { ev ->
                t.addCell(cell(ev.minute.toString(), bodyFont))
                t.addCell(cell(eventTypeLabel(ev.type), bodyFont))
                t.addCell(cell(ev.playerName ?: "—", bodyFont))
                t.addCell(cell(ev.teamName, bodyFont))
                val extra = buildList {
                    ev.goalType?.let { add(goalTypeLabel(it)) }
                    ev.extraPlayerName?.let { add("→ $it") }
                    ev.reason?.takeIf { it.isNotBlank() }?.let { add(it) }
                }.joinToString(" · ")
                t.addCell(cell(extra, bodyFont))
            }
            doc.add(t)
        }
        doc.add(spacer(10f))
    }

    private fun renderObservations(doc: Document, data: SheetData) {
        doc.add(Paragraph("Observaciones del árbitro", sectionFont))
        doc.add(spacer(4f))
        doc.add(Paragraph(
            if (data.summaryNotes.isNullOrBlank()) "Sin observaciones." else data.summaryNotes,
            bodyFont
        ))
        doc.add(spacer(10f))
    }

    private fun renderSignatures(doc: Document, data: SheetData) {
        doc.add(Paragraph("Firmas", sectionFont))
        doc.add(spacer(6f))
        val t = PdfPTable(3).apply {
            widthPercentage = 100f
            setWidths(floatArrayOf(1f, 1f, 1f))
        }
        t.addCell(signatureCell("Árbitro Central", data.signatureReferee, data.refereeCentralName))
        t.addCell(signatureCell("Capitán Local", data.signatureHomeCaptain, data.captainHomeName))
        t.addCell(signatureCell("Capitán Visitante", data.signatureAwayCaptain, data.captainAwayName))
        doc.add(t)
    }

    private fun signatureCell(role: String, sigBase64: String?, name: String?): PdfPCell {
        val cell = PdfPCell()
        cell.border = Rectangle.BOX
        cell.paddingTop = 6f
        cell.paddingBottom = 6f
        cell.horizontalAlignment = Element.ALIGN_CENTER
        cell.addElement(Paragraph(role, labelFont).apply { alignment = Element.ALIGN_CENTER })
        val imgBytes = sigBase64?.let { decodeSignature(it) }
        if (imgBytes != null) {
            try {
                val img = com.lowagie.text.Image.getInstance(imgBytes)
                img.scaleToFit(120f, 50f)
                img.alignment = Element.ALIGN_CENTER
                cell.addElement(img)
            } catch (_: Throwable) {
                cell.addElement(Paragraph("(firma)", smallFont).apply { alignment = Element.ALIGN_CENTER })
            }
        } else {
            cell.addElement(Paragraph(" ", bodyFont))
            cell.addElement(Paragraph("(sin firma)", smallFont).apply { alignment = Element.ALIGN_CENTER })
        }
        cell.addElement(Paragraph(name ?: "—", bodyFont).apply { alignment = Element.ALIGN_CENTER })
        return cell
    }

    private fun decodeSignature(sig: String): ByteArray? {
        return try {
            val payload = if (sig.startsWith("data:image/")) {
                val comma = sig.indexOf(',')
                if (comma < 0) return null
                sig.substring(comma + 1)
            } else sig
            Base64.getDecoder().decode(payload.replace("\n", "").replace("\r", ""))
        } catch (_: Throwable) {
            null
        }
    }

    // ── Helpers ──

    private fun headerCell(text: String): PdfPCell {
        val c = PdfPCell(Phrase(text, labelFont))
        c.backgroundColor = java.awt.Color(230, 230, 230)
        c.paddingTop = 4f
        c.paddingBottom = 4f
        return c
    }

    private fun cell(text: String, font: Font, align: Int = Element.ALIGN_LEFT, border: Boolean = true): PdfPCell {
        val c = PdfPCell(Phrase(text, font))
        c.horizontalAlignment = align
        c.paddingTop = 3f
        c.paddingBottom = 3f
        if (!border) c.border = Rectangle.NO_BORDER
        return c
    }

    private fun kvRow(t: PdfPTable, key: String, value: String) {
        t.addCell(cell(key, labelFont, border = false))
        t.addCell(cell(value, bodyFont, border = false))
    }

    private fun spacer(height: Float): Paragraph = Paragraph(" ", FontFactory.getFont(FontFactory.HELVETICA, height / 2f))

    private fun formatTs(ts: OffsetDateTime?): String {
        if (ts == null) return "—"
        return ts.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    }

    private fun statusLabel(s: String) = when (s) {
        "CLOSED" -> "CERRADA"
        "DEFAULT" -> "DEFAULT"
        "IN_REVIEW" -> "EN REVISIÓN"
        else -> s
    }

    private fun eventTypeLabel(t: String) = when (t) {
        "GOAL" -> "Gol"
        "YELLOW_CARD" -> "Tarjeta amarilla"
        "RED_CARD" -> "Tarjeta roja"
        "SECOND_YELLOW" -> "Doble amarilla"
        "SUBSTITUTION" -> "Cambio"
        "INJURY" -> "Lesión"
        "OWN_GOAL" -> "Autogol"
        "PENALTY_SCORED" -> "Penal anotado"
        "PENALTY_MISSED" -> "Penal fallado"
        else -> t
    }

    private fun goalTypeLabel(t: String) = when (t) {
        "NORMAL" -> "Normal"
        "PENALTY" -> "De penal"
        "OWN_GOAL" -> "Autogol"
        else -> t
    }

    private fun refereeRoleLabel(r: String) = when (r) {
        "CENTRAL" -> "Central"
        "ASSISTANT_1" -> "Asistente 1"
        "ASSISTANT_2" -> "Asistente 2"
        else -> r
    }

    // ── Data loading ──

    private fun loadData(matchId: UUID, ownerL1Id: UUID): SheetData {
        val matchRow = Matches.selectAll()
            .where { (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id) }
            .first()
        val sheetRow = MatchRefereeSheets.selectAll()
            .where { MatchRefereeSheets.matchId eq matchId }
            .first()
        val tournamentName = Tournaments.selectAll()
            .where { Tournaments.id eq matchRow[Matches.tournamentId] }
            .firstOrNull()?.get(Tournaments.name) ?: "—"
        val orgName = Users.selectAll()
            .where { Users.id eq ownerL1Id }
            .firstOrNull()?.get(Users.organizationName)

        val homeTeamId = matchRow[Matches.homeTeamId]
        val awayTeamId = matchRow[Matches.awayTeamId]
        val homeName = Teams.selectAll().where { Teams.id eq homeTeamId }.firstOrNull()?.get(Teams.name) ?: "Local"
        val awayName = Teams.selectAll().where { Teams.id eq awayTeamId }.firstOrNull()?.get(Teams.name) ?: "Visitante"

        val referees = MatchReferees.selectAll()
            .where { MatchReferees.matchId eq matchId }
            .map {
                RefereeData(
                    role = it[MatchReferees.role],
                    name = it[MatchReferees.name] ?: it[MatchReferees.userId]?.let { uid ->
                        Users.selectAll().where { Users.id eq uid }.firstOrNull()?.get(Users.name)
                    },
                    licenseNumber = it[MatchReferees.licenseNumber] ?: it[MatchReferees.userId]?.let { uid ->
                        Users.selectAll().where { Users.id eq uid }.firstOrNull()?.get(Users.licenseNumber)
                    }
                )
            }
        val refereeCentralName = referees.firstOrNull { it.role == "CENTRAL" }?.name

        val events = MatchEvents.selectAll()
            .where { (MatchEvents.matchId eq matchId) and (MatchEvents.isDeleted eq false) }
            .orderBy(MatchEvents.minute)
            .map { evRow ->
                val playerName = evRow[MatchEvents.playerId]?.let { pid ->
                    Players.selectAll().where { Players.id eq pid }.firstOrNull()?.get(Players.name)
                }
                val extraName = evRow[MatchEvents.extraPlayerId]?.let { pid ->
                    Players.selectAll().where { Players.id eq pid }.firstOrNull()?.get(Players.name)
                }
                val teamName = if (evRow[MatchEvents.teamId] == homeTeamId) homeName else awayName
                EventData(
                    minute = evRow[MatchEvents.minute],
                    type = evRow[MatchEvents.type],
                    playerName = playerName,
                    teamName = teamName,
                    extraPlayerName = extraName,
                    reason = evRow[MatchEvents.reason],
                    goalType = evRow[MatchEvents.goalType]
                )
            }

        val homeLineup = loadLineup(matchId, homeTeamId)
        val awayLineup = loadLineup(matchId, awayTeamId)

        val captainHomeName = sheetRow[MatchRefereeSheets.captainHomePlayerId]?.let { pid ->
            Players.selectAll().where { Players.id eq pid }.firstOrNull()?.get(Players.name)
        }
        val captainAwayName = sheetRow[MatchRefereeSheets.captainAwayPlayerId]?.let { pid ->
            Players.selectAll().where { Players.id eq pid }.firstOrNull()?.get(Players.name)
        }

        return SheetData(
            status = sheetRow[MatchRefereeSheets.status],
            defaultReason = sheetRow[MatchRefereeSheets.defaultReason],
            summaryNotes = sheetRow[MatchRefereeSheets.summaryNotes],
            signatureReferee = sheetRow[MatchRefereeSheets.signatureReferee],
            signatureHomeCaptain = sheetRow[MatchRefereeSheets.signatureHomeCaptain],
            signatureAwayCaptain = sheetRow[MatchRefereeSheets.signatureAwayCaptain],
            orgName = orgName,
            tournamentName = tournamentName,
            matchday = matchRow[Matches.matchday],
            matchDate = matchRow[Matches.matchDate],
            homeTeamName = homeName,
            awayTeamName = awayName,
            homeScore = matchRow[Matches.homeScore],
            awayScore = matchRow[Matches.awayScore],
            homeLineup = homeLineup,
            awayLineup = awayLineup,
            referees = referees,
            events = events,
            refereeCentralName = refereeCentralName,
            captainHomeName = captainHomeName,
            captainAwayName = captainAwayName
        )
    }

    private fun loadLineup(matchId: UUID, teamId: UUID): TeamLineupData? {
        val lineupRow = MatchLineups.selectAll()
            .where {
                (MatchLineups.matchId eq matchId) and
                    (MatchLineups.teamId eq teamId) and
                    (MatchLineups.status eq "CONFIRMED")
            }
            .firstOrNull() ?: return null
        val lineupId = lineupRow[MatchLineups.id]

        val players = MatchLineupPlayers.selectAll()
            .where { MatchLineupPlayers.matchLineupId eq lineupId }
            .toList()

        val playerData = players.mapNotNull { lp ->
            val pid = lp[MatchLineupPlayers.playerId]
            val p = Players.selectAll().where { Players.id eq pid }.firstOrNull() ?: return@mapNotNull null
            LineupPlayer(
                id = pid,
                name = p[Players.name],
                jerseyNumber = p[Players.jerseyNumber],
                position = p[Players.position],
                role = lp[MatchLineupPlayers.role],
                isBackupGoalkeeper = lp[MatchLineupPlayers.isBackupGoalkeeper]
            )
        }

        val staffList = MatchLineupStaff.selectAll()
            .where { MatchLineupStaff.matchLineupId eq lineupId }
            .mapNotNull { ls ->
                val sid = ls[MatchLineupStaff.teamStaffId]
                val s = TeamStaff.selectAll().where { TeamStaff.id eq sid }.firstOrNull() ?: return@mapNotNull null
                LineupStaff(name = s[TeamStaff.name], role = staffRoleLabel(s[TeamStaff.role]))
            }

        return TeamLineupData(
            captainPlayerId = lineupRow[MatchLineups.captainPlayerId],
            goalkeeperPlayerId = lineupRow[MatchLineups.goalkeeperPlayerId],
            starters = playerData.filter { it.role == "STARTER" }.sortedBy { it.jerseyNumber ?: 99 },
            substitutes = playerData.filter { it.role == "SUBSTITUTE" }.sortedBy { it.jerseyNumber ?: 99 },
            staff = staffList
        )
    }

    private fun staffRoleLabel(r: String) = when (r) {
        "DIRECTOR_TECNICO" -> "Director Técnico"
        "AUXILIAR_TECNICO" -> "Auxiliar Técnico"
        "PREPARADOR_FISICO" -> "Preparador Físico"
        "ENTRENADOR_PORTEROS" -> "Entrenador de Porteros"
        "MEDICO" -> "Médico"
        "FISIOTERAPEUTA" -> "Fisioterapeuta"
        "DELEGADO" -> "Delegado"
        "UTILERO" -> "Utilero"
        else -> r
    }
}

// ── DTOs internos ──

private data class SheetData(
    val status: String,
    val defaultReason: String?,
    val summaryNotes: String?,
    val signatureReferee: String?,
    val signatureHomeCaptain: String?,
    val signatureAwayCaptain: String?,
    val orgName: String?,
    val tournamentName: String,
    val matchday: Int?,
    val matchDate: OffsetDateTime?,
    val homeTeamName: String,
    val awayTeamName: String,
    val homeScore: Int,
    val awayScore: Int,
    val homeLineup: TeamLineupData?,
    val awayLineup: TeamLineupData?,
    val referees: List<RefereeData>,
    val events: List<EventData>,
    val refereeCentralName: String?,
    val captainHomeName: String?,
    val captainAwayName: String?
)

private data class TeamLineupData(
    val captainPlayerId: UUID?,
    val goalkeeperPlayerId: UUID?,
    val starters: List<LineupPlayer>,
    val substitutes: List<LineupPlayer>,
    val staff: List<LineupStaff>
)

private data class LineupPlayer(
    val id: UUID,
    val name: String,
    val jerseyNumber: Int?,
    val position: String,
    val role: String,
    val isBackupGoalkeeper: Boolean
)

private data class LineupStaff(val name: String, val role: String)

private data class RefereeData(val role: String, val name: String?, val licenseNumber: String?)

private data class EventData(
    val minute: Int,
    val type: String,
    val playerName: String?,
    val teamName: String,
    val extraPlayerName: String?,
    val reason: String?,
    val goalType: String?
)

// ── Footer event para numeración de páginas ──

private class FooterEvent(private val font: Font) : PdfPageEventHelper() {
    override fun onEndPage(writer: PdfWriter, document: Document) {
        val cb = writer.directContent
        val text = "Generado el ${OffsetDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))}  ·  Página ${writer.pageNumber}"
        val phrase = Phrase(text, font)
        com.lowagie.text.pdf.ColumnText.showTextAligned(
            cb, Element.ALIGN_CENTER, phrase,
            (document.right() + document.left()) / 2f,
            document.bottom() - 20f, 0f
        )
    }
}
