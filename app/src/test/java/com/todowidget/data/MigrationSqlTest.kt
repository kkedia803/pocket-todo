package com.todowidget.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The hand-written 3→4 migration must create exactly what Room expects (from the exported schema). */
class MigrationSqlTest {
    private fun entity(table: String): JSONObject {
        val schema = File("schemas/com.todowidget.data.TodoDatabase/4.json").takeIf { it.exists() }
            ?: File("app/schemas/com.todowidget.data.TodoDatabase/4.json")
        val entities = JSONObject(schema.readText()).getJSONObject("database").getJSONArray("entities")
        return (0 until entities.length()).map { entities.getJSONObject(it) }.first { it.getString("tableName") == table }
    }

    @Test fun attachmentsTableMatchesSchema() {
        val e = entity("attachments")
        assertEquals(e.getString("createSql").replace("\${TABLE_NAME}", "attachments"), TodoDatabase.ATTACHMENTS_SQL)
        assertEquals(e.getJSONArray("indices").getJSONObject(0).getString("createSql").replace("\${TABLE_NAME}", "attachments"), TodoDatabase.ATTACHMENTS_INDEX_SQL)
    }
}
