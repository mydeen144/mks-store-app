package com.mks.store.domain

import com.mks.store.data.MarginType
import com.mks.store.data.UnitType
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** All price maths. Pure functions, integers only, so no rounding bugs. */
object Pricing {

    /** Base units in one rate unit: 1000 g in a kg, 1000 ml in a L, 1 piece. */
    fun divisor(unitType: String): Long = if (unitType == UnitType.PIECE) 1L else 1000L

    /** Integer division rounded half away from zero. */
    fun roundDiv(a: Long, b: Long): Long {
        require(b > 0)
        return if (a >= 0) (a + b / 2) / b else -((-a + b / 2) / b)
    }

    fun sellRate(costPaise: Long, marginType: String, marginValue: Long): Long =
        if (marginType == MarginType.PERCENT) costPaise + roundDiv(costPaise * marginValue, 10_000)
        else costPaise + marginValue

    /** Price of [qty] base units at [ratePaise] per kg / L / piece. */
    fun amountFor(ratePaise: Long, qty: Long, unitType: String): Long =
        roundDiv(ratePaise * qty, divisor(unitType))

    /**
     * How many base units to give for [amountPaise], rounded to [step] (1, 5 or 10 g).
     * Weight is rounded UP, in the customer's favour: they never get less than they paid for.
     */
    fun qtyForAmount(amountPaise: Long, ratePaise: Long, unitType: String, step: Long): Long {
        if (ratePaise <= 0 || amountPaise <= 0) return 0
        if (unitType == UnitType.PIECE) return roundDiv(amountPaise, ratePaise)
        val exact = amountPaise * divisor(unitType)
        val raw = (exact + ratePaise - 1) / ratePaise
        val s = if (step < 1) 1 else step
        return ((raw + s - 1) / s) * s
    }

    /** "2.5 kg for ₹100" -> ₹40 per kg. Rate per kg / L / piece from a lot. */
    fun rateFromLot(totalPaise: Long, qty: Long, unitType: String): Long =
        if (qty <= 0) 0 else roundDiv(totalPaise * divisor(unitType), qty)

    /** Round bill total to [step] paise (1 = none, 50 = 50 paise, 100 = ₹1). */
    fun roundBill(subtotal: Long, step: Long): Long =
        if (step <= 1) subtotal else roundDiv(subtotal, step) * step
}

object Fmt {

    fun groupIndian(n: Long): String {
        val s = n.toString()
        if (s.length <= 3) return s
        val last3 = s.takeLast(3)
        var rest = s.dropLast(3)
        val parts = ArrayList<String>()
        while (rest.length > 2) {
            parts.add(0, rest.takeLast(2))
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return parts.joinToString(",") + "," + last3
    }

    /** 13250 -> "₹132.50", 13200 -> "₹132" */
    fun rupees(paise: Long): String {
        val neg = paise < 0
        val a = abs(paise)
        val r = a / 100
        val p = a % 100
        val body = groupIndian(r) + if (p == 0L) "" else "." + p.toString().padStart(2, '0')
        return (if (neg) "−₹" else "₹") + body
    }

    private fun trimDecimal(v: Long, div: Long): String {
        val whole = v / div
        val frac = v % div
        if (frac == 0L) return whole.toString()
        val digits = div.toString().length - 1
        return (whole.toString() + "." + frac.toString().padStart(digits, '0')).trimEnd('0').trimEnd('.')
    }

    /** Show units in Tamil words (கிராம், கிலோ …). Set from the app language. */
    @Volatile var tamil: Boolean = false

    fun qty(qty: Long, unitType: String): String {
        val neg = qty < 0
        val q = abs(qty)
        val s = if (tamil) when (unitType) {
            UnitType.WEIGHT -> if (q >= 1000) trimDecimal(q, 1000) + " கிலோ" else "$q கிராம்"
            UnitType.VOLUME -> if (q >= 1000) trimDecimal(q, 1000) + " லிட்டர்" else "$q மி.லி"
            else -> "$q எண்"
        } else when (unitType) {
            UnitType.WEIGHT -> if (q >= 1000) trimDecimal(q, 1000) + " kg" else "$q g"
            UnitType.VOLUME -> if (q >= 1000) trimDecimal(q, 1000) + " L" else "$q ml"
            else -> "$q"
        }
        return if (neg) "−$s" else s
    }

    fun rateUnit(unitType: String): String = if (tamil) when (unitType) {
        UnitType.WEIGHT -> "/கிலோ"
        UnitType.VOLUME -> "/லிட்டர்"
        else -> "/எண்"
    } else when (unitType) {
        UnitType.WEIGHT -> "/kg"
        UnitType.VOLUME -> "/L"
        else -> "/pc"
    }

    /** Costly loose items (spices, tea) read better per 100 g. */
    fun rateLabel(ratePaise: Long, unitType: String, category: String): String =
        if (unitType == UnitType.WEIGHT && (category == Catalog.SPICE || category == Catalog.TEA) && ratePaise >= 20_000)
            rupees(ratePaise / 10) + (if (tamil) "/100 கிராம்" else "/100 g")
        else rupees(ratePaise) + rateUnit(unitType)

    /** Value for an input box: paise -> "132.5" */
    fun moneyInput(paise: Long): String {
        if (paise == 0L) return ""
        return BigDecimal.valueOf(paise).movePointLeft(2).stripTrailingZeros().toPlainString()
    }

    /** 13250 -> "132.50" (for UPI links) */
    fun plainRupees(paise: Long): String = (paise / 100).toString() + "." + (paise % 100).toString().padStart(2, '0')

    fun time(ms: Long): String = SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(ms))
    fun date(ms: Long): String = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(ms))
    fun dateTime(ms: Long): String = SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).format(Date(ms))
}

object Parse {
    /** "132.5" -> 13250 paise. Null when empty or invalid or negative. */
    fun money(text: String): Long? {
        val t = text.trim().replace(",", "").removePrefix("₹").trim()
        if (t.isEmpty()) return null
        return try {
            val v = BigDecimal(t).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
            if (v < 0) null else v
        } catch (e: Exception) {
            null
        }
    }

    /** "1.25" with factor 1000 -> 1250. Null when invalid or negative. */
    fun decimal(text: String, factor: Long): Long? {
        val t = text.trim().replace(",", "")
        if (t.isEmpty()) return null
        return try {
            val v = BigDecimal(t).multiply(BigDecimal.valueOf(factor)).setScale(0, RoundingMode.HALF_UP).longValueExact()
            if (v < 0) null else v
        } catch (e: Exception) {
            null
        }
    }

    /** "2.5" -> 250 basis points */
    fun percentBp(text: String): Long? = decimal(text, 100)
}

object Days {
    fun startOfDay(ms: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun addDays(ms: Long, days: Int): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        c.add(Calendar.DAY_OF_YEAR, days)
        return c.timeInMillis
    }

    /** [start, end) of today */
    fun today(): Pair<Long, Long> {
        val s = startOfDay(System.currentTimeMillis())
        return s to addDays(s, 1)
    }

    /** last 7 days including today */
    fun week(): Pair<Long, Long> {
        val s = startOfDay(System.currentTimeMillis())
        return addDays(s, -6) to addDays(s, 1)
    }

    fun month(): Pair<Long, Long> {
        val c = Calendar.getInstance()
        c.timeInMillis = startOfDay(System.currentTimeMillis())
        c.set(Calendar.DAY_OF_MONTH, 1)
        val s = c.timeInMillis
        c.add(Calendar.MONTH, 1)
        return s to c.timeInMillis
    }
}
