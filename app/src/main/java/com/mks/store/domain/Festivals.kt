package com.mks.store.domain

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * Special days for a Tirunelveli grocery shop, with what sells more on each.
 * Fixed festival dates are from the Tamil Nadu government holiday lists and Tamil panchangam (2026–2027);
 * Amavasai and Pournami are worked out from the moon. Owners can add their own days in the app.
 */
object Festivals {
    data class Day(val y: Int, val m: Int, val d: Int, val ta: String, val en: String, val itemsTa: String, val itemsEn: String)

    private const val POOJA_TA = "பூ, பழம், தேங்காய், வாழைப்பழம், கற்பூரம், ஊதுபத்தி, நெய், எண்ணெய்"
    private const val POOJA_EN = "flowers, fruit, coconut, banana, camphor, incense, ghee, oil"
    private const val SWEET_TA = "சர்க்கரை, வெல்லம், நெய், மைதா, கடலை மாவு, ரவை, எண்ணெய், பால்"
    private const val SWEET_EN = "sugar, jaggery, ghee, maida, besan, rava, oil, milk"

    val fixed: List<Day> = listOf(
        Day(2026, 12, 25, "கிறிஸ்துமஸ்", "Christmas", "மைதா, சர்க்கரை, முட்டை, வெண்ணெய், பால், கேக் பொருட்கள்", "maida, sugar, eggs, butter, milk, cake items"),
        Day(2027, 1, 1, "ஆங்கில புத்தாண்டு", "New Year", "பால், சர்க்கரை, snacks, cool drinks", "milk, sugar, snacks, cool drinks"),
        Day(2027, 1, 14, "போகி", "Bhogi", "வெல்லம், பச்சரிசி, பாசிப்பருப்பு, நெய், முந்திரி, ஏலக்காய், கரும்பு, மஞ்சள் கொத்து", "jaggery, raw rice, moong dal, ghee, cashew, cardamom, sugarcane, turmeric"),
        Day(2027, 1, 15, "பொங்கல்", "Pongal", "வெல்லம், பச்சரிசி, பாசிப்பருப்பு, நெய், முந்திரி, ஏலக்காய், காய்கறி எல்லாம், பால்", "jaggery, raw rice, moong dal, ghee, cashew, cardamom, all vegetables, milk"),
        Day(2027, 1, 16, "மாட்டுப் பொங்கல்", "Mattu Pongal", "வெல்லம், பச்சரிசி, பழம், காய்கறி", "jaggery, raw rice, fruit, vegetables"),
        Day(2027, 1, 17, "காணும் பொங்கல்", "Kaanum Pongal", "snacks, cool drinks, பால்", "snacks, cool drinks, milk"),
        Day(2027, 1, 22, "தைப்பூசம்", "Thai Poosam", POOJA_TA + ", பால்", POOJA_EN + ", milk"),
        Day(2027, 2, 6, "தை அமாவாசை", "Thai Amavasai", "காய்கறி (வாழைக்காய், பூசணி), வாழை இலை, எள், பச்சரிசி", "vegetables (raw banana, pumpkin), banana leaf, sesame, raw rice"),
        Day(2027, 3, 10, "ரம்ஜான்", "Ramzan", "சேமியா, சர்க்கரை, பால், நெய், முந்திரி, பேரீச்சம்பழம், அரிசி, எண்ணெய்", "vermicelli, sugar, milk, ghee, cashew, dates, rice, oil"),
        Day(2027, 4, 14, "தமிழ் புத்தாண்டு", "Tamil New Year", "$POOJA_TA, வெல்லம், மாங்காய், வேப்பம்பூ", "$POOJA_EN, jaggery, raw mango, neem flower"),
        Day(2027, 5, 17, "பக்ரீத்", "Bakrid", "அரிசி, எண்ணெய், நெய், மசாலா, தயிர், வெங்காயம், தக்காளி, சேமியா", "rice, oil, ghee, masala, curd, onion, tomato, vermicelli"),
        Day(2027, 8, 2, "ஆடி அமாவாசை", "Aadi Amavasai", "காய்கறி, வாழை இலை, எள், பச்சரிசி", "vegetables, banana leaf, sesame, raw rice"),
        Day(2027, 8, 3, "ஆடிப் பெருக்கு", "Aadi Perukku", "$POOJA_TA, சித்ரான்னம் பொருட்கள் (புளி, எலுமிச்சை, தேங்காய்)", "$POOJA_EN, mixed-rice items (tamarind, lemon, coconut)"),
        Day(2027, 9, 4, "விநாயகர் சதுர்த்தி", "Vinayagar Chathurthi", "$POOJA_TA, பச்சரிசி மாவு, வெல்லம், கடலைப்பருப்பு, எள், அவல், பொரி", "$POOJA_EN, rice flour, jaggery, chana dal, sesame, poha, puffed rice"),
        Day(2027, 10, 8, "ஆயுத பூஜை", "Ayudha Pooja", "$POOJA_TA, பொரி, கடலை, அவல், சுண்டல் பொருட்கள், வாழை இலை", "$POOJA_EN, puffed rice, gram, poha, sundal items, banana leaf"),
        Day(2027, 10, 9, "விஜயதசமி", "Vijayadasami", POOJA_TA, POOJA_EN),
        Day(2027, 10, 28, "தீபாவளி", "Deepavali", "$SWEET_TA, முந்திரி, பருப்பு, நல்லெண்ணெய்", "$SWEET_EN, cashew, dal, sesame oil"),
        Day(2027, 12, 11, "கார்த்திகை தீபம்", "Karthigai Deepam", "எண்ணெய், நெய், அகல் விளக்கு திரி, பொரி, வெல்லம், அவல், பழம்", "oil, ghee, lamp wicks, puffed rice, jaggery, poha, fruit"),
        Day(2027, 12, 25, "கிறிஸ்துமஸ்", "Christmas", "மைதா, சர்க்கரை, முட்டை, வெண்ணெய், பால், கேக் பொருட்கள்", "maida, sugar, eggs, butter, milk, cake items")
    )

