package io.github.deanalvero.peace.analytics.internal

import io.github.deanalvero.peace.analytics.LogFileException

internal class JsonObject(val line: Int, private val fields: Map<String, Any?>) {
    operator fun contains(name: String): Boolean = name in fields

    fun text(name: String): String = textOrNull(name) ?: missing(name)
    fun textOrNull(name: String): String? = fields[name] as? String
    fun long(name: String): Long = longOrNull(name) ?: missing(name)
    fun longOrNull(name: String): Long? = when (val value = fields[name]) {
        null -> null
        is Long -> value
        else -> missing(name)
    }
    fun intOrNull(name: String): Int? {
        val value = longOrNull(name) ?: return null
        if (value !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) missing(name)
        return value.toInt()
    }
    fun int(name: String): Int = intOrNull(name) ?: missing(name)
    fun flag(name: String): Boolean = fields[name] == true
    fun child(name: String): JsonObject = fields[name] as? JsonObject ?: missing(name)
    fun list(name: String): List<Any?> = fields[name] as? List<*> ?: missing(name)
    fun objects(name: String): List<JsonObject> = list(name).map { it as? JsonObject ?: missing(name) }

    fun float(name: String): Float = when (val value = fields[name]) {
        is Number -> value.toFloat()
        "NaN" -> Float.NaN
        "Infinity" -> Float.POSITIVE_INFINITY
        "-Infinity" -> Float.NEGATIVE_INFINITY
        else -> missing(name)
    }

    fun missing(name: String): Nothing = throw LogFileException("\"$name\" is missing or invalid on line $line.")
}

internal class JsonParser(private val source: String) {
    private var index = 0
    private var remaining = 1_000_000
    private var line = 1

    fun parse(): Any? {
        val value = value(depth = 0)
        skipSpace()
        if (index < source.length) fail()
        return value
    }

    private fun value(depth: Int): Any? {
        if (depth > MaxDepth || --remaining < 0) fail()
        skipSpace()
        return when (peek()) {
            '{' -> objectValue(depth)
            '[' -> list(depth)
            '"' -> text()
            't' -> literal("true", true)
            'f' -> literal("false", false)
            'n' -> literal("null", null)
            else -> number()
        }
    }

    private fun objectValue(depth: Int): JsonObject {
        val start = line
        val fields = mutableMapOf<String, Any?>()
        items('}') {
            skipSpace()
            val name = text()
            skipSpace()
            expect(':')
            if (name in fields) fail()
            fields[name] = value(depth + 1)
        }
        return JsonObject(start, fields)
    }

    private fun list(depth: Int): List<Any?> = buildList { items(']') { add(value(depth + 1)) } }

    private inline fun items(end: Char, item: () -> Unit) {
        index++
        skipSpace()
        if (peek() == end) {
            index++
            return
        }
        while (true) {
            item()
            skipSpace()
            if (peek() == end) {
                index++
                return
            }
            expect(',')
        }
    }

    private fun text(): String {
        expect('"')
        return buildString {
            while (true) {
                val char = next()
                when {
                    char == '"' -> return@buildString
                    char == '\\' -> append(escaped())
                    char < ' ' -> fail()
                    else -> append(char)
                }
            }
        }
    }

    private fun escaped(): Char = when (val char = next()) {
        '"', '\\', '/' -> char
        'b' -> '\b'
        'f' -> '\u000c'
        'n' -> '\n'
        'r' -> '\r'
        't' -> '\t'
        'u' -> {
            if (index + 4 > source.length) incomplete()
            val code = source.substring(index, index + 4).toIntOrNull(16) ?: fail()
            index += 4
            code.toChar()
        }
        else -> fail()
    }

    private fun number(): Number {
        val start = index
        while (index < source.length && source[index] in NumberCharacters) index++
        val text = source.substring(start, index)
        return text.toLongOrNull() ?: text.toDoubleOrNull() ?: fail()
    }

    private fun <T> literal(text: String, value: T): T {
        for (char in text) expect(char)
        return value
    }

    private fun skipSpace() {
        while (index < source.length) {
            when (source[index]) {
                '\n' -> line++
                ' ', '\r', '\t' -> Unit
                else -> return
            }
            index++
        }
    }

    private fun peek(): Char = if (index < source.length) source[index] else incomplete()

    private fun next(): Char = peek().also { index++ }

    private fun expect(char: Char) {
        if (next() != char) fail()
    }

    private fun incomplete(): Nothing = throw LogFileException("This file is empty or incomplete.")

    private fun fail(): Nothing = throw LogFileException("This isn't valid JSON (line $line).")

    private companion object {
        const val MaxDepth = 32
        const val NumberCharacters = "0123456789+-.eE"
    }
}
