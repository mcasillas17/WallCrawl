package wallcrawl.elopenmike.com.core.backup

import java.io.EOFException
import java.io.IOException
import java.io.Reader
import java.io.Writer

/**
 * Minimal, strict RFC 8259 JSON reader and writer with no Android framework dependency,
 * enabling identical bounded streaming behavior on Android and in JVM unit tests.
 */
internal enum class StrictJsonToken {
    BEGIN_OBJECT,
    END_OBJECT,
    BEGIN_ARRAY,
    END_ARRAY,
    NAME,
    STRING,
    NUMBER,
    BOOLEAN,
    NULL,
    END_DOCUMENT
}

internal class StrictJsonSyntaxException(message: String) : IOException(message)

internal class StrictJsonWriter(private val out: Writer) {
    private enum class Scope { EMPTY_OBJECT, DANGLING_NAME, NONEMPTY_OBJECT, EMPTY_ARRAY, NONEMPTY_ARRAY, EMPTY_DOCUMENT, NONEMPTY_DOCUMENT }

    private val stack = ArrayDeque<Scope>().apply { addLast(Scope.EMPTY_DOCUMENT) }
    private var deferredName: String? = null

    fun beginObject(): StrictJsonWriter {
        writeDeferredName()
        beforeValue()
        stack.addLast(Scope.EMPTY_OBJECT)
        out.write('{'.code)
        return this
    }

    fun endObject(): StrictJsonWriter {
        check(deferredName == null) { "Dangling name before endObject." }
        val top = stack.removeLast()
        check(top == Scope.EMPTY_OBJECT || top == Scope.NONEMPTY_OBJECT) { "Nesting error." }
        out.write('}'.code)
        return this
    }

    fun beginArray(): StrictJsonWriter {
        writeDeferredName()
        beforeValue()
        stack.addLast(Scope.EMPTY_ARRAY)
        out.write('['.code)
        return this
    }

    fun endArray(): StrictJsonWriter {
        check(deferredName == null) { "Dangling name before endArray." }
        val top = stack.removeLast()
        check(top == Scope.EMPTY_ARRAY || top == Scope.NONEMPTY_ARRAY) { "Nesting error." }
        out.write(']'.code)
        return this
    }

    fun name(name: String): StrictJsonWriter {
        check(deferredName == null) { "Duplicate name without value." }
        check(stack.last() == Scope.EMPTY_OBJECT || stack.last() == Scope.NONEMPTY_OBJECT) { "Name outside object." }
        deferredName = name
        return this
    }

    fun value(value: String): StrictJsonWriter {
        writeDeferredName()
        beforeValue()
        writeEscapedString(value)
        return this
    }

    fun value(value: Long): StrictJsonWriter {
        writeDeferredName()
        beforeValue()
        out.write(value.toString())
        return this
    }

    fun value(value: Double): StrictJsonWriter {
        require(value.isFinite()) { "JSON does not support non-finite numbers." }
        writeDeferredName()
        beforeValue()
        out.write(value.toString())
        return this
    }

    fun value(value: Boolean): StrictJsonWriter {
        writeDeferredName()
        beforeValue()
        out.write(if (value) "true" else "false")
        return this
    }

    fun flush() {
        out.flush()
    }

    private fun writeDeferredName() {
        val name = deferredName ?: return
        val top = stack.last()
        if (top == Scope.NONEMPTY_OBJECT) {
            out.write(','.code)
        } else if (top != Scope.EMPTY_OBJECT) {
            error("Nesting error.")
        }
        stack[stack.lastIndex] = Scope.DANGLING_NAME
        writeEscapedString(name)
        out.write(':'.code)
        deferredName = null
    }

