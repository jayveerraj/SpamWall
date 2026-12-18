package com.jayveerraj.spamwall.rules

/** A country and its international calling code, e.g. `IN` and `91`. */
data class Country(val iso: String, val code: String)

object Countries {
    /**
     * Countries with their own calling code. Members of the North American plan other than the US
     * and Canada (Jamaica, Puerto Rico...) and small territories sharing a code are left out:
     * they have no code of their own, so a country rule for them would block the bigger country too.
     */
    val all: List<Country> = """
        AF93 AL355 DZ213 AD376 AO244 AR54 AM374 AW297 AU61 AT43 AZ994 BH973 BD880 BY375 BE32 BZ501
        BJ229 BT975 BO591 BA387 BW267 BR55 BN673 BG359 BF226 BI257 KH855 CM237 CA1 CV238 CF236 TD235
        CL56 CN86 CO57 KM269 CG242 CD243 CK682 CR506 CI225 HR385 CU53 CW599 CY357 CZ420 DK45 DJ253
        EC593 EG20 SV503 GQ240 ER291 EE372 SZ268 ET251 FK500 FO298 FJ679 FI358 FR33 GF594 PF689 GA241
        GM220 GE995 DE49 GH233 GI350 GR30 GL299 GP590 GT502 GN224 GW245 GY592 HT509 HN504 HK852 HU36
        IS354 IN91 ID62 IR98 IQ964 IE353 IL972 IT39 JP81 JO962 KZ7 KE254 KI686 KP850 KR82 XK383
        KW965 KG996 LA856 LV371 LB961 LS266 LR231 LY218 LI423 LT370 LU352 MO853 MG261 MW265 MY60 MV960
        ML223 MT356 MH692 MQ596 MR222 MU230 MX52 FM691 MD373 MC377 MN976 ME382 MA212 MZ258 MM95 NA264
        NR674 NP977 NL31 NC687 NZ64 NI505 NE227 NG234 NU683 MK389 NO47 OM968 PK92 PW680 PS970 PA507
        PG675 PY595 PE51 PH63 PL48 PT351 QA974 RE262 RO40 RU7 RW250 WS685 SM378 ST239 SA966 SN221
        RS381 SC248 SL232 SG65 SK421 SI386 SB677 SO252 ZA27 SS211 ES34 LK94 PM508 SD249 SR597 SE46
        CH41 SY963 TW886 TJ992 TZ255 TH66 TL670 TG228 TK690 TO676 TN216 TR90 TM993 TV688 UG256 UA380
        AE971 GB44 US1 UY598 UZ998 VU678 VE58 VN84 WF681 YE967 ZM260 ZW263 SH290 IO246 NF672
    """.trim().split(Regex("\\s+")).map { Country(it.take(2), it.drop(2)) }

    private val byIso = all.associateBy { it.iso }

    fun byIso(iso: String?): Country? = iso?.uppercase()?.let { byIso[it] }

    /**
     * The country whose calling code begins [digits], or null. Calling codes never start with
     * another code, so at most one code fits; among countries sharing it, [preferredIso] wins.
     */
    fun forDigits(digits: String, preferredIso: String? = null): Country? {
        val fitting = all.filter { digits.startsWith(it.code) }
        return fitting.firstOrNull { it.iso == preferredIso?.uppercase() }
            ?: fitting.firstOrNull { it.iso in MAIN_FOR_SHARED_CODE }
            ?: fitting.firstOrNull()
    }

    /** The country named for a shared calling code when the phone's own country doesn't use it. */
    private val MAIN_FOR_SHARED_CODE = setOf("US", "RU")

    /** Other countries a rule for [country]'s calling code also covers, e.g. Kazakhstan for Russia (+7). */
    fun sharingCode(country: Country): List<Country> = all.filter { it.code == country.code && it.iso != country.iso }
}

/** The kinds of rule the editor offers, from the simplest to the raw pattern syntax. */
enum class RuleKind { NUMBER, STARTS_WITH, ENDS_WITH, CONTAINS, COUNTRY, SENDER, ADVANCED }

