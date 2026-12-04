package com.mks.store.domain

import com.mks.store.data.Product
import com.mks.store.data.UnitType
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Understands what the shop owner says, in Tamil or English, in any order and style.
 *
 * It does not read the sentence like grammar. It LOOKS FOR the few things that matter and
 * ignores every other word ("நம்ம", "வந்து", "அப்போ", "சரி" ...):
 *   1. the item       – searched anywhere in the sentence (Stock items, then a built-in dictionary)
 *   2. the quantity   – "இரண்டரைக் கிலோ", "2.5 kg", "கால்", "250 கிராம்"
 *   3. money amounts  – "250 ரூபாய்", "₹300", "300க்கு விக்கணும்"
 *   4. which amount is the buying price and which is the selling price
 */
object VoiceParser {

    enum class Kind { QTY, AMOUNT, LOT, AMBIGUOUS, NONE }

    data class Result(
        val heard: String,
        val product: Product?,
        val kind: Kind,
        /** base units (g / ml / pcs) when kind == QTY or LOT */
        val qty: Long = 0,
        /** paise when kind == AMOUNT, or the lot total when kind == LOT */
        val amount: Long = 0,
        /** the bare number said when kind == AMBIGUOUS, e.g. "பருப்பு 100" */
        val bare: BigDecimal = BigDecimal.ZERO,
        /** the item name that was heard (for adding a new item) */
        val name: String = "",
        /** unit heard with the quantity: WEIGHT, VOLUME or PIECE, null if none */
        val heardUnit: String? = null
    )

    /** Everything found in one sentence. */
    data class Heard(
        val text: String,
        /** matching item from Stock, if any */
        val product: Product?,
        /** item name: the Stock name, the dictionary name, or the leftover words */
        val name: String,
        /** true when the name came from Stock or the dictionary (not a guess) */
        val nameKnown: Boolean,
        /** English name from Stock or the dictionary, "" if not known */
        val nameEn: String,
        /** WEIGHT / VOLUME / PIECE from the spoken unit, the Stock item or the dictionary */
        val unitType: String?,
        /** quantity in base units (g / ml / pcs), 0 when none was said */
        val qty: Long,
        /** money amounts in the order they were said (paise) */
        val amounts: List<Long>,
        /** buying total (paise) */
        val cost: Long?,
        /** selling total (paise) */
        val sell: Long?,
        /** a number said without any unit, e.g. "பருப்பு 100" */
        val bare: BigDecimal?,
        val marginBp: Long?,
        val marginFixed: Long?,
        /** the buying amount was said for 1 kg / L / piece ("கிலோ 30 ரூபா") */
        val costIsPerUnit: Boolean = false,
        /** the selling amount was said for 1 kg / L / piece ("கிலோ 40-க்கு விக்கணும்") */
        val sellIsPerUnit: Boolean = false
    ) {
        private fun perUnit(total: Long?, isPerUnit: Boolean): Long? {
            if (total == null) return null
            return if (qty > 0 && !isPerUnit) Pricing.rateFromLot(total, qty, unitType ?: UnitType.WEIGHT) else total
        }

        /** buying price per kg / L / piece */
        val costPerUnit: Long? get() = perUnit(cost, costIsPerUnit)

        /** selling price per kg / L / piece */
        val sellPerUnit: Long? get() = perUnit(sell, sellIsPerUnit)
    }

    private enum class U { KG, G, L, ML, PCS, RUPEE }

    private val units: List<Pair<String, U>> = listOf(
        "கிலோகிராம்" to U.KG, "கிலோ" to U.KG, "கிலொ" to U.KG, "kilogram" to U.KG, "kilo" to U.KG, "kgs" to U.KG, "kg" to U.KG,
        "கிராம்" to U.G, "grams" to U.G, "gram" to U.G, "gms" to U.G, "gm" to U.G, "g" to U.G,
        "மில்லி" to U.ML, "மிலி" to U.ML, "ml" to U.ML,
        "லிட்டர்" to U.L, "லீட்டர்" to U.L, "litre" to U.L, "liter" to U.L, "ltr" to U.L, "l" to U.L,
        "பாக்கெட்" to U.PCS, "பாக்கெட்டு" to U.PCS, "எண்ணம்" to U.PCS, "packet" to U.PCS, "packets" to U.PCS,
        "pieces" to U.PCS, "piece" to U.PCS, "pcs" to U.PCS, "nos" to U.PCS,
        "ரூபாய்" to U.RUPEE, "ரூபா" to U.RUPEE, "ரூ" to U.RUPEE, "rupees" to U.RUPEE, "rupee" to U.RUPEE,
        "rs" to U.RUPEE, "₹" to U.RUPEE,
        // Tamil said in English letters (when voice typing is in English)
        "rooba" to U.RUPEE, "roobai" to U.RUPEE, "rubai" to U.RUPEE, "ruba" to U.RUPEE, "rupai" to U.RUPEE, "ruva" to U.RUPEE,
        "roova" to U.RUPEE, "rooba" to U.RUPEE, "kilova" to U.KG, "kiloku" to U.KG, "gramu" to U.G
    )

