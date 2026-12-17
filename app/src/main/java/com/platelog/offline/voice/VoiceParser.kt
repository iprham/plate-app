package com.platelog.offline.voice

import com.platelog.offline.util.Persian
import com.platelog.offline.util.PlateParts
import org.json.JSONObject

/** Spoken Persian words (digits, numbers, plate-letter names) loaded from assets/voice/words.json. */
class VoiceVocab(
    val ones: Map<String, Int>,
    val teens: Map<String, Int>,
    val tens: Map<String, Int>,
    val hundreds: Map<String, Int>,
    val and: Set<String>,
    val iran: Set<String>,
    /** Spoken name -> canonical plate letter. */
    val letters: Map<String, String>,
    /** Groups of letters that sound alike (used to offer alternatives). */
    val soundAlike: List<List<String>>
) {
    /** Every word the recogniser should know (used as the Vosk grammar). */
    fun allWords(): List<String> =
        (ones.keys + teens.keys + tens.keys + hundreds.keys + and + iran + letters.keys).distinct()

    companion object {
        fun norm(s: String): String = s.trim()
            .replace('ك', 'ک').replace('ي', 'ی').replace('ى', 'ی')
            .replace("‌", "")
            .replace(Regex("[ً-ٰٟ]"), "")

        private fun intMap(o: JSONObject): Map<String, Int> {
            val m = LinkedHashMap<String, Int>()
            for (k in o.keys()) m[norm(k)] = o.getInt(k)
            return m
        }

        fun fromJson(json: String): VoiceVocab {
            val o = JSONObject(json)
            val letters = LinkedHashMap<String, String>()
            val lo = o.getJSONObject("letters")
            for (letter in lo.keys()) {
                val arr = lo.getJSONArray(letter)
                for (i in 0 until arr.length()) letters[norm(arr.getString(i))] = letter
            }
            fun strSet(name: String): Set<String> {
                val a = o.getJSONArray(name)
                return (0 until a.length()).map { norm(a.getString(it)) }.toSet()
            }
            val groups = ArrayList<List<String>>()
            val ga = o.optJSONArray("letter_groups")
            if (ga != null) {
                for (i in 0 until ga.length()) {
                    val g = ga.getJSONArray(i)
                    groups.add((0 until g.length()).map { g.getString(it) })
                }
            }
            return VoiceVocab(
                intMap(o.getJSONObject("ones")), intMap(o.getJSONObject("teens")),
                intMap(o.getJSONObject("tens")), intMap(o.getJSONObject("hundreds")),
                strSet("and"), strSet("iran"), letters, groups
            )
        }
    }
}

/** Result of understanding one spoken plate. Unknown characters are '?' (shown as «؟»). */
data class VoiceParse(
    val parts: PlateParts,
    val letterKnown: Boolean,
    /** Other letters that sound like the recognised one (may be empty). */
    val letterAlternatives: List<String>,
    /** Number of digits that were actually understood (0..7). */
    val digitCount: Int,
    /** True when the digits did not fit the plate shape cleanly (extra digits, no letter heard, ...). */
    val uncertain: Boolean,
    val heard: String
) {
    val isComplete: Boolean get() = parts.isComplete
    /** A plate that should be flagged "needs review" when saved. */
    val needsReview: Boolean get() = !isComplete || uncertain
}

/**
 * Turns recognised Persian speech into plate parts. Understands full numbers
 * («بیست و هفت میم سیصد و بیست و چهار سی و هشت») and digit-by-digit speech
 * («دو هفت میم سه دو چهار سه هشت»), also mixed. The word «ایران» is optional.
 */
class VoiceParser(private val v: VoiceVocab) {

    private sealed class Atom {
        data class One(val v: Int) : Atom()
        data class Teen(val v: Int) : Atom()
        data class Tens(val v: Int) : Atom()
        data class Hund(val v: Int) : Atom()
        data class Raw(val digits: String) : Atom()
        data class Letter(val l: String) : Atom()
        object And : Atom()
        object Iran : Atom()
    }