/**
 * Why a [RuleDraft] can't be saved yet. [NOT_A_NAME]: a sender name without letters, which is a
 * phone number. [NOT_A_HEADER]: an Indian sender header with characters other than letters and digits.
 */
enum class DraftProblem { NO_DIGITS, NOT_DIGITS, NO_COUNTRY, INVALID_PATTERN, NOT_A_NAME, NOT_A_HEADER }

/**
 * What the rule editor shows: a [kind] of match, the [country] and the digits the user typed in
 * [input] (the sender name for [RuleKind.SENDER], the raw pattern for [RuleKind.ADVANCED]). Saved
 * as a [RulePattern] string, so rules written by hand, imported from lists or built here all work
 * the same way.
 *
 * Sender rules for India ([isIndianSender]) match a business's header through any operator,
 * optionally only messages of [messageType]; elsewhere they match the sender name exactly.
 */
data class RuleDraft(
    val kind: RuleKind,
    val country: Country? = null,
    val input: String = "",
    val messageType: MessageType? = null,
) {
    val usesCountry: Boolean get() = kind == RuleKind.NUMBER || kind == RuleKind.STARTS_WITH || kind == RuleKind.COUNTRY
    val usesDigits: Boolean get() = kind != RuleKind.COUNTRY && kind != RuleKind.SENDER && kind != RuleKind.ADVANCED
    val isIndianSender: Boolean get() = kind == RuleKind.SENDER && country?.iso == INDIA

    /** For [isIndianSender] drafts: the header typed, without operator prefix or type suffix; empty for any header. */
    val header: String get() = IndianSender.parseTyped(input)?.header ?: SenderId.normalize(input)

    val problem: DraftProblem? get() = when {
        isIndianSender -> when {
            header.any { it !in 'A'..'Z' && it !in '0'..'9' } -> DraftProblem.NOT_A_HEADER
            header.isEmpty() && messageType == null -> DraftProblem.NO_DIGITS
            else -> null
        }
        kind == RuleKind.ADVANCED || kind == RuleKind.SENDER -> when {
            input.isBlank() -> DraftProblem.NO_DIGITS
            kind == RuleKind.SENDER && !SenderId.isName(input) -> DraftProblem.NOT_A_NAME
            !RulePattern.isValid(rawPattern()) -> DraftProblem.INVALID_PATTERN
            else -> null
        }
        usesDigits && input.any { !it.isDigit() && it !in FORMATTING } -> DraftProblem.NOT_DIGITS
        usesCountry && country == null && !(usesDigits && typedInternational) -> DraftProblem.NO_COUNTRY
        usesDigits && body().isEmpty() -> DraftProblem.NO_DIGITS
        else -> null
    }

    /** The pattern to save, or null while there is a [problem]. */
    fun toPattern(): String? {
        if (problem != null) return null
        return when (kind) {
            RuleKind.NUMBER -> body()
            RuleKind.STARTS_WITH -> body() + "*"
            RuleKind.ENDS_WITH -> "*" + body()
            RuleKind.CONTAINS -> "*" + body() + "*"
            RuleKind.COUNTRY -> "+${country!!.code}*"
            RuleKind.SENDER -> if (isIndianSender) IndianSender.pattern(header, messageType) else rawPattern()
            RuleKind.ADVANCED -> rawPattern()
        }
    }

    /**
     * What the rule is about, as the user would read it: `+91 140` for "starts with +91 140",
     * `*-P` for the sender name pattern `sender:*-P`, the header (possibly empty) for
     * [isIndianSender] drafts.
     */
    fun shown(): String? {
        val pattern = toPattern() ?: return null
        return when {
            isIndianSender -> header
            kind == RuleKind.SENDER -> pattern.substring(SenderPattern.PREFIX.length)
            else -> pattern.trim('*')
        }
    }

    private fun rawPattern(): String =
        if (kind == RuleKind.SENDER) SenderPattern.PREFIX + SenderId.normalize(input) else input.trim()

    private val typedInternational: Boolean
        get() = input.trim().let { it.startsWith('+') || it.startsWith("00") }

    private fun body(): String {
        val digits = input.filter { it.isDigit() }
        if (kind == RuleKind.ENDS_WITH || kind == RuleKind.CONTAINS) return digits
        if (typedInternational) {
            val international = if (input.trim().startsWith('+')) digits else digits.drop(2)
            if (international.isEmpty()) return ""
            val code = Countries.forDigits(international)?.code ?: return "+$international"
            return "+$code ${international.drop(code.length)}".trimEnd()
        }
        val code = country?.code ?: return ""
        val national = withoutTrunkPrefix(code, digits)
        return if (national.isEmpty()) "" else "+$code $national"
    }

    companion object {
        /** The only country whose sender names the editor understands: see [IndianSender]. */
        const val INDIA = "IN"

        private val FORMATTING = setOf(' ', '-', '.', '(', ')', '+', '\t')

        /** Calling codes whose numbers really start with 0, so a leading 0 isn't a trunk prefix to drop. */
        private val ZERO_IS_PART_OF_NUMBER = setOf("39", "225", "241", "242", "378")

        /**
         * Drops the prefix people dial before national numbers but which isn't part of the
         * international number: `0` in most countries (`098765...` in India), `1` in North America.
         */
        private fun withoutTrunkPrefix(code: String, digits: String): String = when {
            code == "1" && digits.startsWith('1') -> digits.drop(1)
            code !in ZERO_IS_PART_OF_NUMBER && digits.startsWith('0') -> digits.drop(1)
            else -> digits
        }

        /**
         * Reads a saved pattern back into the simplest editor form that saves it unchanged in
         * meaning; anything the simple forms can't express opens as [RuleKind.ADVANCED].
         * [homeIso] picks the country among those sharing a calling code (US or Canada for +1).
         */
        fun fromPattern(pattern: String, homeIso: String? = null): RuleDraft {
            val advanced = RuleDraft(RuleKind.ADVANCED, input = pattern)
            val trimmed = pattern.trim()
            if (SenderPattern.isSenderPattern(trimmed)) {
                IndianSender.fromPattern(trimmed)?.let {
                    val indian = RuleDraft(RuleKind.SENDER, Countries.byIso(INDIA), it.header, it.type)
                    if (indian.problem == null) return indian
                }
                val sender = RuleDraft(RuleKind.SENDER, input = SenderId.normalize(trimmed.substring(SenderPattern.PREFIX.length)))
                return if (sender.problem == null) sender else advanced
            }
            if (trimmed.startsWith('/')) return advanced
            val cleaned = trimmed.filterNot { it in FORMATTING }
            if (cleaned.any { !it.isDigit() && it != '*' }) return advanced

            val digits = cleaned.trim('*')
            if (digits.isEmpty() || '*' in digits) return advanced
            val leading = cleaned.startsWith('*')
            val trailing = cleaned.endsWith('*')
            val home = Countries.byIso(homeIso)
            return when {
                leading && trailing -> RuleDraft(RuleKind.CONTAINS, home, digits)
                leading -> RuleDraft(RuleKind.ENDS_WITH, home, digits)
                else -> {
                    val country = Countries.forDigits(digits, homeIso) ?: return advanced
                    val national = digits.drop(country.code.length)
                    when {
                        trailing && national.isEmpty() -> RuleDraft(RuleKind.COUNTRY, country)
                        national.isEmpty() -> advanced
                        // A national part the editor would change on save (a leading trunk prefix) stays as typed.
                        withoutTrunkPrefix(country.code, national) != national -> advanced
                        trailing -> RuleDraft(RuleKind.STARTS_WITH, country, national)
                        else -> RuleDraft(RuleKind.NUMBER, country, national)
                    }
                }
            }
        }
    }
}