    private val IST: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    fun dayStart(y: Int, m: Int, d: Int): Long = Calendar.getInstance(IST).apply {
        clear(); set(y, m - 1, d, 0, 0, 0)
    }.timeInMillis

    // ---------------- Moon (Meeus, Astronomical Algorithms ch. 49) ----------------

    private fun rad(x: Double) = x * PI / 180.0

    /** Julian Ephemeris Day of the new (phase 0) or full (phase 0.5) moon number k. */
    private fun moonJde(k: Double): Double {
        val t = k / 1236.85
        var jde = 2451550.09766 + 29.530588861 * k + 0.00015437 * t * t
        val e = 1 - 0.002516 * t
        val m = rad(2.5534 + 29.10535670 * k)
        val mp = rad(201.5643 + 385.81693528 * k + 0.0107582 * t * t)
        val f = rad(160.7108 + 390.67050284 * k - 0.0016118 * t * t)
        val om = rad(124.7746 - 1.56375588 * k)
        val full = (k - floor(k)) > 0.25
        jde += if (!full) {
            -0.40720 * sin(mp) + 0.17241 * e * sin(m) + 0.01608 * sin(2 * mp) + 0.01039 * sin(2 * f) +
                0.00739 * e * sin(mp - m) - 0.00514 * e * sin(mp + m) + 0.00208 * e * e * sin(2 * m) -
                0.00111 * sin(mp - 2 * f) - 0.00057 * sin(mp + 2 * f) + 0.00056 * e * sin(2 * mp + m) -
                0.00042 * sin(3 * mp) + 0.00042 * e * sin(m + 2 * f) + 0.00038 * e * sin(m - 2 * f) -
                0.00024 * e * sin(2 * mp - m) - 0.00017 * sin(om)
        } else {
            -0.40614 * sin(mp) + 0.17302 * e * sin(m) + 0.01614 * sin(2 * mp) + 0.01043 * sin(2 * f) +
                0.00734 * e * sin(mp - m) - 0.00515 * e * sin(mp + m) + 0.00209 * e * e * sin(2 * m) -
                0.00111 * sin(mp - 2 * f) - 0.00057 * sin(mp + 2 * f) + 0.00056 * e * sin(2 * mp + m) -
                0.00042 * sin(3 * mp) + 0.00042 * e * sin(m + 2 * f) + 0.00038 * e * sin(m - 2 * f) -
                0.00024 * e * sin(2 * mp - m) - 0.00017 * sin(om)
        }
        return jde
    }

    private fun jdeToMillis(jde: Double): Long = ((jde - 2440587.5) * 86_400_000.0).toLong() - 69_000L // ~ΔT

    /** New moon (Amavasai) and full moon (Pournami) moments between [from] and [to] (ms). */
    fun moonPhases(from: Long, to: Long): List<Pair<Long, Boolean>> {
        val yearsFrom2000 = (from - 946_684_800_000L) / (365.25 * 86_400_000.0)
        var k = floor(yearsFrom2000 * 12.3685) - 1
        val out = ArrayList<Pair<Long, Boolean>>()
        while (true) {
            for (frac in listOf(0.0, 0.5)) {
                val ms = jdeToMillis(moonJde(k + frac))
                if (ms in from until to) out.add(ms to (frac == 0.5))
                if (ms >= to) return out.sortedBy { it.first }
            }
            k += 1
        }
    }

    data class Special(val day: Long, val ta: String, val en: String, val itemsTa: String, val itemsEn: String)

    /** All special days whose date is within [from, to): festivals plus Amavasai / Pournami (IST date). */
    fun between(from: Long, to: Long): List<Special> {
        val list = ArrayList<Special>()
        for (f in fixed) {
            val d = dayStart(f.y, f.m, f.d)
            if (d in from until to) list.add(Special(d, f.ta, f.en, f.itemsTa, f.itemsEn))
        }
        for ((ms, full) in moonPhases(from - 86_400_000L, to)) {
            val c = Calendar.getInstance(IST).apply { timeInMillis = ms }
            val d = dayStart(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
            if (d !in from until to) continue
            if (list.any { it.day == d }) continue // a festival already covers that day
            if (full) list.add(Special(d, "பௌர்ணமி", "Pournami (full moon)", "பூ, பழம், தேங்காய், பால், கற்பூரம்", "flowers, fruit, coconut, milk, camphor"))
            else list.add(Special(d, "அமாவாசை", "Amavasai (new moon)", "காய்கறி, வாழை இலை, வாழைக்காய், எள், பச்சரிசி", "vegetables, banana leaf, raw banana, sesame, raw rice"))
        }
        return list.sortedBy { it.day }
    }
}
