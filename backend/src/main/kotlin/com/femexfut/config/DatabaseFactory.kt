package com.femexfut.config

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.config.*
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.sql.Database

object DatabaseFactory {
    fun init(config: ApplicationConfig) {
        val dbUrl = config.property("database.url").getString()
        val dbUser = config.property("database.user").getString()
        val dbPassword = config.property("database.password").getString()
        val dbDriver = config.property("database.driver").getString()

        val hikariConfig = HikariConfig().apply {
            jdbcUrl = dbUrl
            driverClassName = dbDriver
            username = dbUser
            password = dbPassword
            maximumPoolSize = config.property("database.maxPoolSize").getString().toInt()
            isAutoCommit = false
            transactionIsolation = "TRANSACTION_REPEATABLE_READ"
            validate()
        }

        val dataSource = HikariDataSource(hikariConfig)

        // Run Flyway migrations
        Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .load()
            .migrate()

        Database.connect(dataSource)
    }
}
