package com.mks.store.domain

import com.mks.store.data.Product

/**
 * Short item codes for billing without voice: one letter for the shelf group + a number.
 * P = milk & curd, V = vegetables, F = fruit, G = grocery, O = others.  e.g. V01 = tomato.
 */
object ItemCode {
    data class Group(val letter: Char, val ta: String, val en: String)

    val groups = listOf(
        Group('P', "பால்", "Milk"),
        Group('V', "காய்", "Veg"),
        Group('F', "பழம்", "Fruit"),
        Group('G', "மளிகை", "Grocery"),
        Group('O', "மற்றவை", "Others")
    )

    fun letterOf(category: String): Char = when (category) {
        Catalog.MILK -> 'P'
        Catalog.VEG -> 'V'
        Catalog.FRUIT -> 'F'
        Catalog.GRAIN, Catalog.FLOUR, Catalog.OIL, Catalog.SPICE, Catalog.SUGAR, Catalog.TEA -> 'G'
        else -> 'O'
    }

    fun format(letter: Char, n: Int): String = letter.uppercaseChar() + n.toString().padStart(2, '0')

    /** "v1", "V01", "v 01" → "V01"; null when it is not a code. */
    fun normalize(text: String): String? {
        val s = text.trim().replace(" ", "").uppercase()
        if (s.length < 2) return null
        val l = s[0]
        if (groups.none { it.letter == l }) return null
        val n = s.substring(1).toIntOrNull() ?: return null
        if (n <= 0) return null
        return format(l, n)
    }

    /** The lowest free number for this letter. */
    fun next(letter: Char, used: Collection<String>): String {
        val taken = used.mapNotNull { normalize(it) }.filter { it[0] == letter }.map { it.substring(1).toInt() }.toHashSet()
        var n = 1
        while (n in taken) n++
        return format(letter, n)
    }

    /** Codes for every product that has none (or a clashing one), keeping the existing ones. */
    fun assign(products: List<Product>): Map<Long, String> {
        val used = HashSet<String>()
        val out = LinkedHashMap<Long, String>()
        val ordered = products.sortedBy { it.id }
        val needs = ArrayList<Product>()
        for (p in ordered) {
            val c = normalize(p.code)
            if (c != null && used.add(c)) {
                if (c != p.code) out[p.id] = c
            } else needs += p
        }
        for (p in needs) {
            val c = next(letterOf(p.category), used)
            used += c
            out[p.id] = c
        }
        return out
    }

    /** Find by code, barcode, or exact code typed in the search box. */
    fun find(text: String, products: List<Product>): Product? {
        val raw = text.trim()
        if (raw.isEmpty()) return null
        normalize(raw)?.let { c -> products.firstOrNull { it.code == c }?.let { return it } }
        if (raw.length >= 6 && raw.all { it.isDigit() }) products.firstOrNull { it.barcode == raw }?.let { return it }
        return null
    }

    /** A picture for the tile: the owner's choice, else a guess from the name or group. */
    private val emojiCache = java.util.concurrent.ConcurrentHashMap<Long, Pair<String, String>>()

    fun emojiOf(p: Product): String {
        if (p.emoji.isNotBlank()) return p.emoji
        val key = p.nameTa + "|" + p.nameEn + "|" + p.aliases + "|" + p.category
        emojiCache[p.id]?.let { if (it.first == key) return it.second }
        return guessEmoji(p).also { if (p.id != 0L) emojiCache[p.id] = key to it }
    }

    private fun guessEmoji(p: Product): String {
        val n = (p.nameTa + " " + p.nameEn + " " + p.aliases).lowercase()
        for ((keys, e) in known) if (keys.any { it in n }) return e
        return when (p.category) {
            Catalog.VEG -> "🥬"; Catalog.FRUIT -> "🍎"; Catalog.MILK -> "🥛"; Catalog.GRAIN -> "🌾"
            Catalog.FLOUR -> "🫓"; Catalog.OIL -> "🫗"; Catalog.SPICE -> "🌶"; Catalog.SUGAR -> "🧂"
            Catalog.TEA -> "☕"; Catalog.SOAP -> "🧼"; Catalog.SNACK -> "🍪"; Catalog.HOME -> "🏠"
            else -> "📦"
        }
    }

    private val known = listOf(
        listOf("தக்காளி", "tomato") to "🍅",
        listOf("வெங்காய", "onion") to "🧅",
        listOf("உருளை", "potato") to "🥔",
        listOf("கேரட்", "carrot") to "🥕",
        listOf("கத்தரி", "கத்திரி", "brinjal") to "🍆",
        listOf("மிளகாய்", "chilli", "chili") to "🌶",
        listOf("பூண்டு", "garlic") to "🧄",
        listOf("இஞ்சி", "ginger") to "🫚",
        listOf("வெள்ளரி", "cucumber") to "🥒",
        listOf("முட்டைக்கோஸ்", "கோஸ்", "cabbage") to "🥬",
        listOf("பீன்ஸ்", "beans") to "🫛",
        listOf("சோளம்", "corn") to "🌽",
        listOf("தேங்காய்", "coconut") to "🥥",
        listOf("எலுமிச்சை", "lemon") to "🍋",
        listOf("வாழைப்பழ", "banana") to "🍌",
        listOf("ஆப்பிள்", "apple") to "🍎",
        listOf("ஆரஞ்சு", "orange") to "🍊",
        listOf("திராட்சை", "grape") to "🍇",
        listOf("மாம்பழ", "mango") to "🥭",
        listOf("தயிர்", "curd") to "🥣",
        listOf("பால்", "milk") to "🥛",
        listOf("முட்டை", "egg") to "🥚",
        listOf("அரிசி", "rice") to "🍚",
        listOf("பருப்பு", "dal") to "🫘",
        listOf("எண்ணெய்", "oil") to "🫗",
        listOf("சர்க்கரை", "sugar") to "🍬",
        listOf("உப்பு", "salt") to "🧂",
        listOf("டீ", "tea") to "🍵",
        listOf("காபி", "coffee") to "☕",
        listOf("பிஸ்கட்", "biscuit") to "🍪",
        listOf("ரொட்டி", "bread") to "🍞",
        listOf("சோப்", "soap") to "🧼"
    )
}
