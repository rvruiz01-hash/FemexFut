package com.femexfut.services

import org.simplejavamail.email.EmailBuilder
import org.simplejavamail.mailer.MailerBuilder

/**
 * Servicio de envío de email. Dos implementaciones:
 *
 *  - [LogOnlyEmailService]: dev mode — sólo loggea, no envía nada real.
 *  - [SmtpEmailService]: producción — manda con SMTP (Gmail/SendGrid/etc).
 *
 * Construir vía [EmailServiceFactory.fromEnv].
 */
interface EmailService {
    /**
     * Envía un email. Lanza si falla el envío (la capa caller decide si
     * loggear y continuar, o propagar).
     */
    fun send(
        to: List<String>,
        subject: String,
        bodyHtml: String,
        attachmentName: String? = null,
        attachmentBytes: ByteArray? = null
    )

    /** Identificador del provider para audit logs ("log", "smtp", etc.). */
    val providerName: String
}

class LogOnlyEmailService : EmailService {
    private val logger = org.slf4j.LoggerFactory.getLogger("LogOnlyEmail")
    override val providerName = "log"
    override fun send(
        to: List<String>,
        subject: String,
        bodyHtml: String,
        attachmentName: String?,
        attachmentBytes: ByteArray?
    ) {
        logger.info(
            "MOCK EMAIL → to={} subject='{}' attachment={} size={}B",
            to, subject, attachmentName ?: "none", attachmentBytes?.size ?: 0
        )
    }
}

class SmtpEmailService(
    private val host: String,
    private val port: Int,
    private val username: String?,
    private val password: String?,
    private val fromAddress: String,
    private val fromName: String = "FemexFut"
) : EmailService {
    override val providerName = "smtp"

    override fun send(
        to: List<String>,
        subject: String,
        bodyHtml: String,
        attachmentName: String?,
        attachmentBytes: ByteArray?
    ) {
        val builder = EmailBuilder.startingBlank()
            .from(fromName, fromAddress)
            .toMultiple(to)
            .withSubject(subject)
            .withHTMLText(bodyHtml)
        if (attachmentName != null && attachmentBytes != null) {
            builder.withAttachment(attachmentName, attachmentBytes, "application/pdf")
        }
        val email = builder.buildEmail()
        val mailer = MailerBuilder
            .withSMTPServer(host, port, username, password)
            .buildMailer()
        mailer.sendMail(email)
    }
}

object EmailServiceFactory {
    private val logger = org.slf4j.LoggerFactory.getLogger("EmailServiceFactory")

    fun fromEnv(): EmailService {
        val provider = System.getenv("EMAIL_PROVIDER") ?: "log"
        return when (provider.lowercase()) {
            "smtp" -> {
                val host = System.getenv("SMTP_HOST")
                    ?: error("SMTP_HOST required when EMAIL_PROVIDER=smtp")
                val port = System.getenv("SMTP_PORT")?.toIntOrNull() ?: 587
                val username = System.getenv("SMTP_USER")
                val password = System.getenv("SMTP_PASSWORD")
                val fromAddress = System.getenv("EMAIL_FROM") ?: "noreply@femexfut.com"
                val fromName = System.getenv("EMAIL_FROM_NAME") ?: "FemexFut"
                logger.info("Email provider: SMTP host={} port={} from={}", host, port, fromAddress)
                SmtpEmailService(host, port, username, password, fromAddress, fromName)
            }
            else -> {
                logger.info("Email provider: LOG-ONLY (no real emails will be sent)")
                LogOnlyEmailService()
            }
        }
    }
}
