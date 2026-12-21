package dugsolutions.leaf.simulation.v35.strategy.registry

/**
 * Minimal JSON reader for candidate records (`identity.json`): objects, arrays, strings, numbers, booleans and null.
 * Objects become [Map]s with their keys in file order, arrays [List]s, numbers [Double]s. Malformed input throws.
 */
internal object RecordJson {
    fun parse(text: String): Any? = Reader(text).run {
        val value = value()
        skipSpace()
        require(at == text.length) { "Trailing content at offset $at" }
        value
    }

    private class Reader(val text: String) {
        var at = 0

        fun skipSpace() {
            while (at < text.length && text[at].isWhitespace()) at++
        }

        fun value(): Any? {
            skipSpace()
            require(at < text.length) { "Unexpected end of JSON" }
            return when (val c = text[at]) {
                '{' -> obj()
                '[' -> array()
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c.isDigit()) number() else error("Unexpected '$c' at offset $at")
            }
        }

        private fun obj(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            at++
            skipSpace()
            if (text[at] == '}') return out.also { at++ }
            while (true) {
                skipSpace()
                val key = string()
                skipSpace()
                expect(':')
                require(out.put(key, value()) == null) { "Duplicate key \"$key\"" }
                skipSpace()
                if (text[at] == ',') { at++; continue }
                expect('}')
                return out
            }
        }

        private fun array(): List<Any?> {
            val out = mutableListOf<Any?>()
            at++
            skipSpace()
            if (text[at] == ']') return out.also { at++ }
            while (true) {
                out += value()
                skipSpace()
                if (text[at] == ',') { at++; continue }
                expect(']')
                return out
            }
        }

        private fun string(): String {
            expect('"')
            val out = StringBuilder()
            while (true) {
                require(at < text.length) { "Unterminated string" }
                when (val c = text[at++]) {
                    '"' -> return out.toString()
                    '\\' -> when (val e = text[at++]) {
                        '"', '\\', '/' -> out.append(e)
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> out.append(text.substring(at, at + 4).toInt(16).toChar()).also { at += 4 }
                        else -> error("Bad escape '\\$e' at offset $at")
                    }
                    else -> out.append(c)
                }
            }
        }

        private fun number(): Double {
            val start = at
            while (at < text.length && (text[at].isDigit() || text[at] in "+-.eE")) at++
            return text.substring(start, at).toDouble()
        }

        private fun literal(word: String, result: Any?): Any? {
            require(text.startsWith(word, at)) { "Expected $word at offset $at" }
            at += word.length
            return result
        }

        private fun expect(c: Char) {
            require(at < text.length && text[at] == c) { "Expected '$c' at offset $at" }
            at++
        }
    }
}
