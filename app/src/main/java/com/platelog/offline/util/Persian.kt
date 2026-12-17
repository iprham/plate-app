package com.platelog.offline.util

/** A parsed Iranian private-car plate: 2 digits, 1 letter, 3 digits, 2-digit region code. */
data class PlateParts(
    val first: String,
    val letter: String,
    val last: String,
    val region: String
) {
    /** True when some character is an unknown placeholder '?' (shown as «؟»). */
    val hasUnknown: Boolean
        get() = (first + letter + last + region).contains('?')

    val isComplete: Boolean
        get() = first.length == 2 && letter.isNotEmpty() && last.length == 3 && region.length == 2 && !hasUnknown

    /** Persian display text, e.g. "۱۲ ب ۳۴۵ ایران ۳۸" (logical order, shown right-to-left). */
    fun display(): String =
        "${Persian.show(first)} ${Persian.show(letter)} ${Persian.show(last)} ایران ${Persian.show(region)}"

    /** Compact ASCII-digit key used for searching, e.g. "12ب34538". */
    fun searchKey(): String = first + letter + last + region
}

object Persian {
    /** The full Persian alphabet (32 letters) so any letter can be typed, picked or recognised. */
    val plateLetters: List<String> = listOf(
        "الف", "ب", "پ", "ت", "ث", "ج", "چ", "ح", "خ", "د", "ذ", "ر", "ز", "ژ", "س", "ش",
        "ص", "ض", "ط", "ظ", "ع", "غ", "ف", "ق", "ک", "گ", "ل", "م", "ن", "و", "ه", "ی"
    )

    private const val PERSIAN_ZERO = '۰'
    private const val ARABIC_ZERO = '٠'

    fun toPersianDigits(s: String): String = buildString(s.length) {
        for (c in s) append(if (c in '0'..'9') (PERSIAN_ZERO + (c - '0')) else c)
    }

    /** Persian digits for display; the unknown marker '?' is shown as «؟». Same length as the input. */
    fun show(s: String): String = toPersianDigits(s).replace('?', '؟')

    /** Plate field filter: ASCII digits plus the unknown marker '?' (also accepts «؟»), at most [maxLen] chars. */
    fun plateField(s: String, maxLen: Int): String =
        toAsciiDigits(s).replace('؟', '?').filter { it in '0'..'9' || it == '?' }.take(maxLen)

    /** Persian and Arabic-Indic digits -> ASCII digits. */
    fun toAsciiDigits(s: String): String = buildString(s.length) {
        for (c in s) {
            when (c) {
                in '۰'..'۹' -> append('0' + (c - PERSIAN_ZERO))
                in '٠'..'٩' -> append('0' + (c - ARABIC_ZERO))
                else -> append(c)
            }
        }
    }

    /** Keeps only digits (any script) and returns ASCII digits, truncated to [maxLen]. */
    fun digitsOnly(s: String, maxLen: Int): String =
        toAsciiDigits(s).filter { it in '0'..'9' }.take(maxLen)

    /** Normalises Arabic letter variants and a few common OCR spellings to a plate letter. */
    fun normalizeLetter(s: String): String {
        val t = s.trim()
            .replace('ك', 'ک')
            .replace('ي', 'ی')
            .replace('ى', 'ی')
            .replace("آ", "الف")
        if (t == "ا" || t == "أ" || t == "إ") return "الف"
        return t
    }

    /** Returns the canonical plate letter for what the user typed, or null if it is not a plate letter. */
    fun matchLetter(input: String): String? {
        val t = normalizeLetter(input.filter { !it.isWhitespace() })
        return if (t in plateLetters) t else null
    }

    private val letterRegexAlternation: String by lazy {
        // "ا" / "آ" / "أ" / "إ" are accepted too (the OCR model writes alef as a single "ا")
        (plateLetters + listOf("ا", "آ", "أ", "إ")).sortedByDescending { it.length }.joinToString("|")
    }

    private val plateRegex: Regex by lazy {
        Regex("(\\d{2})\\s*($letterRegexAlternation)\\s*(\\d{3})\\s*(\\d{2})")
    }

    /**
     * Parses free text (OCR output or user text) into plate parts. Accepts Persian/ASCII digits,
     * ignores separators such as '|', '-', spaces and the word "ایران".
     */
    fun parsePlate(raw: String): PlateParts? {
        val cleaned = toAsciiDigits(raw)
            .replace("ایران", " ")
            .replace('ك', 'ک').replace('ي', 'ی').replace('ى', 'ی')
            .replace(Regex("[^\\d\\p{L}]+"), " ")
            .trim()
        // Re-join so that "12 ب 345 38" and "12ب34538" both parse.
        val m = plateRegex.find(cleaned) ?: plateRegex.find(cleaned.replace(" ", "")) ?: return null
        return PlateParts(m.groupValues[1], normalizeLetter(m.groupValues[2]), m.groupValues[3], m.groupValues[4])
    }

    /** Normalised search needle: ASCII digits, normalised letters, no separators. */
    fun searchNeedle(q: String): String =
        toAsciiDigits(q)
            .replace('ك', 'ک').replace('ي', 'ی').replace('ى', 'ی')
            .replace("ایران", "")
            .replace(Regex("[^\\d\\p{L}]+"), "")
}
