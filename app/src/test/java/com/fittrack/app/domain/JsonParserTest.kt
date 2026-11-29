package com.fittrack.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonParserTest {
    @Test
    fun readsEveryJsonType() {
        val value = JsonParser.parse(
            """{"a":1,"b":"two","c":true,"d":null,"e":[1,2,{"f":3.5}]}"""
        )

        val root = value as JsonValue.JsonObject
        assertEquals(1, (root.entries["a"] as JsonValue.JsonNumber).toIntOrNull())
        assertEquals("two", (root.entries["b"] as JsonValue.JsonString).value)
        assertEquals(true, (root.entries["c"] as JsonValue.JsonBoolean).value)
        assertEquals(JsonValue.JsonNull, root.entries["d"])
        val array = root.entries["e"] as JsonValue.JsonArray
        assertEquals(3, array.items.size)
        assertEquals(3.5, (array.items[2] as JsonValue.JsonObject).entries["f"]?.let {
            (it as JsonValue.JsonNumber).toDoubleOrNull()
        })
    }

    @Test
    fun readsEscapeSequences() {
        val value = JsonParser.parse("\"line\\nbreak \\u0041 \\\"quoted\\\"\"")
        assertEquals("line\nbreak A \"quoted\"", (value as JsonValue.JsonString).value)
    }

    @Test
    fun rejectsTrailingContent() {
        val error = runCatching { JsonParser.parse("{} {}") }.exceptionOrNull()
        assertTrue(error is JsonParseException)
    }

    @Test
    fun rejectsDuplicateMemberNames() {
        val error = runCatching { JsonParser.parse("""{"a":1,"a":2}""") }.exceptionOrNull()
        assertTrue(error is JsonParseException)
        assertTrue(error!!.message!!.contains("Duplicate"))
    }

    @Test
    fun rejectsUnquotedMemberNames() {
        val error = runCatching { JsonParser.parse("""{a:1}""") }.exceptionOrNull()
        assertTrue(error is JsonParseException)
    }

    @Test
    fun rejectsUnterminatedStrings() {
        val error = runCatching { JsonParser.parse(""""open""") }.exceptionOrNull()
        assertTrue(error is JsonParseException)
    }

    @Test
    fun rejectsEmptyDocuments() {
        assertTrue(runCatching { JsonParser.parse("") }.exceptionOrNull() is JsonParseException)
    }

    @Test
    fun reportsThePositionOfTheProblem() {
        val error = runCatching { JsonParser.parse("{\n  \"a\": }") }.exceptionOrNull()
        assertTrue(error is JsonParseException)
        assertTrue(error!!.message!!.contains("line 2"))
    }

    @Test
    fun rejectsTooDeeplyNestedDocuments() {
        val deep = "[".repeat(40) + "]".repeat(40)
        assertTrue(runCatching { JsonParser.parse(deep) }.exceptionOrNull() is JsonParseException)
    }
}
