package wallcrawl.elopenmike.com.core.database.repository

import wallcrawl.elopenmike.com.core.model.DumbbellRack
import wallcrawl.elopenmike.com.core.model.EquipmentProfile

/** Strict bounded row encoding for saved multi-gym equipment profiles. */
internal object EquipmentProfilesCodec {
    private const val MAX_ENCODED_LENGTH = 65_536

    fun encode(profiles: List<EquipmentProfile>): String {
        require(profiles.size <= EquipmentProfile.MAX_PROFILES) {
            "At most ${EquipmentProfile.MAX_PROFILES} equipment profiles are supported."
        }
        require(profiles.map(EquipmentProfile::id).distinct().size == profiles.size) {
            "Equipment profile identifiers must be unique."
        }
        if (profiles.isEmpty()) return "[]"
        val out = StringBuilder()
        out.append('[')
        profiles.forEachIndexed { index, profile ->
            profile.validate()
            if (index > 0) out.append(',')
            out.append("{\"id\":")
            appendJsonString(out, profile.id)
            out.append(",\"name\":")
            appendJsonString(out, profile.name)
            out.append(",\"equipment\":[")
            profile.equipment.forEachIndexed { eqIndex, item ->
                if (eqIndex > 0) out.append(',')
                appendJsonString(out, item)
            }
            out.append(']')
            profile.dumbbellRack?.let { rack ->
                out.append(",\"dumbbellRack\":")
                out.append(DumbbellRackCodec.encode(rack))
            }
            out.append('}')
        }
        out.append(']')
        return out.toString().also {
            require(it.length <= MAX_ENCODED_LENGTH) { "Equipment profiles encoding exceeds limit." }
        }
    }

    fun decode(raw: String): List<EquipmentProfile> {
        require(raw.length <= MAX_ENCODED_LENGTH) { "Equipment profiles payload exceeds limit." }
        if (raw == "[]") return emptyList()
        val parser = StrictJsonParser(raw)
        val profiles = parser.readProfileList()
        parser.expectEnd()
        require(profiles.map(EquipmentProfile::id).distinct().size == profiles.size) {
            "Duplicate equipment profile identifier."
        }
        require(encode(profiles) == raw) { "Noncanonical equipment profiles encoding." }
        return profiles
    }

    private fun appendJsonString(out: StringBuilder, value: String) {
        out.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                else -> {
                    require(!ch.isISOControl()) { "Control characters are not allowed in equipment profiles." }
                    out.append(ch)
                }
            }
        }
        out.append('"')
    }

    private class StrictJsonParser(private val raw: String) {
        private var pos = 0

        fun readProfileList(): List<EquipmentProfile> {
            expectChar('[')
            if (peekChar() == ']') {
                pos++
                return emptyList()
            }
            val result = mutableListOf<EquipmentProfile>()
            while (true) {
                require(result.size < EquipmentProfile.MAX_PROFILES) {
                    "Too many equipment profiles."
                }
                result += readProfile()
                when (peekChar()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return result
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' in equipment profiles array.")
                }
            }
        }

        private fun readProfile(): EquipmentProfile {
            expectChar('{')
            var id: String? = null
            var name: String? = null
            var equipment: List<String>? = null
            var rack: DumbbellRack? = null
            val seen = mutableSetOf<String>()
            while (true) {
                val key = readString()
                require(seen.add(key)) { "Duplicate field in equipment profile: $key" }
                expectChar(':')
                when (key) {
                    "id" -> id = readString()
                    "name" -> name = readString()
                    "equipment" -> equipment = readStringList()
                    "dumbbellRack" -> rack = readDumbbellRack()
                    else -> throw IllegalArgumentException("Unknown field in equipment profile: $key")
                }
                when (peekChar()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        break
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' in equipment profile.")
                }
            }
            return EquipmentProfile(
                id = id ?: throw IllegalArgumentException("Equipment profile missing 'id'."),
                name = name ?: throw IllegalArgumentException("Equipment profile missing 'name'."),
                equipment = equipment ?: throw IllegalArgumentException("Equipment profile missing 'equipment'."),
                dumbbellRack = rack
            )
        }

        private fun readDumbbellRack(): DumbbellRack {
            val start = pos
            expectChar('{')
            var depth = 1
            var inString = false
            var escaped = false
            while (pos < raw.length && depth > 0) {
                val ch = raw[pos++]
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (ch == '\\') {
                        escaped = true
                    } else if (ch == '"') {
                        inString = false
                    }
                } else {
                    when (ch) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> depth--
                    }
                }
            }
            require(depth == 0) { "Unterminated dumbbell rack object." }
            return DumbbellRackCodec.decode(raw.substring(start, pos))
        }

        private fun readStringList(): List<String> {
            expectChar('[')
            if (peekChar() == ']') {
                pos++
                return emptyList()
            }
            val result = mutableListOf<String>()
            while (true) {
                require(result.size < EquipmentProfile.MAX_EQUIPMENT_ITEMS) {
                    "Too many equipment entries."
                }
                result += readString()
                when (peekChar()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return result
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' in string array.")
                }
            }
        }

        private fun readString(): String {
            expectChar('"')
            val out = StringBuilder()
            while (pos < raw.length) {
                val ch = raw[pos++]
                when (ch) {
                    '"' -> return out.toString()
                    '\\' -> {
                        require(pos < raw.length) { "Unterminated escape sequence." }
                        when (val esc = raw[pos++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            else -> throw IllegalArgumentException("Unsupported escape sequence: \\$esc")
                        }
                    }
                    else -> {
                        require(!ch.isISOControl()) { "Unescaped control character in JSON string." }
                        out.append(ch)
                    }
                }
            }
            throw IllegalArgumentException("Unterminated JSON string.")
        }

        private fun expectChar(expected: Char) {
            require(pos < raw.length && raw[pos] == expected) {
                "Expected '$expected' at index $pos."
            }
            pos++
        }

        private fun peekChar(): Char? = if (pos < raw.length) raw[pos] else null

        fun expectEnd() {
            require(pos == raw.length) { "Trailing characters after equipment profiles payload." }
        }
    }
}
