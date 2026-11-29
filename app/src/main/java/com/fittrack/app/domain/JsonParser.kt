package com.fittrack.app.domain

/** A parsed JSON document. Only the types that a workout plan may use are represented. */
sealed interface JsonValue {
    data class JsonObject(val entries: Map<String, JsonValue>) : JsonValue

    data class JsonArray(val items: List<JsonValue>) : JsonValue

    data class JsonString(val value: String) : JsonValue

    data class JsonNumber(val raw: String) : JsonValue {
        fun toDoubleOrNull(): Double? = raw.toDoubleOrNull()

        fun toIntOrNull(): Int? {
            val value = toDoubleOrNull() ?: return null
            if (value != Math.floor(value) || value.isInfinite()) return null
            if (value < Int.MIN_VALUE.toDouble() || value > Int.MAX_VALUE.toDouble()) return null
            return value.toInt()
        }
    }

    data class JsonBoolean(val value: Boolean) : JsonValue

    data object JsonNull : JsonValue
}

/** Raised when a document is not valid JSON. The message points at the offending offset. */
class JsonParseException(message: String) : Exception(message)

/**
 * A small strict JSON reader.
 *
 * It is intentionally not lenient: duplicate object keys, trailing content and unquoted names are
 * rejected so that an imported file can never lose data without the user being told.
 */
object JsonParser {
    fun parse(text: String): JsonValue {
        val reader = JsonReader(text)
        reader.skipWhitespace()
        val value = reader.readValue(0)
        reader.skipWhitespace()
        if (!reader.isAtEnd()) {
            throw reader.error("Unexpected trailing content")
        }
        return value
    }
}

private const val JSON_MAX_DEPTH = 32

private class JsonReader(private val text: String) {
    private var position = 0

    fun isAtEnd(): Boolean = position >= text.length

    fun skipWhitespace() {
        while (position < text.length) {
            when (text[position]) {
                ' ', '\t', '\n', '\r' -> position++
                else -> return
            }
        }
    }

    fun error(message: String): JsonParseException {
        var line = 1
        var column = 1
        for (index in 0 until minOf(position, text.length)) {
            if (text[index] == '\n') {
                line++
                column = 1
            } else {
                column++
            }
        }
        return JsonParseException("$message (line $line, column $column)")
    }
    fun readValue(depth: Int): JsonValue {
        if (depth > JSON_MAX_DEPTH) throw error("The document is nested too deeply")
        if (isAtEnd()) throw error("Unexpected end of document")
        return when (val current = text[position]) {
            '{' -> readObject(depth)
            '[' -> readArray(depth)
            '"' -> JsonValue.JsonString(readString())
            't' -> readLiteral("true", JsonValue.JsonBoolean(true))
            'f' -> readLiteral("false", JsonValue.JsonBoolean(false))
            'n' -> readLiteral("null", JsonValue.JsonNull)
            else -> {
                if (current == '-' || current in '0'..'9') {
                    readNumber()
                } else {
                    throw error("Unexpected character '$current'")
                }
            }
        }
    }

    private fun readObject(depth: Int): JsonValue {
        expect('{')
        val entries = LinkedHashMap<String, JsonValue>()
        skipWhitespace()
        if (peek() == '}') {
            position++
            return JsonValue.JsonObject(entries)
        }
        while (true) {
            skipWhitespace()
            if (peek() != '"') throw error("Expected a quoted member name")
            val name = readString()
            if (entries.containsKey(name)) {
                throw error("Duplicate member name '$name'")
            }
            skipWhitespace()
            expect(':')
            skipWhitespace()
            entries[name] = readValue(depth + 1)
            skipWhitespace()
            when (peek()) {
                ',' -> position++
                '}' -> {
                    position++
                    return JsonValue.JsonObject(entries)
                }
                else -> throw error("Expected ',' or '}' in an object")
            }
        }
    }

    private fun readArray(depth: Int): JsonValue {
        expect('[')
        val items = ArrayList<JsonValue>()
        skipWhitespace()
        if (peek() == ']') {
            position++
            return JsonValue.JsonArray(items)
        }
        while (true) {
            skipWhitespace()
            items.add(readValue(depth + 1))
            skipWhitespace()
            when (peek()) {
                ',' -> position++
                ']' -> {
                    position++
                    return JsonValue.JsonArray(items)
                }
                else -> throw error("Expected ',' or ']' in an array")
            }
        }
    }

    private fun readString(): String {
        expect('"')
        val builder = StringBuilder()
        while (true) {
            if (isAtEnd()) throw error("Unterminated string")
            when (val current = text[position]) {
                '"' -> {
                    position++
                    return builder.toString()
                }
                '\\' -> {
                    position++
                    if (isAtEnd()) throw error("Unterminated escape sequence")
                    when (val escape = text[position]) {
                        '"' -> builder.append('"')
                        '\\' -> builder.append('\\')
                        '/' -> builder.append('/')
                        'b' -> builder.append('\b')
                        'f' -> builder.append('\u000C')
                        'n' -> builder.append('\n')
                        'r' -> builder.append('\r')
                        't' -> builder.append('\t')
                        'u' -> {
                            if (position + 4 >= text.length) {
                                throw error("Incomplete unicode escape sequence")
                            }
                            val hex = text.substring(position + 1, position + 5)
                            val code = hex.toIntOrNull(16)
                                ?: throw error("Invalid unicode escape sequence '\\u$hex'")
                            builder.append(code.toChar())
                            position += 4
                        }
                        else -> throw error("Invalid escape sequence '\\$escape'")
                    }
                    position++
                }
                else -> {
                    if (current.code < 0x20) throw error("Unescaped control character in a string")
                    builder.append(current)
                    position++
                }
            }
        }
    }

    private fun readNumber(): JsonValue {
        val start = position
        if (peek() == '-') position++
        readDigits("a digit")
        if (peek() == '.') {
            position++
            readDigits("a digit after the decimal point")
        }
        if (peek() == 'e' || peek() == 'E') {
            position++
            if (peek() == '+' || peek() == '-') position++
            readDigits("a digit in the exponent")
        }
        val raw = text.substring(start, position)
        if (raw.toDoubleOrNull() == null) throw error("Invalid number '$raw'")
        return JsonValue.JsonNumber(raw)
    }

    private fun readDigits(message: String) {
        val start = position
        while (position < text.length && text[position] in '0'..'9') position++
        if (position == start) throw error("Expected $message")
    }

    private fun readLiteral(literal: String, value: JsonValue): JsonValue {
        if (!text.startsWith(literal, position)) {
            throw error("Expected '$literal'")
        }
        position += literal.length
        return value
    }

    private fun peek(): Char = if (isAtEnd()) '\u0000' else text[position]

    private fun expect(expected: Char) {
        if (isAtEnd() || text[position] != expected) {
            throw error("Expected '$expected'")
        }
        position++
    }
}