    private fun beforeValue() {
        when (stack.last()) {
            Scope.EMPTY_DOCUMENT -> stack[stack.lastIndex] = Scope.NONEMPTY_DOCUMENT
            Scope.EMPTY_ARRAY -> stack[stack.lastIndex] = Scope.NONEMPTY_ARRAY
            Scope.NONEMPTY_ARRAY -> out.write(','.code)
            Scope.DANGLING_NAME -> stack[stack.lastIndex] = Scope.NONEMPTY_OBJECT
            else -> error("JSON must have only one top-level value.")
        }
    }

    private fun writeEscapedString(value: String) {
        out.write('"'.code)
        for (ch in value) {
            when (ch) {
                '"' -> out.write("\\\"")
                '\\' -> out.write("\\\\")
                '\b' -> out.write("\\b")
                '\u000C' -> out.write("\\f")
                '\n' -> out.write("\\n")
                '\r' -> out.write("\\r")
                '\t' -> out.write("\\t")
                else -> if (ch.code < 0x20) {
                    out.write("\\u%04x".format(ch.code))
                } else {
                    out.write(ch.code)
                }
            }
        }
        out.write('"'.code)
    }
}

internal class StrictJsonReader(private val reader: Reader) {
    private enum class Scope { EMPTY_DOCUMENT, NONEMPTY_DOCUMENT, EMPTY_OBJECT, NONEMPTY_OBJECT, DANGLING_NAME, EMPTY_ARRAY, NONEMPTY_ARRAY }

    private val stack = ArrayDeque<Scope>().apply { addLast(Scope.EMPTY_DOCUMENT) }
    private var pushedChar: Int = NO_CHAR
    private var peeked: StrictJsonToken? = null
    private var peekedString: String? = null
    private var peekedNumber: String? = null
    private var peekedBoolean: Boolean = false

    fun peek(): StrictJsonToken {
        peeked?.let { return it }
        val token = doPeek()
        peeked = token
        return token
    }

    fun hasNext(): Boolean {
        val token = peek()
        return token != StrictJsonToken.END_OBJECT && token != StrictJsonToken.END_ARRAY && token != StrictJsonToken.END_DOCUMENT
    }

    fun beginObject() {
        expect(StrictJsonToken.BEGIN_OBJECT)
        stack.addLast(Scope.EMPTY_OBJECT)
        peeked = null
    }

    fun endObject() {
        expect(StrictJsonToken.END_OBJECT)
        stack.removeLast()
        peeked = null
    }

    fun beginArray() {
        expect(StrictJsonToken.BEGIN_ARRAY)
        stack.addLast(Scope.EMPTY_ARRAY)
        peeked = null
    }

    fun endArray() {
        expect(StrictJsonToken.END_ARRAY)
        stack.removeLast()
        peeked = null
    }

    fun nextName(): String {
        expect(StrictJsonToken.NAME)
        val result = requireNotNull(peekedString)
        peekedString = null
        peeked = null
        stack[stack.lastIndex] = Scope.DANGLING_NAME
        return result
    }

    fun nextString(): String {
        expect(StrictJsonToken.STRING)
        val result = requireNotNull(peekedString)
        peekedString = null
        peeked = null
        return result
    }

    fun nextLong(): Long {
        expect(StrictJsonToken.NUMBER)
        val raw = requireNotNull(peekedNumber)
        peekedNumber = null
        peeked = null
        return raw.toLongOrNull() ?: throw NumberFormatException("Expected integer.")
    }

    fun nextDouble(): Double {
        expect(StrictJsonToken.NUMBER)
        val raw = requireNotNull(peekedNumber)
        peekedNumber = null
        peeked = null
        val parsed = raw.toDoubleOrNull() ?: throw NumberFormatException("Expected number.")
        if (!parsed.isFinite()) throw NumberFormatException("Non-finite number.")
        return parsed
    }

    fun nextBoolean(): Boolean {
        expect(StrictJsonToken.BOOLEAN)
        val result = peekedBoolean
        peeked = null
        return result
    }

    private fun expect(expected: StrictJsonToken) {
        val actual = peek()
        if (actual != expected) {
            throw StrictJsonSyntaxException("Expected $expected but was $actual.")
        }
    }

