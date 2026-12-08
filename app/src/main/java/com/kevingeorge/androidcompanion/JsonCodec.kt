package com.kevingeorge.androidcompanion

/**
 * Lightweight, pure-JVM JSON codec for flat objects so protocol models and unit tests
 * run without Android's stubbed org.json dependency.
 * Author: kevingeorge
 */
internal object JsonCodec {

    fun escape(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> {
                    if (ch.code < 0x20) {
                        append("\\u%04x".format(ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
        }
    }

    fun buildFlatObject(vararg entries: Pair<String, Any?>): String = buildString {
        append('{')
        var first = true
        for ((key, value) in entries) {
            if (value == null) continue
            if (!first) append(',')
            first = false
            append('"').append(escape(key)).append("\":")
            when (value) {
                is Number, is Boolean -> append(value.toString())
                else -> append('"').append(escape(value.toString())).append('"')
            }
        }
        append('}')
    }

    fun parseFlatObject(json: String): Map<String, String>? {
        val trimmed = json.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null

        val result = mutableMapOf<String, String>()
        var i = 1
        val n = trimmed.length - 1

        fun skipWhitespace() {
            while (i < n && trimmed[i].isWhitespace()) i++
        }

        fun readQuotedString(): String? {
            if (i >= n || trimmed[i] != '"') return null
            i++
            val sb = StringBuilder()
            while (i < n) {
                val ch = trimmed[i++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= n) return null
                        when (val esc = trimmed[i++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                if (i + 4 > n) return null
                                val hex = trimmed.substring(i, i + 4)
                                val code = hex.toIntOrNull(16) ?: return null
                                sb.append(code.toChar())
                                i += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            return null
        }

        while (i < n) {
            skipWhitespace()
            if (i >= n) break
            if (trimmed[i] == ',') {
                i++
                continue
            }
            val key = readQuotedString() ?: return null
            skipWhitespace()
            if (i >= n || trimmed[i] != ':') return null
            i++
            skipWhitespace()
            if (i >= n) return null

            val value = if (trimmed[i] == '"') {
                readQuotedString() ?: return null
            } else {
                val start = i
                while (i < n && trimmed[i] != ',' && !trimmed[i].isWhitespace()) i++
                trimmed.substring(start, i)
            }
            result[key] = value
        }
        return result
    }
}