    private fun tokenize(text: String): List<Atom> {
        val out = ArrayList<Atom>()
        for (tok in text.split(Regex("\\s+"))) {
            val t = VoiceVocab.norm(tok)
            if (t.isEmpty()) continue
            val ascii = Persian.toAsciiDigits(t)
            when {
                ascii.all { it in '0'..'9' } -> out.add(Atom.Raw(ascii))
                v.ones.containsKey(t) -> out.add(Atom.One(v.ones.getValue(t)))
                v.teens.containsKey(t) -> out.add(Atom.Teen(v.teens.getValue(t)))
                v.tens.containsKey(t) -> out.add(Atom.Tens(v.tens.getValue(t)))
                v.hundreds.containsKey(t) -> {
                    var h = v.hundreds.getValue(t)
                    // "سه صد" / "سی صد" spoken as two words -> 300
                    if (h == 100 && out.isNotEmpty()) {
                        val prev = out.last()
                        if (prev is Atom.One && prev.v in 2..9) { h = prev.v * 100; out.removeAt(out.size - 1) }
                        else if (prev is Atom.Tens && prev.v == 30) { h = 300; out.removeAt(out.size - 1) }
                    }
                    out.add(Atom.Hund(h))
                }
                v.and.contains(t) -> out.add(Atom.And)
                v.iran.contains(t) -> out.add(Atom.Iran)
                v.letters.containsKey(t) -> out.add(Atom.Letter(v.letters.getValue(t)))
                else -> { /* unknown word, "[unk]" etc. are ignored */ }
            }
        }
        return out
    }

    private fun at(a: List<Atom>, i: Int): Atom? = if (i in a.indices) a[i] else null
    private fun skipAnd(a: List<Atom>, j: Int): Int = if (at(a, j) is Atom.And) j + 1 else j

    /** Possible digit groups that start at [i], longest first, as (digits, nextIndex). */
    private fun groupOptions(a: List<Atom>, i: Int): List<Pair<String, Int>> {
        val res = ArrayList<Pair<String, Int>>()
        when (val x = a[i]) {
            is Atom.Raw -> res.add(x.digits to i + 1)
            is Atom.One -> res.add(x.v.toString() to i + 1)
            is Atom.Teen -> res.add(x.v.toString() to i + 1)
            is Atom.Tens -> {
                val j = skipAnd(a, i + 1)
                val hasAnd = j != i + 1
                val o = at(a, j)
                val merged = o is Atom.One && o.v in 1..9
                if (merged) res.add((x.v + (o as Atom.One).v).toString() to j + 1)
                // an explicit "و" before the digit means they belong together
                if (!(merged && hasAnd)) res.add(x.v.toString() to i + 1)
            }
            is Atom.Hund -> {
                val j = skipAnd(a, i + 1)
                val hasAnd1 = j != i + 1
                val n = at(a, j)
                if (n is Atom.Tens) {
                    val k = skipAnd(a, j + 1)
                    val hasAnd2 = k != j + 1
                    val o = at(a, k)
                    val merged = o is Atom.One && o.v in 1..9
                    if (merged) res.add((x.v + n.v + (o as Atom.One).v).toString() to k + 1)
                    if (!(merged && hasAnd2)) res.add((x.v + n.v).toString() to j + 1)
                } else if (n is Atom.Teen) {
                    res.add((x.v + n.v).toString() to j + 1)
                } else if (n is Atom.One && n.v in 1..9) {
                    res.add((x.v + n.v).toString() to j + 1)
                }
                val joined = n is Atom.Tens || n is Atom.Teen || (n is Atom.One && n.v in 1..9)
                if (!(joined && hasAnd1)) res.add(x.v.toString() to i + 1)
            }
            else -> res.add("" to i + 1)
        }
        return res
    }

    private var budget = 0

    /** All ways to cut [a] into digit groups, preferred (longest-first) readings first. */
    private fun enumerate(a: List<Atom>, i: Int): List<List<String>> {
        if (i >= a.size) return listOf(emptyList())
        if (a[i] is Atom.And || a[i] is Atom.Iran || a[i] is Atom.Letter) return enumerate(a, i + 1)
        val out = ArrayList<List<String>>()
        for ((g, next) in groupOptions(a, i)) {
            for (rest in enumerate(a, next)) {
                if (budget++ > 400) return out
                out.add(listOf(g) + rest)
            }
        }
        return out
    }