    /** Tamil forms with endings: கிலோவுக்கு, ரூபாய்க்கு, கிராமுக்கு, லிட்டருக்கு */
    private val tamilUnitPrefixes = listOf(
        "கிலோ" to U.KG, "கிராம" to U.G, "லிட்டர" to U.L, "லீட்டர" to U.L, "மில்லி" to U.ML,
        "ரூபா" to U.RUPEE, "பாக்கெட" to U.PCS
    )

    private val fractions: Map<String, BigDecimal> = mapOf(
        "கால்" to bd("0.25"), "கால" to bd("0.25"), "அரை" to bd("0.5"), "அர" to bd("0.5"), "முக்கால்" to bd("0.75"),
        "ஒன்றரை" to bd("1.5"), "ஒண்ணரை" to bd("1.5"), "ஒன்னரை" to bd("1.5"),
        "இரண்டரை" to bd("2.5"), "ரெண்டரை" to bd("2.5"), "மூன்றரை" to bd("3.5"), "மூணரை" to bd("3.5"),
        "நாலரை" to bd("4.5"), "நான்கரை" to bd("4.5"), "ஐந்தரை" to bd("5.5"), "அஞ்சரை" to bd("5.5"),
        "quarter" to bd("0.25"), "half" to bd("0.5"), "arai" to bd("0.5"), "kaal" to bd("0.25"),
        "mukkal" to bd("0.75"), "onnara" to bd("1.5"), "onnarai" to bd("1.5"), "rendara" to bd("2.5"), "rendarai" to bd("2.5"),
        "irandarai" to bd("2.5"), "randara" to bd("2.5"), "moonara" to bd("3.5"), "munara" to bd("3.5"), "naalara" to bd("4.5"),
        "anjara" to bd("5.5")
    )

    private val numberWords: Map<String, Long> = mapOf(
        "ஒரு" to 1, "ஒன்று" to 1, "ஒன்னு" to 1, "ஒண்ணு" to 1,
        "இரண்டு" to 2, "ரெண்டு" to 2, "மூன்று" to 3, "மூணு" to 3, "நான்கு" to 4, "நாலு" to 4,
        "ஐந்து" to 5, "அஞ்சு" to 5, "ஆறு" to 6, "ஏழு" to 7, "எட்டு" to 8, "ஒன்பது" to 9,
        "பத்து" to 10, "பதினைந்து" to 15, "இருபது" to 20, "இருவது" to 20, "முப்பது" to 30,
        "நாற்பது" to 40, "நாப்பது" to 40, "ஐம்பது" to 50, "அம்பது" to 50, "அறுபது" to 60,
        "எழுபது" to 70, "எண்பது" to 80, "தொண்ணூறு" to 90, "நூறு" to 100, "நூற்று" to 100, "நூத்தி" to 100,
        "இருநூறு" to 200, "இருநூற்று" to 200, "இருநூத்தி" to 200, "முந்நூறு" to 300, "முன்னூறு" to 300,
        "முன்னூற்று" to 300, "முன்னூத்தி" to 300, "நானூறு" to 400, "நானூற்று" to 400, "ஐநூறு" to 500,
        "ஐநூற்று" to 500, "அஞ்சுநூறு" to 500, "ஆயிரம்" to 1000, "ஆயிரத்து" to 1000,
        "நூத்தம்பது" to 150, "இருநூத்தம்பது" to 250, "முன்னூத்தம்பது" to 350,
        "onnu" to 1, "ondru" to 1, "oru" to 1, "rendu" to 2, "irandu" to 2, "randu" to 2, "moonu" to 3, "munu" to 3,
        "naalu" to 4, "nalu" to 4, "anju" to 5, "ainthu" to 5, "aaru" to 6, "ezhu" to 7, "elu" to 7, "ettu" to 8, "onbathu" to 9,
        "pathu" to 10, "padhu" to 10, "irupathu" to 20, "iruvathu" to 20, "muppathu" to 30, "naapathu" to 40, "narpathu" to 40,
        "ambathu" to 50, "aimbathu" to 50, "arubathu" to 60, "aruvathu" to 60, "ezhubathu" to 70, "enbathu" to 80,
        "thonnooru" to 90, "nooru" to 100, "noothi" to 100, "irunooru" to 200, "irunoothi" to 200, "munnooru" to 300,
        "munnoothi" to 300, "naanooru" to 400, "naanoothi" to 400, "ainooru" to 500, "anjunooru" to 500, "aayiram" to 1000,
        "noothambathu" to 150, "irunoothambathu" to 250, "munnoothambathu" to 350,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "fifteen" to 15, "twenty" to 20, "thirty" to 30,
        "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
        "hundred" to 100
    )

