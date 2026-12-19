package cl.nexus.eq.autoeq

import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType

/** Lee el formato paramétrico de AutoEq / Equalizer APO. */
object AutoEqParser {
    data class Profile(val preampDb: Double?, val filters: List<FilterSpec>)

    private val preampRe = Regex("""^Preamp:\s*(-?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
    private val filterRe = Regex(
        """^Filter\s*\d+:\s*(ON|OFF)\s+(\w+)\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz(?:\s+Gain\s+(-?\d+(?:\.\d+)?)\s*dB)?(?:\s+Q\s+(\d+(?:\.\d+)?))?""",
        RegexOption.IGNORE_CASE,
    )
    private val types = mapOf(
        "PK" to FilterType.PEAKING, "PEQ" to FilterType.PEAKING,
        "LSC" to FilterType.LOWSHELF, "LS" to FilterType.LOWSHELF, "LSQ" to FilterType.LOWSHELF,
        "HSC" to FilterType.HIGHSHELF, "HS" to FilterType.HIGHSHELF, "HSQ" to FilterType.HIGHSHELF,
        "LP" to FilterType.LOWPASS, "LPQ" to FilterType.LOWPASS,
        "HP" to FilterType.HIGHPASS, "HPQ" to FilterType.HIGHPASS,
    )

    fun parse(text: String): Profile {
        var preamp: Double? = null
        val filters = ArrayList<FilterSpec>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            require(!line.startsWith("GraphicEQ:", ignoreCase = true)) {
                "formato GraphicEQ todavía no soportado; usa el formato paramétrico de AutoEq"
            }
            val pm = preampRe.find(line)
            if (pm != null) {
                preamp = pm.groupValues[1].toDouble()
                continue
            }
            val fm = filterRe.find(line) ?: continue
            if (fm.groupValues[1].equals("OFF", ignoreCase = true)) continue
            val type = types[fm.groupValues[2].uppercase()]
                ?: throw IllegalArgumentException("tipo AutoEq no soportado: ${fm.groupValues[2]}")
            filters += FilterSpec(
                type,
                fm.groupValues[3].toDouble(),
                fm.groupValues[4].ifEmpty { "0" }.toDouble(),
                fm.groupValues[5].ifEmpty { "0.707" }.toDouble(),
            )
        }
        return Profile(preamp, filters)
    }
}