    private fun doPeek(): StrictJsonToken {
        val scope = stack.last()
        when (scope) {
            Scope.EMPTY_ARRAY -> stack[stack.lastIndex] = Scope.NONEMPTY_ARRAY
            Scope.NONEMPTY_ARRAY -> {
                when (val c = nextNonWhitespace()) {
                    ']'.code -> return StrictJsonToken.END_ARRAY
                    ','.code -> Unit
                    -1 -> throw EOFException("Unterminated array.")
                    else -> throw StrictJsonSyntaxException("Unterminated array.")
                }
            }
            Scope.EMPTY_OBJECT, Scope.NONEMPTY_OBJECT -> {
                if (scope == Scope.NONEMPTY_OBJECT) {
                    when (nextNonWhitespace()) {
                        '}'.code -> return StrictJsonToken.END_OBJECT
                        ','.code -> Unit
                        -1 -> throw EOFException("Unterminated object.")
                        else -> throw StrictJsonSyntaxException("Expected ',' or '}' in object.")
                    }
                }
                val first = nextNonWhitespace()
                if (first == '}'.code && scope == Scope.EMPTY_OBJECT) {
                    return StrictJsonToken.END_OBJECT
                }
                if (first != '"'.code) {
                    if (first == -1) throw EOFException("Unterminated object.")
                    throw StrictJsonSyntaxException("Expected field name.")
                }
                val name = readStringBody()
                val colon = nextNonWhitespace()
                if (colon != ':'.code) {
                    if (colon == -1) throw EOFException("Expected ':' after field name.")
                    throw StrictJsonSyntaxException("Expected ':' after field name.")
                }
                peekedString = name
                return StrictJsonToken.NAME
            }
            Scope.DANGLING_NAME -> stack[stack.lastIndex] = Scope.NONEMPTY_OBJECT
            Scope.EMPTY_DOCUMENT -> stack[stack.lastIndex] = Scope.NONEMPTY_DOCUMENT
            Scope.NONEMPTY_DOCUMENT -> {
                val c = nextNonWhitespace()
                if (c == -1) return StrictJsonToken.END_DOCUMENT
                throw StrictJsonSyntaxException("Trailing content after root JSON value.")
            }
        }

        val c = nextNonWhitespace()
        if (c == -1) throw EOFException("Unexpected end of input.")
        if (scope == Scope.EMPTY_ARRAY && c == ']'.code) {
            return StrictJsonToken.END_ARRAY
        }
        return when (c) {
            '{'.code -> StrictJsonToken.BEGIN_OBJECT
            '['.code -> StrictJsonToken.BEGIN_ARRAY
            '"'.code -> {
                peekedString = readStringBody()
                StrictJsonToken.STRING
            }
            't'.code -> {
                consumeLiteral("rue")
                peekedBoolean = true
                StrictJsonToken.BOOLEAN
            }
            'f'.code -> {
                consumeLiteral("alse")
                peekedBoolean = false
                StrictJsonToken.BOOLEAN
            }
            'n'.code -> {
                consumeLiteral("ull")
                StrictJsonToken.NULL
            }
            '-'.code, in '0'.code..'9'.code -> {
                peekedNumber = readNumber(c)
                StrictJsonToken.NUMBER
            }
            else -> throw StrictJsonSyntaxException("Unexpected character in JSON.")
        }
    }

    private fun consumeLiteral(expectedRest: String) {
        for (ch in expectedRest) {
            val next = readChar()
            if (next != ch.code) {
                if (next == -1) throw EOFException("Unexpected end of literal.")
                throw StrictJsonSyntaxException("Malformed literal.")
            }
        }
        val lookahead = readChar()
        if (lookahead != -1) {
            if (!isValueDelimiter(lookahead)) {
                throw StrictJsonSyntaxException("Malformed literal delimiter.")
            }
            pushedChar = lookahead
        }
    }