    private fun groupsOf(a: List<Atom>): List<List<String>> {
        budget = 0
        val r = enumerate(a, 0)
        return if (r.isEmpty()) listOf(emptyList()) else r
    }

    private fun len(g: List<String>): Int = g.sumOf { it.length }

    private fun pick(segs: List<List<String>>, target: Int): List<String> =
        segs.firstOrNull { len(it) == target } ?: segs.first()

    fun parse(text: String): VoiceParse {
        val atoms = tokenize(text)
        val li = atoms.indexOfFirst { it is Atom.Letter }
        val letter = if (li >= 0) (atoms[li] as Atom.Letter).l else null
        var uncertain = false

        val first: String
        val last: String
        val region: String

        if (letter == null) {
            // No letter heard: keep the digits in order, 2 + 3 + 2, so the user can fix the rest.
            val d = groupsOf(atoms).first().joinToString("")
            uncertain = true
            first = d.take(2).padEnd(2, '?')
            last = d.drop(2).take(3).padEnd(3, '?')
            region = d.drop(5).take(2).padEnd(2, '?')
        } else {
            val before = atoms.subList(0, li).filter { it is Atom.One || it is Atom.Teen || it is Atom.Tens || it is Atom.Hund || it is Atom.Raw || it is Atom.And }
            val after = atoms.subList(li + 1, atoms.size).filter { it !is Atom.Letter }

            // digits before the letter: the 2 closest to the letter
            val dl = pick(groupsOf(before), 2).joinToString("")
            if (dl.length > 2) uncertain = true
            first = if (dl.length > 2) dl.takeLast(2) else dl.padStart(2, '?')

            val iranIdx = after.indexOfFirst { it is Atom.Iran }
            val afterIran = if (iranIdx >= 0) after.subList(iranIdx + 1, after.size) else emptyList()
            val hasNumbersAfterIran = afterIran.any { it !is Atom.And }
            if (iranIdx >= 0 && hasNumbersAfterIran) {
                val b = after.subList(0, iranIdx)
                val d3 = pick(groupsOf(b), 3).joinToString("")
                val d2 = pick(groupsOf(afterIran), 2).joinToString("")
                if (d3.length > 3 || d2.length > 2) uncertain = true
                last = d3.take(3).padEnd(3, '?')
                region = d2.take(2).padEnd(2, '?')
            } else {
                val segs = groupsOf(after.filter { it !is Atom.Iran })
                val exact = segs.firstOrNull { len(it) == 5 }
                if (exact != null) {
                    val d = exact.joinToString("")
                    last = d.take(3); region = d.drop(3)
                } else {
                    val g = segs.first()
                    val d = g.joinToString("")
                    when {
                        d.length > 5 -> {
                            uncertain = true
                            last = d.take(3); region = d.drop(3).take(2)
                        }
                        d.length == 4 -> {
                            // region = trailing groups worth exactly 2 digits, the rest belongs to the 3-digit part
                            var idx = g.size
                            var r = ""
                            while (idx > 0 && r.length + g[idx - 1].length <= 2) {
                                r = g[idx - 1] + r; idx--
                                if (r.length == 2) break
                            }
                            if (r.length == 2) {
                                last = g.subList(0, idx).joinToString("").padEnd(3, '?')
                                region = r
                            } else {
                                last = d.take(3); region = d.drop(3).padEnd(2, '?')
                            }
                        }
                        else -> { // 0..3 digits: all of it belongs to the 3-digit part
                            last = d.padEnd(3, '?'); region = "??"
                        }
                    }
                }
            }
        }

        val parts = PlateParts(first, letter ?: "?", last, region)
        val digits = (first + last + region).count { it in '0'..'9' }
        val alts = if (letter == null) emptyList() else {
            val grp = v.soundAlike.firstOrNull { letter in it } ?: emptyList()
            grp.filter { it != letter && it in Persian.plateLetters }
        }
        return VoiceParse(parts, letter != null, alts, digits, uncertain, text.trim())
    }
}