    /** Words that say "this amount is the SELLING price" (prefix match). */
    private val sellMarkers = listOf("vikka", "vikkanum", "vikkira", "virka", "virkanum", "விற்க", "விற்கிற", "விற்ப", "விற்கு", "விக்க", "விக்கிற", "விக்கு", "விற்", "sell", "selling", "sale", "mrp")

    /** Words that say "this amount is the BUYING price". */
    private val costMarkers = listOf("vangina", "vaangina", "vangi", "vaangi", "வாங்கின", "வாங்கி", "வாங்குன", "வாங்கிய", "அடக்க", "bought", "buy", "cost", "purchase", "purchased")

    /** Common spoken words that are never an item name. Only used when the item is new. */
    private val fillers = setOf(
        "நம்ம", "நாம", "நான்", "வந்து", "அது", "இது", "அந்த", "இந்த", "அப்போ", "அப்ப", "இப்போ", "இப்ப", "சரி",
        "வைக்கணும்", "வைக்கணு", "வைக்க", "வச்சு", "வைங்க", "வை", "போடு", "போடுங்க", "போடணும்", "கொடு", "கொடுங்க",
        "குடு", "குடுங்க", "வேணும்", "வேண்டும்", "எடு", "எடுங்க", "பண்ணு", "பண்ணுங்க", "பண்ணணும்", "அப்படின்னா",
        "அப்படி", "என்ன", "எவ்வளவு", "மொத்தம்", "மொத்தமா", "விலை", "ரேட்", "ரேட்டு", "லாபம்", "சேர்", "சேர்க்கணும்",
        "ஒரு", "க்கு", "கு", "ன்னு", "னு", "ஓகே", "தான்", "மட்டும்", "இருக்கு", "ஆகும்",
        "வேண்டியது", "வேண்டிய", "வேணும்னா", "நாம்", "விலைக்கு", "அதை", "அத", "இதை", "சொல்லு", "சொல்லுங்க",
        "ok", "okay", "and", "for", "of", "worth", "give", "me", "please", "the", "a", "add", "rate", "price", "margin", "profit"
    )

    private fun bd(s: String) = BigDecimal(s)

    /** "இரண்டரைக்" -> "இரண்டரை": Tamil adds a doubled consonant before the next word. */
    private fun stripSandhi(t: String): String {
        for (suf in listOf("க்", "ச்", "ப்", "த்")) {
            if (t.length > suf.length + 1 && t.endsWith(suf)) {
                val before = t[t.length - suf.length - 1]
                if (before in "ைாுிீூே") return t.dropLast(suf.length)
            }
        }
        return t
    }

    private fun unitOfRaw(token: String): U? {
        units.firstOrNull { it.first == token }?.let { return it.second }
        for ((p, u) in tamilUnitPrefixes) if (token.startsWith(p)) return u
        return null
    }

    private fun unitOf(token: String): U? = unitOfRaw(token) ?: unitOfRaw(stripSandhi(token))

    private fun numberOfRaw(token: String): BigDecimal? {
        val t = token.removeSuffix("க்கு").removeSuffix("கு").removeSuffix("க்")
        Regex("^(\\d+)/(\\d+)$").find(t)?.let { m ->
            val a = m.groupValues[1].toBigDecimal()
            val b = m.groupValues[2].toBigDecimal()
            if (b.signum() == 0) return null
            return a.divide(b, 4, RoundingMode.HALF_UP)
        }
        if (Regex("^\\d+(\\.\\d+)?$").matches(t)) return t.toBigDecimal()
        fractions[t]?.let { return it }
        numberWords[t]?.let { return BigDecimal.valueOf(it) }
        return null
    }

    private fun numberOf(token: String): BigDecimal? = numberOfRaw(token) ?: numberOfRaw(stripSandhi(token))

    private fun isMarker(token: String, list: List<String>) = list.any { token.startsWith(it) }

    fun tokenize(text: String): List<String> {
        var s = text.lowercase()
            .replace("₹", " ₹ ")
            .replace(Regex("(\\d),(\\d{3})(?!\\d)"), "$1$2")
            .replace(Regex("(\\d),(\\d{1,2})(?!\\d)"), "$1.$2")
            .replace(Regex("(\\d)([^\\d\\s./%])"), "$1 $2")
            .replace(Regex("([^\\d\\s./₹])(\\d)"), "$1 $2")
            .replace(Regex("[,!?;:\"()]"), " ")
        s = s.replace(Regex("\\s+"), " ").trim()
        return if (s.isEmpty()) emptyList() else s.split(" ").map { it.trim('.') }.filter { it.isNotEmpty() }
    }