    private fun readStringBody(): String {
        val sb = StringBuilder()
        while (true) {
            val c = readChar()
            when {
                c == -1 -> throw EOFException("Unterminated string.")
                c == '"'.code -> return sb.toString()
                c < 0x20 -> throw StrictJsonSyntaxException("Unescaped control character in string.")
                c == '\\'.code -> {
                    val esc = readChar()
                    when (esc) {
                        -1 -> throw EOFException("Unterminated escape sequence.")
                        '"'.code -> sb.append('"')
                        '\\'.code -> sb.append('\\')
                        '/'.code -> sb.append('/')
                        'b'.code -> sb.append('\b')
                        'f'.code -> sb.append('\u000C')
                        'n'.code -> sb.append('\n')
                        'r'.code -> sb.append('\r')
                        't'.code -> sb.append('\t')
                        'u'.code -> {
                            var codeUnit = 0
                            repeat(4) {
                                val hex = readChar()
                                if (hex == -1) throw EOFException("Unterminated unicode escape.")
                                val digit = Character.digit(hex, 16)
                                if (digit < 0) throw StrictJsonSyntaxException("Invalid unicode escape.")
                                codeUnit = (codeUnit shl 4) or digit
                            }
                            sb.append(codeUnit.toChar())
                        }
                        else -> throw StrictJsonSyntaxException("Invalid escape sequence.")
                    }
                }
                else -> sb.append(c.toChar())
            }
        }
    }

    private fun readNumber(first: Int): String {
        val sb = StringBuilder()
        var current = first
        if (current == '-'.code) {
            sb.append('-')
            current = readChar()
            if (current !in '0'.code..'9'.code) {
                if (current == -1) throw EOFException("Incomplete number.")
                throw StrictJsonSyntaxException("Expected digit after '-'.")
            }
        }
        if (current == '0'.code) {
            sb.append('0')
            current = readChar()
            if (current in '0'.code..'9'.code) {
                throw StrictJsonSyntaxException("Leading zeros are not allowed in JSON numbers.")
            }
        } else {
            while (current in '0'.code..'9'.code) {
                sb.append(current.toChar())
                current = readChar()
            }
        }
        if (current == '.'.code) {
            sb.append('.')
            current = readChar()
            if (current !in '0'.code..'9'.code) {
                if (current == -1) throw EOFException("Incomplete fractional number.")
                throw StrictJsonSyntaxException("Expected digit after decimal point.")
            }
            while (current in '0'.code..'9'.code) {
                sb.append(current.toChar())
                current = readChar()
            }
        }
        if (current == 'e'.code || current == 'E'.code) {
            sb.append(current.toChar())
            current = readChar()
            if (current == '+'.code || current == '-'.code) {
                sb.append(current.toChar())
                current = readChar()
            }
            if (current !in '0'.code..'9'.code) {
                if (current == -1) throw EOFException("Incomplete exponent.")
                throw StrictJsonSyntaxException("Expected digit in exponent.")
            }
            while (current in '0'.code..'9'.code) {
                sb.append(current.toChar())
                current = readChar()
            }
        }
        if (current != -1) {
            if (!isValueDelimiter(current)) {
                throw StrictJsonSyntaxException("Unexpected character after number.")
            }
            pushedChar = current
        }
        return sb.toString()
    }

    private fun isValueDelimiter(ch: Int): Boolean =
        ch == ' '.code || ch == '\t'.code || ch == '\n'.code || ch == '\r'.code ||
            ch == ','.code || ch == '}'.code || ch == ']'.code

    private fun nextNonWhitespace(): Int {
        while (true) {
            val c = readChar()
            if (c != ' '.code && c != '\t'.code && c != '\n'.code && c != '\r'.code) {
                return c
            }
        }
    }

    private fun readChar(): Int {
        if (pushedChar != NO_CHAR) {
            val c = pushedChar
            pushedChar = NO_CHAR
            return c
        }
        return reader.read()
    }

    private companion object {
        const val NO_CHAR = -2
    }
}
