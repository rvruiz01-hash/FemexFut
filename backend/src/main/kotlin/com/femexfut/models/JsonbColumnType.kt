package com.femexfut.models

import org.jetbrains.exposed.sql.Column
import org.jetbrains.exposed.sql.ColumnType
import org.jetbrains.exposed.sql.Table
import org.postgresql.util.PGobject

/**
 * Exposed [ColumnType] that maps a Postgres JSONB column to/from a raw String.
 *
 * Why this exists: Postgres declared `colors`, `rules`, `config`, and
 * `extra_data` as JSONB (see V1/V3/V5/V7 migrations). The default `text()`
 * column type sends a VARCHAR parameter and Postgres refuses to implicitly
 * cast VARCHAR -> JSONB, throwing:
 *
 *     ERROR: column "colors" is of type jsonb but expression is of type
 *     character varying
 *
 * Wrapping the value in a [PGobject] with `type = "jsonb"` tells the JDBC
 * driver to declare the parameter as JSONB so Postgres accepts it directly.
 *
 * The value is stored and read as a raw JSON string — callers are responsible
 * for ensuring it's valid JSON. This matches the existing DTO contract where
 * `colors`, `rules`, etc. are exposed as `String`.
 */
class JsonbColumnType : ColumnType<String>() {
    override fun sqlType(): String = "JSONB"

    override fun valueFromDB(value: Any): String = when (value) {
        is PGobject -> value.value ?: "{}"
        is String -> value
        else -> value.toString()
    }

    override fun notNullValueToDB(value: String): Any = PGobject().apply {
        type = "jsonb"
        this.value = value
    }
}

/** Registers a JSONB column on the given [Table]. */
fun Table.jsonbText(name: String): Column<String> =
    registerColumn(name, JsonbColumnType())