    /** Splits "அரை கிலோ சர்க்கரை, 10 ரூபா பருப்பு" into separate items. */
    fun splitItems(text: String): List<String> =
        text.split(Regex(",|\\band\\b|மற்றும்|அப்புறம்|அப்றம்"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /** One line of a spoken price list. Totals are set only when a lot ("5 கிலோ 150") was said. */
    data class PriceLine(
        val heard: Heard,
        val product: Product?,
        val name: String,
        val unitType: String,
        val qty: Long,
        val costPerUnit: Long?,
        val sellPerUnit: Long?,
        val costTotal: Long?,
        val sellTotal: Long?
    )

    /**
     * "தக்காளி 5 கிலோ 150, 200-க்கு விக்கணும் வெங்காயம் 40" -> one line per item.
     * A plain number with no quantity ("வெங்காயம் 40") is the price for 1 kg / L / piece.
     */
    fun priceList(text: String, products: List<Product>): List<PriceLine> =
        splitByItems(text, products).mapNotNull { part ->
            val h = understand(part, products)
            if (h.name.isBlank() && h.product == null) return@mapNotNull null
            var cost = h.costPerUnit
            val sell = h.sellPerUnit
            if (cost == null && sell == null && h.bare != null && h.qty == 0L) cost = toBase(h.bare, 100)
            if (cost == null && sell == null) return@mapNotNull null
            val unit = h.product?.unitType ?: h.unitType ?: UnitType.WEIGHT
            PriceLine(
                heard = h, product = h.product, name = h.product?.nameTa ?: h.name, unitType = unit, qty = h.qty,
                costPerUnit = cost, sellPerUnit = sell,
                costTotal = if (h.qty > 0 && !h.costIsPerUnit) h.cost else null,
                sellTotal = if (h.qty > 0 && !h.sellIsPerUnit) h.sell else null
            )
        }

    /** Length of an item name starting at token [i] (1-3 words), or 0. Strict, so prices never split wrongly. */
    private fun nameAt(tokens: List<String>, i: Int, products: List<Product>): Int {
        fun plain(t: String) = numberOf(t) == null && unitOf(t) == null && t !in fillers && t != "per" &&
            !isMarker(t, sellMarkers) && !isMarker(t, costMarkers) && !t.startsWith("-") && t != "₹"
        for (size in 3 downTo 1) {
            if (i + size > tokens.size) continue
            val w = tokens.subList(i, i + size)
            if (!w.all { plain(it) }) continue
            val q = norm(w.joinToString("").removeSuffix("க்கு"))
            if (q.length < 2) continue
            if (products.any { p -> namesOf(p).any { windowScore(q, it) >= 0.75 } }) return size
            if (Lexicon.items.any { it.names.any { n -> windowScore(q, norm(n)) >= 0.82 } }) return size
        }
        return 0
    }

    /**
     * Price lists where each item name comes first:
     * "தக்காளி 5 கிலோ 150 200-க்கு விக்கணும் வெங்காயம் 10 கிலோ 400 கத்திரி 50"
     * -> one part per item. A part with no item name ("200-க்கு விக்கணும்") stays with the item before it.
     * (Billing keeps [splitItems], where the name may come after the quantity.)
     */
    fun splitByItems(text: String, products: List<Product>): List<String> {
        val protectedText = text
            .replace(Regex("(\\d),(\\d{3})(?!\\d)"), "$1$2")
            .replace(Regex("(\\d),(\\d{1,2})(?!\\d)"), "$1.$2")
        val rough = splitItems(protectedText)
        val merged = ArrayList<String>()
        for (part in rough) {
            val toks = tokenize(part)
            val hasName = toks.indices.any { nameAt(toks, it, products) > 0 }
            if (!hasName && merged.isNotEmpty()) merged[merged.lastIndex] = merged.last() + " " + part
            else merged.add(part)
        }
        val out = ArrayList<String>()
        for (part in merged) {
            val toks = tokenize(part)
            var cur = ArrayList<String>()
            var hasName = false
            var hasNum = false
            var i = 0
            while (i < toks.size) {
                val n = nameAt(toks, i, products)
                if (n > 0) {
                    if (hasName && hasNum) {
                        out.add(cur.joinToString(" ")); cur = ArrayList(); hasNum = false
                    }
                    hasName = true
                    repeat(n) { cur.add(toks[i + it]) }
                    i += n
                    continue
                }
                if (numberOf(toks[i]) != null) hasNum = true
                cur.add(toks[i]); i++
            }
            if (cur.isNotEmpty()) out.add(cur.joinToString(" "))
        }
        return out
    }

    private class Num(val value: BigDecimal, var unit: U?, val pos: Int) {
        var role: Int = 0 // 0 = not known, 1 = cost, 2 = sell
        var perUnit: Boolean = false
        /** index of the last token that belongs to this number (its unit, if any) */
        var end: Int = pos
    }

    private fun toBase(v: BigDecimal, factor: Long): Long =
        v.multiply(BigDecimal.valueOf(factor)).setScale(0, RoundingMode.HALF_UP).toLong()

    private fun unitTypeOf(u: U?): String? = when (u) {
        U.KG, U.G -> UnitType.WEIGHT
        U.L, U.ML -> UnitType.VOLUME
        U.PCS -> UnitType.PIECE
        else -> null
    }

    /** Finds everything in one sentence. Words it does not know are simply ignored. */
    fun understand(text: String, products: List<Product>): Heard {
        // Margin given as % ("லாபம் 20 சதவீதம்", "10%") or as ₹ after "லாபம்"
        var work = " " + text.lowercase() + " "
        var bp: Long? = null
        var fixed: Long? = null
        val pct = Regex("(\\d+(?:\\.\\d+)?)\\s*(%|சதவீதம்|சதவிகிதம்|சதம்|பர்சென்ட்|பெர்சன்ட்|percent)").find(work)
        if (pct != null) {
            bp = toBase(BigDecimal(pct.groupValues[1]), 100)
            work = work.removeRange(pct.range)
        } else {
            val fx = Regex("(?:லாபம்|margin|profit)\\s*(\\d+(?:\\.\\d+)?)\\s*(ரூபா\\S*|ரூ|rs|rupees?|₹)?").find(work)
            if (fx != null) {
                val v = BigDecimal(fx.groupValues[1])
                if (fx.groupValues[2].isNotEmpty()) fixed = toBase(v, 100) else bp = toBase(v, 100)
                work = work.removeRange(fx.range)
            }
        }

        val tokens = tokenize(work)
        val nums = ArrayList<Num>()
        val sellPos = ArrayList<Int>()
        val costPos = ArrayList<Int>()
        // runs of plain words (item name candidates), split by numbers / units / markers
        val groups = ArrayList<MutableList<String>>()
        var current = mutableListOf<String>()
        var rupeeBefore = false
        var looseUnit: U? = null // "தக்காளி கிலோ 30 ரூபா" -> a unit with no number before it
        val loosePos = ArrayList<Int>() // where such units are, and "per"
        var afterPer = false

        fun breakGroup() {
            if (current.isNotEmpty()) groups.add(current)
            current = mutableListOf()
        }

        var i = 0
        while (i < tokens.size) {
            val tok = tokens[i]
            if (tok == "per" || tok == "ஒன்னுக்கு" || tok == "ஒண்ணுக்கு" || tok == "ஒன்றுக்கு") {
                loosePos.add(i); afterPer = true; breakGroup(); i++; continue
            }
            if (isMarker(tok, sellMarkers)) { sellPos.add(i); breakGroup(); i++; continue }
            if (isMarker(tok, costMarkers)) { costPos.add(i); breakGroup(); i++; continue }
            val n = numberOf(tok)
            if (n != null) {
                breakGroup()
                val start = i
                var value = n
                // join "இருநூறு ஐம்பது" -> 250, "இருபது ஐந்து" -> 25
                while (i + 1 < tokens.size) {
                    val next = numberOf(tokens[i + 1]) ?: break
                    // only number WORDS join ("இருபது ஐந்து" = 25); "பால் 10 ரெண்டு" stays 10 and 2
                    val digitsHere = tokens[i].any { it.isDigit() }
                    val digitsNext = tokens[i + 1].any { it.isDigit() }
                    if (digitsHere && digitsNext && !tokens[i + 1].contains('/')) break
                    if (digitsHere != digitsNext && !tokens[i + 1].contains('/')) break
                    if (fractions.containsKey(tokens[i + 1]) || fractions.containsKey(stripSandhi(tokens[i + 1]))) break
                    if (value.stripTrailingZeros().scale() <= 0 && next < BigDecimal.ONE && tokens[i + 1].contains('/')) {
                        // "2 1/2" -> 2.5
                        value += next; i++
                    } else if (value >= BigDecimal(100) && next < value && value.remainder(BigDecimal(100)).signum() == 0) {
                        value += next; i++
                    } else if (value >= BigDecimal(10) && next < BigDecimal(10) && value.remainder(BigDecimal.TEN).signum() == 0) {
                        value += next; i++
                    } else break
                }
                var unit: U? = null
                if (i + 1 < tokens.size) {
                    val u = unitOf(tokens[i + 1])
                    if (u != null) {
                        unit = u; i++
                    }
                }
                if (unit == null && rupeeBefore) unit = U.RUPEE
                rupeeBefore = false
                nums.add(Num(value, unit, start).also { it.end = i })
                i++
                continue
            }
            val u = unitOf(tok)
            if (u != null) {
                breakGroup()
                val last = nums.lastOrNull()
                if (!afterPer && last != null && last.unit == null && i - last.end <= 1) { last.unit = u; last.end = i }
                else if (u == U.RUPEE) rupeeBefore = true
                else {
                    loosePos.add(i)
                    if (looseUnit == null) looseUnit = u
                }
                afterPer = false
                i++
                continue
            }
            current.add(tok)
            i++
        }
        breakGroup()

        // "அரை கிலோ 40": with no ரூபாய் at all, a plain number after the quantity is the price
        // "இரண்டரை கிலோ 250 300": both are prices (buying, then selling)
        if (nums.none { it.unit == U.RUPEE }) {
            val q = nums.firstOrNull { it.unit != null }
            if (q != null) nums.filter { it.unit == null && it.pos > q.end }.take(2).forEach { it.unit = U.RUPEE }
        }

        // distance in meaningful words: filler words like "வேண்டிய விலை" in between do not count
        fun dist(a: Int, b: Int): Int {
            val lo = minOf(a, b)
            val hi = maxOf(a, b)
            if (hi - lo <= 1) return hi - lo
            return 1 + (lo + 1 until hi).count { tokens[it] !in fillers && unitOf(tokens[it]) == null && tokens[it] != "க்கு" }
        }

        // A bare number right next to a selling / buying word is money: "300க்கு விக்கணும்"
        for (nm in nums) {
            if (nm.unit == null && (sellPos + costPos).any { dist(it, nm.pos) <= 2 || dist(it, nm.end) <= 2 }) nm.unit = U.RUPEE
        }

        // Which amount is buying and which is selling.
        // Each selling / buying word picks ONE amount: "விக்கிற விலை 120" takes the amount after it,
        // "300 ரூபாய்க்கு விற்கணும்" takes the amount before it (the "க்கு" ending ties them).
        var money = nums.filter { it.unit == U.RUPEE }
        fun hasKku(m: Num): Boolean {
            val own = tokens.getOrNull(m.end) ?: ""
            val next = tokens.getOrNull(m.end + 1) ?: ""
            return own.endsWith("க்கு") || own.endsWith("கு") || next == "க்கு" || next == "கு" || next.startsWith("க்கு")
        }
        fun bind(markers: List<Int>, role: Int) {
            for (mk in markers) {
                var best: Num? = null
                var bestD = 99.0
                for (m in money) {
                    if (m.role != 0) continue
                    val d: Double = if (m.pos > mk) dist(mk, m.pos).toDouble()
                    else {
                        val gap = dist(m.end, mk).toDouble()
                        if (hasKku(m)) gap - 0.5 else gap + 1.5
                    }
                    if (d <= 3.0 && d < bestD) { bestD = d; best = m }
                }
                best?.role = role
            }
        }
        // "கிலோ 40 ரூபாய்", "35 ரூபாய்க்கு கிலோ", "ஒன்னு 8 ரூபாய்", "46 per kg", "ஒரு கிலோ 180":
        // the amount is for ONE kg / L / piece, not for the whole lot
        for (m in money) {
            val prev = m.pos - 1
            var next = m.end + 1
            if (tokens.getOrNull(next) == "க்கு" || tokens.getOrNull(next) == "கு") next++
            val prevNum = nums.firstOrNull { it !== m && it.end == prev }
            val prevIsOne = prevNum != null && prevNum.unit != U.RUPEE && prevNum.value.compareTo(BigDecimal.ONE) == 0
            // a unit word AFTER the amount only counts when no other number follows it
            // ("35 ரூபாய்க்கு கிலோ விக்கணும்" yes, "150 ரூபாய் கிலோ 40" no: that கிலோ belongs to 40)
            val nextOwnsIt = next in loosePos && nums.none { it.pos == next + 1 }
            m.perUnit = prev in loosePos || nextOwnsIt || prevIsOne
        }
        bind(sellPos, 2)
        bind(costPos, 1)
        var costNum = money.firstOrNull { it.role == 1 }
        var sellNum = money.firstOrNull { it.role == 2 }
        val unknown = money.filter { it.role == 0 }
        if (costNum == null && unknown.isNotEmpty()) costNum = unknown.first()
        if (sellNum == null && unknown.size >= 2) sellNum = unknown[1]
        // a lone amount next to a sell word is the selling price, so no buying price
        if (costNum == sellNum) costNum = null

        // Item: search every 1-3 word window against Stock items, then the dictionary
        var bestProduct: Product? = null
        var bestProductScore = 0.0
        var bestLex: Lexicon.Item? = null
        var bestLexScore = 0.0
        for (g in groups) {
            for (size in 3 downTo 1) {
                for (s in 0..g.size - size) {
                    val window = g.subList(s, s + size)
                    if (size == 1 && window[0] in fillers) continue
                    val q = norm(window.joinToString("").removeSuffix("க்கு"))
                    if (q.length < 2) continue
                    for (p in products) for (nm in namesOf(p)) {
                        val sc = windowScore(q, nm)
                        if (sc > bestProductScore) { bestProductScore = sc; bestProduct = p }
                    }
                    for (item in Lexicon.items) for (nm in item.names) {
                        val sc = windowScore(q, norm(nm))
                        if (sc > bestLexScore) { bestLexScore = sc; bestLex = item }
                    }
                }
            }
        }
        var product = if (bestProductScore >= 0.62) bestProduct else null
        val lex = if (bestLexScore >= 0.75) bestLex else null

        // Packet items sold at different prices ("ஆவின் பால் ₹23" / "₹25"): the price said picks the packet.
        // "ஆவின் 25 ரெண்டு" = two ₹25 packets, not ₹25 of milk.
        val found = product
        if (found != null && found.unitType == UnitType.PIECE) {
            val base = baseName(found)
            val variants = products.filter { it.unitType == UnitType.PIECE && baseName(it) == base }
            if (variants.size > 1) {
                for (nm in nums.filter { it.unit == U.RUPEE || it.unit == null }) {
                    val paise = toBase(nm.value, 100)
                    val pick = variants.firstOrNull { Pricing.sellRate(it.costPaise, it.marginType, it.marginValue) == paise } ?: continue
                    product = pick
                    nums.remove(nm)
                    if (costNum === nm) costNum = null
                    if (sellNum === nm) sellNum = null
                    money = money.filter { it !== nm }
                    break
                }
            }
        }

        val name: String
        val known: Boolean
        var nameEn = ""
        when {
            product != null -> { name = product.nameTa.ifBlank { product.nameEn }; nameEn = product.nameEn; known = true }
            lex != null -> { name = lex.ta; nameEn = lex.en; known = true }
            else -> {
                // New item not in the dictionary: the first words that are not filler
                val guess = groups.map { g -> g.filter { it !in fillers } }.firstOrNull { it.isNotEmpty() }
                name = guess?.joinToString(" ")?.removeSuffix("க்கு") ?: ""
                known = false
            }
        }

        val qtyNum = nums.firstOrNull { it.unit != null && it.unit != U.RUPEE }
        val spokenUnit = unitTypeOf(qtyNum?.unit) ?: unitTypeOf(looseUnit)
        val unitType = spokenUnit ?: product?.unitType ?: lex?.unitType
        val isPiece = (product?.unitType ?: unitType) == UnitType.PIECE

        var qty = 0L
        if (qtyNum != null) {
            qty = when (qtyNum.unit) {
                U.KG, U.L -> if (isPiece) qtyNum.value.toLong() else toBase(qtyNum.value, 1000)
                U.G, U.ML -> if (isPiece) qtyNum.value.toLong() else toBase(qtyNum.value, 1)
                else -> toBase(qtyNum.value, 1)
            }
        } else if (looseUnit != null && money.isNotEmpty()) {
            // "கிலோ 30 ரூபா" = price for 1 kg
            qty = if (looseUnit == U.KG || looseUnit == U.L) 1000 else if (looseUnit == U.PCS) 1 else 0
        }

        val bareNum = nums.firstOrNull { it.unit == null }
        // "சோப் 12 396 ரூபா": a bare count with money for a piece item is the quantity
        if (qty == 0L && bareNum != null && money.isNotEmpty() && isPiece) {
            qty = bareNum.value.setScale(0, RoundingMode.HALF_UP).toLong()
        }
        // a packet picked by its price with no count said = 1 packet
        if (product !== found && qty == 0L && money.isEmpty()) {
            qty = bareNum?.value?.setScale(0, RoundingMode.HALF_UP)?.toLong()?.takeIf { it > 0 } ?: 1L
        }

        return Heard(
            text = text,
            product = product,
            name = name.trim(),
            nameKnown = known,
            nameEn = nameEn,
            unitType = unitType,
            qty = qty,
            amounts = money.sortedBy { it.pos }.map { toBase(it.value, 100) },
            cost = costNum?.let { toBase(it.value, 100) },
            sell = sellNum?.let { toBase(it.value, 100) },
            bare = if (qty == 0L) bareNum?.value else null,
            marginBp = bp,
            marginFixed = fixed,
            costIsPerUnit = costNum?.perUnit ?: false,
            sellIsPerUnit = sellNum?.perUnit ?: false
        )
    }

    /** "ஆவின் பால் ₹23" -> "ஆவின்பால்": the name without its price, to group packet sizes. */
    private fun baseName(p: Product): String = norm(p.nameTa.replace(Regex("₹\\s*\\d+"), ""))

    /** Score for a spoken window against a known name; strict for short windows. */
    private fun windowScore(q: String, n: String): Double {
        if (n.isEmpty()) return 0.0
        if (q == n) return 1.0
        val short = minOf(q.length, n.length).toDouble()
        val long = maxOf(q.length, n.length).toDouble()
        if (q.length >= 3 && (n.contains(q) || q.contains(n))) {
            val r = short / long
            return if (r >= 0.4) 0.6 + 0.4 * r else 0.0
        }
        if (long - short > 4) return 0.0
        return 1.0 - levenshtein(q, n) / long
    }

    /** For billing: what the customer wants. */
    fun parse(text: String, products: List<Product>): Result {
        val h = understand(text, products)
        val pUnit = h.product?.unitType
        val amount = h.amounts.firstOrNull()
        val base = Result(text, h.product, Kind.NONE, name = h.name, heardUnit = h.unitType.takeIf { h.qty > 0 })
        return when {
            amount != null && h.qty > 0 -> base.copy(kind = Kind.LOT, qty = h.qty, amount = amount)
            amount != null -> base.copy(kind = Kind.AMOUNT, amount = amount)
            h.qty > 0 -> base.copy(kind = Kind.QTY, qty = h.qty)
            h.bare != null -> {
                val number = h.bare
                val isFraction = number < BigDecimal.ONE || number.stripTrailingZeros().scale() > 0
                when {
                    pUnit == UnitType.PIECE -> base.copy(kind = Kind.QTY, qty = number.setScale(0, RoundingMode.HALF_UP).toLong())
                    // "அரை", "ஒன்றரை", "2" alone for a weight item means kg / L
                    isFraction || number <= BigDecimal(5) -> base.copy(kind = Kind.QTY, qty = toBase(number, 1000), bare = number)
                    else -> base.copy(kind = Kind.AMBIGUOUS, bare = number)
                }
            }
            else -> base
        }
    }

    data class ItemSpeech(
        val name: String,
        val unitType: String?,
        /** cost per kg / L / piece in paise */
        val costPerUnit: Long?,
        /** margin in basis points (20% = 2000) */
        val marginBp: Long?,
        /** fixed margin in paise per unit */
        val marginFixed: Long?,
        /** selling price per kg / L / piece in paise, when the owner said the selling price */
        val sellPerUnit: Long? = null,
        /** quantity heard (base units), so a later answer like "300" can be worked out for it */
        val qty: Long = 0,
        /** English name when the item is in the dictionary */
        val nameEn: String = ""
    )

    /** For adding an item by voice, said in any style. */
    fun parseItem(text: String): ItemSpeech {
        val h = understand(text, emptyList())
        return ItemSpeech(h.name, h.unitType, h.costPerUnit, h.marginBp, h.marginFixed, h.sellPerUnit, h.qty, h.nameEn)
    }

    /**
     * Answer to one follow-up question. [lotQty] is the quantity heard earlier, so
     * "300" after "இரண்டரை கிலோ" means ₹300 for 2.5 kg = ₹120 per kg.
     * Returns the price per unit in paise, and the quantity if the answer had one.
     */
    fun priceAnswer(text: String, lotQty: Long, unitType: String): Pair<Long, Long>? =
        priceAnswerFull(text, lotQty, unitType)?.let { it.perUnit to it.qty }

    data class PriceAnswer(val perUnit: Long, val qty: Long, val total: Long, val unitType: String)

    fun priceAnswerFull(text: String, lotQty: Long, unitType: String): PriceAnswer? {
        val h = understand(text, emptyList())
        val total = h.amounts.firstOrNull()
            ?: h.bare?.let { toBase(it, 100) }
            ?: return null
        if (total <= 0) return null
        val unit = h.unitType ?: unitType
        val qty = if (h.qty > 0) h.qty else lotQty
        val perUnit = if (qty > 0) Pricing.rateFromLot(total, qty, unit) else total
        return PriceAnswer(perUnit, qty, total, unit)
    }

    // ---------------- product matching (search box and tests) ----------------

    private val NORM_RX = Regex("[\\s.,'\\-_/]")
    fun norm(s: String): String = s.lowercase().replace(NORM_RX, "")

    /** Cleaned names per item, worked out once and reused until the item's names change. */
    private val nameCache = java.util.concurrent.ConcurrentHashMap<Long, Pair<String, List<String>>>()

    fun namesOf(p: Product): List<String> {
        val key = p.nameTa + "|" + p.nameEn + "|" + p.aliases
        nameCache[p.id]?.let { if (it.first == key) return it.second }
        val names = (listOf(p.nameTa, p.nameEn) + p.aliases.split(',')).map { norm(it) }.filter { it.isNotEmpty() }
        if (p.id != 0L) nameCache[p.id] = key to names
        return names
    }

    /** Score 0..1 of how well [q] matches [n]. */
    fun score(q: String, n: String): Double {
        if (q.isEmpty() || n.isEmpty()) return 0.0
        if (q == n) return 1.0
        val short = minOf(q.length, n.length).toDouble()
        val long = maxOf(q.length, n.length).toDouble()
        if (n.contains(q) || q.contains(n)) return 0.6 + 0.4 * (short / long)
        val d = levenshtein(q, n)
        return 1.0 - d / long
    }

    fun match(query: String, products: List<Product>): Product? {
        val q = norm(query)
        if (q.isEmpty()) return null
        var best: Product? = null
        var bestScore = 0.0
        for (p in products) {
            for (n in namesOf(p)) {
                val s = score(q, n)
                if (s > bestScore) {
                    bestScore = s; best = p
                }
            }
        }
        return if (bestScore >= 0.62) best else null
    }

    /** For the search box: products whose names contain the typed text, best first. */
    fun search(query: String, products: List<Product>, limit: Int = 8): List<Product> {
        val q = norm(query)
        if (q.isEmpty()) return emptyList()
        return products
            .map { p -> p to (namesOf(p).maxOfOrNull { score(q, it) } ?: 0.0) }
            .filter { it.second >= 0.5 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    fun levenshtein(a: String, b: String): Int {
        val prev = IntArray(b.length + 1) { it }
        val cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            System.arraycopy(cur, 0, prev, 0, cur.size)
        }
        return prev[b.length]
    }
}
