package com.mks.store

import com.mks.store.data.MarginType
import com.mks.store.data.Product
import com.mks.store.data.UnitType
import com.mks.store.domain.ItemCode
import com.mks.store.domain.Catalog
import com.mks.store.domain.Fmt
import com.mks.store.domain.Parse
import com.mks.store.domain.Pricing
import com.mks.store.domain.VoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LogicTest {

    private val dal = Product(id = 1, nameTa = "கடலைப்பருப்பு", nameEn = "Chana dal", aliases = "kadalai paruppu,கடலை பருப்பு", unitType = UnitType.WEIGHT, costPaise = 12000, marginType = MarginType.PERCENT, marginValue = 1000)
    private val toor = Product(id = 2, nameTa = "துவரம்பருப்பு", nameEn = "Toor dal", aliases = "thuvaram paruppu", unitType = UnitType.WEIGHT, costPaise = 14000, marginType = MarginType.PERCENT, marginValue = 1000)
    private val sugar = Product(id = 3, nameTa = "சர்க்கரை", nameEn = "Sugar", unitType = UnitType.WEIGHT, costPaise = 4200, marginType = MarginType.FIXED, marginValue = 300)
    private val soap = Product(id = 4, nameTa = "சோப்", nameEn = "Soap", unitType = UnitType.PIECE, costPaise = 3300, marginType = MarginType.FIXED, marginValue = 200)
    private val oil = Product(id = 5, nameTa = "கடலை எண்ணெய்", nameEn = "Groundnut oil", unitType = UnitType.VOLUME, costPaise = 17800, marginType = MarginType.PERCENT, marginValue = 700)
    private val all = listOf(dal, toor, sugar, soap, oil)

    @Test fun sellRates() {
        assertEquals(13200L, Pricing.sellRate(12000, MarginType.PERCENT, 1000)) // 120 + 10%
        assertEquals(4500L, Pricing.sellRate(4200, MarginType.FIXED, 300))      // 42 + ₹3
        assertEquals(12300L, Pricing.sellRate(12000, MarginType.PERCENT, 250))  // 120 + 2.5%
        assertEquals(10L * 100 + 1L, Pricing.sellRate(1001, MarginType.PERCENT, 0))
    }

    @Test fun amounts() {
        assertEquals(3300L, Pricing.amountFor(13200, 250, UnitType.WEIGHT))   // ¼ kg of ₹132 = ₹33
        assertEquals(660L, Pricing.amountFor(13200, 50, UnitType.WEIGHT))     // 50 g = ₹6.60
        assertEquals(7000L, Pricing.amountFor(3500, 2, UnitType.PIECE))
    }

    @Test fun amountToGrams() {
        assertEquals(76L, Pricing.qtyForAmount(1000, 13200, UnitType.WEIGHT, 1))  // ₹10 of ₹132/kg = 75.76 g
        assertEquals(80L, Pricing.qtyForAmount(1000, 13200, UnitType.WEIGHT, 5))  // rounded up: customer never gets less
        assertEquals(80L, Pricing.qtyForAmount(1000, 13200, UnitType.WEIGHT, 10))
        assertEquals(0L, Pricing.qtyForAmount(1000, 0, UnitType.WEIGHT, 5))
    }

    @Test fun rounding() {
        assertEquals(10000L, Pricing.roundBill(9960, 100))
        assertEquals(9900L, Pricing.roundBill(9940, 100))
        assertEquals(9950L, Pricing.roundBill(9940, 50))
        assertEquals(9941L, Pricing.roundBill(9941, 1))
        assertEquals(-2L, Pricing.roundDiv(-5, 3))
    }

    @Test fun formatting() {
        assertEquals("₹132", Fmt.rupees(13200))
        assertEquals("₹6.60", Fmt.rupees(660))
        assertEquals("₹1,23,456.05", Fmt.rupees(12345605))
        assertEquals("250 g", Fmt.qty(250, UnitType.WEIGHT))
        assertEquals("1.25 kg", Fmt.qty(1250, UnitType.WEIGHT))
        assertEquals("2 L", Fmt.qty(2000, UnitType.VOLUME))
        assertEquals("132.5", Fmt.moneyInput(13250))
    }

    @Test fun parsing() {
        assertEquals(13250L, Parse.money("132.5"))
        assertEquals(1000L, Parse.money("₹10"))
        assertNull(Parse.money("abc"))
        assertNull(Parse.money("-5"))
        assertEquals(1250L, Parse.decimal("1.25", 1000))
        assertEquals(250L, Parse.percentBp("2.5"))
    }

    @Test fun voiceTamilQuarterKilo() {
        val r = VoiceParser.parse("கடலைப்பருப்பு கால் கிலோ", all)
        assertEquals(dal, r.product)
        assertEquals(VoiceParser.Kind.QTY, r.kind)
        assertEquals(250L, r.qty)
    }

    @Test fun voiceGrams() {
        val r = VoiceParser.parse("kadalai paruppu 250 grams", all)
        assertEquals(dal, r.product)
        assertEquals(250L, r.qty)
        val r2 = VoiceParser.parse("250g சர்க்கரை", all)
        assertEquals(sugar, r2.product)
        assertEquals(250L, r2.qty)
    }

    @Test fun voiceAmountTamil() {
        val r = VoiceParser.parse("பத்து ரூபாய்க்கு கடலைப்பருப்பு", all)
        assertEquals(dal, r.product)
        assertEquals(VoiceParser.Kind.AMOUNT, r.kind)
        assertEquals(1000L, r.amount)
        val r2 = VoiceParser.parse("10 ரூபாய்க்கு துவரம்பருப்பு", all)
        assertEquals(toor, r2.product)
        assertEquals(1000L, r2.amount)
    }

    @Test fun voiceAmountEnglish() {
        val r = VoiceParser.parse("20 rs sugar", all)
        assertEquals(sugar, r.product)
        assertEquals(2000L, r.amount)
        val r2 = VoiceParser.parse("₹50 chana dal", all)
        assertEquals(dal, r2.product)
        assertEquals(5000L, r2.amount)
        val r3 = VoiceParser.parse("rs 30 toor dal", all)
        assertEquals(toor, r3.product)
        assertEquals(3000L, r3.amount)
    }

    @Test fun voiceFractions() {
        assertEquals(500L, VoiceParser.parse("சர்க்கரை அரை கிலோ", all).qty)
        assertEquals(500L, VoiceParser.parse("சர்க்கரை அரை", all).qty)
        assertEquals(1500L, VoiceParser.parse("ஒன்றரை கிலோ சர்க்கரை", all).qty)
        assertEquals(250L, VoiceParser.parse("1/4 kg sugar", all).qty)
        assertEquals(750L, VoiceParser.parse("முக்கால் கிலோ துவரம்பருப்பு", all).qty)
        assertEquals(1000L, VoiceParser.parse("ஒரு கிலோ சர்க்கரை", all).qty)
    }

    @Test fun voicePiecesAndLitres() {
        val r = VoiceParser.parse("சோப் 2", all)
        assertEquals(soap, r.product)
        assertEquals(2L, r.qty)
        val r2 = VoiceParser.parse("கடலை எண்ணெய் அரை லிட்டர்", all)
        assertEquals(oil, r2.product)
        assertEquals(500L, r2.qty)
    }

    @Test fun voiceAmbiguous() {
        val r = VoiceParser.parse("பருப்பு 100", all)
        assertEquals(VoiceParser.Kind.AMBIGUOUS, r.kind)
    }

    @Test fun voiceTamilCompoundNumber() {
        val r = VoiceParser.parse("இருநூறு ஐம்பது கிராம் சர்க்கரை", all)
        assertEquals(250L, r.qty)
        val r2 = VoiceParser.parse("இருபது ரூபாய்க்கு சர்க்கரை", all)
        assertEquals(2000L, r2.amount)
    }

    @Test fun voiceSplit() {
        val parts = VoiceParser.splitItems("அரை கிலோ சர்க்கரை, 10 ரூபா கடலைப்பருப்பு")
        assertEquals(2, parts.size)
    }

    private val brinjal = Product(id = 6, nameTa = "கத்திரிக்காய்", nameEn = "Brinjal", aliases = "kathirikai", unitType = UnitType.WEIGHT, costPaise = 0, marginType = MarginType.PERCENT, marginValue = 2000)

    @Test fun lotRate() {
        assertEquals(4000L, Pricing.rateFromLot(10000, 2500, UnitType.WEIGHT))   // 2.5 kg ₹100 -> ₹40/kg
        assertEquals(3300L, Pricing.rateFromLot(39600, 12, UnitType.PIECE))      // 12 soaps ₹396 -> ₹33 each
        assertEquals(0L, Pricing.rateFromLot(10000, 0, UnitType.WEIGHT))
        // ₹40 + 20% = ₹48/kg, ₹10 -> 208 g -> 210 g with 5 g step
        val sell = Pricing.sellRate(4000, MarginType.PERCENT, 2000)
        assertEquals(4800L, sell)
        assertEquals(210L, Pricing.qtyForAmount(1000, sell, UnitType.WEIGHT, 5))
    }

    @Test fun voiceLot() {
        val list = all + brinjal
        val r = VoiceParser.parse("கத்திரிக்காய் 2.5 கிலோ 100 ரூபா", list)
        assertEquals(brinjal, r.product)
        assertEquals(VoiceParser.Kind.LOT, r.kind)
        assertEquals(2500L, r.qty)
        assertEquals(10000L, r.amount)
        val r2 = VoiceParser.parse("100 rupees 2.5 kg brinjal", list)
        assertEquals(VoiceParser.Kind.LOT, r2.kind)
        assertEquals(2500L, r2.qty)
        assertEquals(10000L, r2.amount)
        val r3 = VoiceParser.parse("கால் கிலோ 10 ரூபாய் சர்க்கரை", list)
        assertEquals(VoiceParser.Kind.LOT, r3.kind)
        assertEquals(250L, r3.qty)
        val r4 = VoiceParser.parse("சோப் 12 396 ரூபா", list)
        assertEquals(VoiceParser.Kind.LOT, r4.kind)
        assertEquals(12L, r4.qty)
    }

    @Test fun voiceNewItem() {
        val r = VoiceParser.parse("கத்திரிக்காய் 2.5 கிலோ 100 ரூபா", all)
        assertNull(r.product)
        assertEquals(VoiceParser.Kind.LOT, r.kind)
        assertEquals("கத்திரிக்காய்", r.name)
        assertEquals(UnitType.WEIGHT, r.heardUnit)
        assertEquals(2500L, r.qty)
    }

    @Test fun voiceItemDetails() {
        val a = VoiceParser.parseItem("கத்திரிக்காய் 2.5 கிலோ 100 ரூபா லாபம் 20 சதவீதம்")
        assertEquals("கத்திரிக்காய்", a.name)
        assertEquals(UnitType.WEIGHT, a.unitType)
        assertEquals(4000L, a.costPerUnit)
        assertEquals(2000L, a.marginBp)
        val b = VoiceParser.parseItem("தக்காளி கிலோ 30 ரூபா லாபம் 5 ரூபா")
        assertEquals("தக்காளி", b.name)
        assertEquals(3000L, b.costPerUnit)
        assertEquals(500L, b.marginFixed)
        assertNull(b.marginBp)
        val c = VoiceParser.parseItem("sugar 1 kg 42 rupees 10%")
        assertEquals("சர்க்கரை", c.name)
        assertEquals("Sugar", c.nameEn)
        assertEquals(4200L, c.costPerUnit)
        assertEquals(1000L, c.marginBp)
        val d = VoiceParser.parseItem("கடலை எண்ணெய் 1 லிட்டர் 178 ரூபா லாபம் 7")
        assertEquals(UnitType.VOLUME, d.unitType)
        assertEquals(17800L, d.costPerUnit)
        assertEquals(700L, d.marginBp)
        val e = VoiceParser.parseItem("பிஸ்கட்")
        assertEquals("பிஸ்கட்", e.name)
        assertNull(e.costPerUnit)
    }

    @Test fun voiceSellingPrice() {
        val a = VoiceParser.parseItem("கத்திரிக்காய் 2.5 கிலோ 100 ரூபா விக்கிற விலை 120 ரூபா")
        assertEquals("கத்திரிக்காய்", a.name)
        assertEquals(4000L, a.costPerUnit)
        assertEquals(4800L, a.sellPerUnit)
        val b = VoiceParser.parseItem("brinjal 2.5 kg 100 rupees selling price 120")
        assertEquals(4000L, b.costPerUnit)
        assertEquals(4800L, b.sellPerUnit)
        val c = VoiceParser.parseItem("தக்காளி கிலோ 30 ரூபா விற்பனை 40 ரூபா")
        assertEquals(3000L, c.costPerUnit)
        assertEquals(4000L, c.sellPerUnit)
        val h = VoiceParser.understand("கத்திரிக்காய் 2.5 கிலோ 100 ரூபா விக்கிற விலை 120", all + brinjal)
        assertEquals(brinjal, h.product)
        assertEquals(10000L, h.cost)
        assertEquals(12000L, h.sell)
    }

    /** The owner's real sentence and many other ways of saying the same thing. */
    @Test fun voiceSpokenStyles() {
        val sentences = listOf(
            "கத்திரிக்காய் நம்ம வந்து வைக்கணும் இரண்டரைக் கிலோ 250 ரூபாய் நம்ம வந்து 300 ரூபாய்க்கு விற்கணும்",
            "கத்திரிக்காய் இரண்டரை கிலோ 250 ரூபாய் 300 ரூபாய்க்கு விக்கணும்",
            "இரண்டரை கிலோ கத்திரிக்காய் 250 ரூபாய்க்கு வாங்கினேன் 300 ரூபாய்க்கு விக்கணும்",
            "கத்திரிக்காய் 2.5 கிலோ 250 ரூபா அத 300 ரூபாக்கு விக்கணும்",
            "அப்போ கத்திரிக்காய் வந்து இரண்டரை கிலோ 250 ரூபாய் சரியா விக்கிற விலை 300",
            "kathirikai 2.5 kg 250 rupees sell 300",
            "கத்திரிக்காய் 2.5 கிலோ 250 ரூபாய் 300 ரூபாய்",
            "300 ரூபாய்க்கு விக்கணும் கத்திரிக்காய் இரண்டரை கிலோ 250 ரூபாய்க்கு வாங்கினது"
        )
        for (t in sentences) {
            val a = VoiceParser.parseItem(t)
            assertEquals("name: $t", "கத்திரிக்காய்", a.name)
            assertEquals("unit: $t", UnitType.WEIGHT, a.unitType)
            assertEquals("cost: $t", 10000L, a.costPerUnit)
            assertEquals("sell: $t", 12000L, a.sellPerUnit)
        }
    }

    @Test fun voiceOnlyCostThenAskSell() {
        val a = VoiceParser.parseItem("நம்ம கத்திரிக்காய் இரண்டரைக் கிலோ 250 ரூபாய்")
        assertEquals("கத்திரிக்காய்", a.name)
        assertEquals(10000L, a.costPerUnit)
        assertNull(a.sellPerUnit)
        assertEquals(2500L, a.qty)
        // follow-up answer "300" for the same 2.5 kg -> ₹120 per kg
        assertEquals(12000L to 2500L, VoiceParser.priceAnswer("300", 2500, UnitType.WEIGHT))
        assertEquals(12000L to 2500L, VoiceParser.priceAnswer("முன்னூறு ரூபாய்", 2500, UnitType.WEIGHT))
        assertEquals(12000L to 1000L, VoiceParser.priceAnswer("கிலோ 120 ரூபாய்", 2500, UnitType.WEIGHT))
    }

    @Test fun voicePerUnitPrices() {
        fun chk(t: String, name: String, cost: Long?, sell: Long?) {
            val a = VoiceParser.parseItem(t)
            assertEquals("name: $t", name, a.name)
            assertEquals("cost: $t", cost, a.costPerUnit)
            assertEquals("sell: $t", sell, a.sellPerUnit)
        }
        chk("தக்காளி வந்து அஞ்சு கிலோ 150 ரூபாய் கிலோ 40 ரூபாய்க்கு விக்கணும்", "தக்காளி", 3000L, 4000L)
        chk("உருளைக்கிழங்கு மூட்டை 25 கிலோ 750 ரூபாய் 35 ரூபாய்க்கு கிலோ விக்கணும்", "உருளைக்கிழங்கு", 3000L, 3500L)
        chk("முட்டை 30 210 ரூபாய் ஒன்னு 8 ரூபாய்", "முட்டை", 700L, 800L)
        chk("sugar 50 kg bag 2100 rupees sell 46 per kg", "சர்க்கரை", 4200L, 4600L)
        chk("சின்ன வெங்காயம் அரை கிலோ 40", "சின்ன வெங்காயம்", 8000L, null)
        chk("கடலை எண்ணெய் ஒரு லிட்டர் 180 ரூபாய் 200 ரூபாய்க்கு விற்கணும்", "கடலை எண்ணெய்", 18000L, 20000L)
        chk("அப்போ வந்து பீன்ஸ் ஒன்றரை கிலோ நூத்தி இருபது ரூபாய்", "பீன்ஸ்", 8000L, null)
        chk("வெங்காயம் பத்து கிலோ முன்னூத்தம்பது ரூபாய்", "வெங்காயம்", 3500L, null)
    }

    @Test fun voiceNewItemNotInDictionary() {
        val a = VoiceParser.parseItem("நம்ம வந்து ஹார்லிக்ஸ் 2 பாக்கெட் 500 ரூபாய்")
        assertEquals("ஹார்லிக்ஸ்", a.name)
        assertEquals(UnitType.PIECE, a.unitType)
        assertEquals(25000L, a.costPerUnit)
    }

    @Test fun billingStyles() {
        val list = all + brinjal
        val r = VoiceParser.parse("அக்கா ஒரு அரைக் கிலோ சர்க்கரை குடுங்க", list)
        assertEquals(sugar, r.product)
        assertEquals(500L, r.qty)
        val r2 = VoiceParser.parse("பத்து ரூபாய்க்கு துவரம் பருப்பு போடுங்க", list)
        assertEquals(toor, r2.product)
        assertEquals(1000L, r2.amount)
        val r3 = VoiceParser.parse("ரெண்டு சோப்பு", list)
        assertEquals(soap, r3.product)
        assertEquals(2L, r3.qty)
        val r4 = VoiceParser.parse("கால்க் கிலோ கத்திரிக்காய்", list)
        assertEquals(brinjal, r4.product)
        assertEquals(250L, r4.qty)
    }

    @Test fun updateReleaseParsing() {
        val json = """{"tag_name": "build-12", "assets": [{"name": "MKS-Store.apk",
            "browser_download_url": "https://github.com/mydeen144/mks-store-app/releases/download/build-12/MKS-Store.apk"}]}"""
        val u = com.mks.store.security.Updater.parseRelease(json)
        assertEquals(12L, u?.build)
        assertEquals("https://github.com/mydeen144/mks-store-app/releases/download/build-12/MKS-Store.apk", u?.apkUrl)
        assertNull(com.mks.store.security.Updater.parseRelease("{\"tag_name\": \"v1\"}"))
    }

    private val shop by lazy { com.mks.store.domain.Catalog.products().mapIndexed { i, p -> p.copy(id = i + 1L) } }
    private fun item(ta: String) = shop.first { it.nameTa == ta }

    @Test fun catalogIsSane() {
        val names = shop.map { it.nameTa }
        assertEquals(names.size, names.toSet().size)
        assertEquals(true, shop.size >= 150)
        assertEquals(2500L, item("ஆவின் பால் ₹25").costPaise)
        assertEquals(1000L, item("தயிர் ₹10").costPaise)
        assertEquals(0L, item("கத்திரிக்காய்").costPaise)
    }

    @Test fun milkPacketPickedByPrice() {
        val r = VoiceParser.parse("ஆவின் 25 ரெண்டு", shop)
        assertEquals("ஆவின் பால் ₹25", r.product?.nameTa)
        assertEquals(VoiceParser.Kind.QTY, r.kind)
        assertEquals(2L, r.qty)
        val r2 = VoiceParser.parse("ஆரோக்யா பால் 43", shop)
        assertEquals("ஆரோக்யா பால் ₹43", r2.product?.nameTa)
        assertEquals(1L, r2.qty)
        val r3 = VoiceParser.parse("ஆவின் பால் 23 ரூபாய் மூணு பாக்கெட்", shop)
        assertEquals("ஆவின் பால் ₹23", r3.product?.nameTa)
        assertEquals(3L, r3.qty)
        val r4 = VoiceParser.parse("பால் 10 ரெண்டு", shop)
        assertEquals("பால் ₹10", r4.product?.nameTa)
        assertEquals(2L, r4.qty)
    }

    @Test fun ownerSentenceWithCatalog() {
        val h = VoiceParser.understand("கத்தரிக்காய் 2 1/2 kg 250 ரூபாய் நாம் விக்க வேண்டியது 300 ரூபா", shop)
        assertEquals("கத்திரிக்காய்", h.product?.nameTa)
        assertEquals(2500L, h.qty)
        assertEquals(10000L, h.costPerUnit)
        assertEquals(12000L, h.sellPerUnit)
        val r = VoiceParser.parse("அரைக் கிலோ தக்காளி", shop)
        assertEquals("தக்காளி", r.product?.nameTa)
        assertEquals(500L, r.qty)
        val r2 = VoiceParser.parse("தயிர் பாக்கெட் ஒன்னு", shop)
        assertEquals("தயிர் ₹10", r2.product?.nameTa)
        assertEquals(1L, r2.qty)
    }

    /** How the owner's sister actually says a supplier bill line. */
    @Test fun sisterSpeaksNaturally() {
        val sentences = listOf(
            "நான் கத்திரிக்காய் 2,5 கிலோ 250 ரூபா விற்க வேண்டியது 300 ரூபாய்க்கு விற்கணும்",
            "நான் கத்திரிக்காய் 2.5 கிலோ 250 ரூபா விற்க வேண்டியது 300 ரூபாய்க்கு விற்கணும்",
            "கத்திரிக்காய் 2,5 கிலோ 250 ரூபாய் 300 ரூபாய்க்கு விக்கணும்",
            "கத்திரிக்காய் இரண்டரை கிலோ 250 300",
            "கத்திரிக்காய் இரண்டரை கிலோ 250 ரூபா விற்க வேண்டிய விலை 300",
            "கத்தரிக்காய் 2 1/2 kg 250 ரூபாய் நாம் விக்க வேண்டியது 300 ரூபா",
            "கத்திரிக்காய் ரெண்டரை கிலோ 250 ரூபாய்க்கு வாங்கிருக்கேன் 300 ரூபாய்க்கு விக்கணும்",
            "கத்திரிக்காய் இரண்டரை கிலோ இருநூத்தம்பது ரூபாய் முன்னூறு ரூபாய்க்கு விற்கணும்"
        )
        for (t in sentences) {
            val a = VoiceParser.parseItem(t)
            assertEquals("name: $t", "கத்திரிக்காய்", a.name)
            assertEquals("qty: $t", 2500L, a.qty)
            assertEquals("cost: $t", 10000L, a.costPerUnit)
            assertEquals("sell: $t", 12000L, a.sellPerUnit)
        }
        // thousands still work: "1,250 ரூபாய்"
        val b = VoiceParser.parseItem("அரிசி 25 கிலோ 1,250 ரூபாய் 1,500 ரூபாய்க்கு விக்கணும்")
        assertEquals(5000L, b.costPerUnit)
        assertEquals(6000L, b.sellPerUnit)
    }

    @Test fun matchTypos() {
        assertEquals(dal, VoiceParser.match("kadala paruppu", all))
        assertEquals(sugar, VoiceParser.match("sugar", all))
        assertNull(VoiceParser.match("xyz", all))
    }

    @Test fun spokenPriceList() {
        val prods = com.mks.store.domain.Catalog.products().mapIndexed { i, p -> p.copy(id = i + 1L) }
        fun byName(n: String) = prods.first { it.nameTa == n }
        val a = VoiceParser.priceList("தக்காளி 5 கிலோ 150 200-க்கு விக்கணும் வெங்காயம் 10 கிலோ 400 கத்திரிக்காய் 2 கிலோ 100", prods)
        assertEquals(3, a.size)
        assertEquals(byName("தக்காளி"), a[0].product)
        assertEquals(3000L, a[0].costPerUnit)
        assertEquals(4000L, a[0].sellPerUnit)
        assertEquals(15000L, a[0].costTotal)
        assertEquals(byName("பெரிய வெங்காயம்"), a[1].product)
        assertEquals(4000L, a[1].costPerUnit)
        assertEquals(5000L, a[2].costPerUnit)
        val b = VoiceParser.priceList("தக்காளி 30 வெங்காயம் 40 சின்ன வெங்காயம் 60", prods)
        assertEquals(listOf(3000L, 4000L, 6000L), b.map { it.costPerUnit })
        assertEquals(byName("சின்ன வெங்காயம்"), b[2].product)
        val c = VoiceParser.priceList("தக்காளி 5 கிலோ 150, 200-க்கு விக்கணும், வெங்காயம் 10 கிலோ 400, கத்திரி 50", prods)
        assertEquals(3, c.size)
        assertEquals(4000L, c[0].sellPerUnit)
        assertEquals(5000L, c[2].costPerUnit)
        val d = VoiceParser.priceList("நான் கத்திரிக்காய் 2,5 கிலோ 250 ரூபா விற்க வேண்டியது 300 ரூபாய்க்கு விற்கணும் உருளைக்கிழங்கு கிலோ 35", prods)
        assertEquals(2, d.size)
        assertEquals(10000L, d[0].costPerUnit)
        assertEquals(12000L, d[0].sellPerUnit)
        assertEquals(3500L, d[1].costPerUnit)
    }

    @Test fun creditAgeOldestFirst() {
        val day = 86_400_000L
        val t0 = 1_700_000_000_000L
        // 100 on day 0, 50 on day 10, paid 100 on day 12 -> the day-10 due is left
        val m = listOf(com.mks.store.domain.Aging.Move(t0, 10000), com.mks.store.domain.Aging.Move(t0 + 10 * day, 5000), com.mks.store.domain.Aging.Move(t0 + 12 * day, -10000))
        assertEquals(t0 + 10 * day, com.mks.store.domain.Aging.oldestUnpaidAt(m))
        // paid part of the first one -> the first one is still the oldest
        assertEquals(t0, com.mks.store.domain.Aging.oldestUnpaidAt(listOf(com.mks.store.domain.Aging.Move(t0, 10000), com.mks.store.domain.Aging.Move(t0 + day, -4000))))
        // all paid
        assertNull(com.mks.store.domain.Aging.oldestUnpaidAt(listOf(com.mks.store.domain.Aging.Move(t0, 10000), com.mks.store.domain.Aging.Move(t0 + day, -10000))))
        // advance used up by a later due
        assertNull(com.mks.store.domain.Aging.oldestUnpaidAt(listOf(com.mks.store.domain.Aging.Move(t0, -5000), com.mks.store.domain.Aging.Move(t0 + day, 5000))))
        assertEquals(t0 + 2 * day, com.mks.store.domain.Aging.oldestUnpaidAt(listOf(com.mks.store.domain.Aging.Move(t0, -5000), com.mks.store.domain.Aging.Move(t0 + day, 5000), com.mks.store.domain.Aging.Move(t0 + 2 * day, 3000))))
        assertEquals(0, com.mks.store.domain.Aging.bucket(6)); assertEquals(1, com.mks.store.domain.Aging.bucket(7)); assertEquals(2, com.mks.store.domain.Aging.bucket(15)); assertEquals(3, com.mks.store.domain.Aging.bucket(30))
    }

    @Test fun upiLink() {
        val u = com.mks.store.domain.Upi.link("akka@okaxis", "MKS Store", 12350, "Bill 5")
        assertEquals("upi://pay?pa=akka%40okaxis&pn=MKS%20Store&am=123.50&cu=INR&tn=Bill%205", u)
        assertEquals(true, com.mks.store.domain.Upi.valid("9876543210@ybl"))
        assertEquals(false, com.mks.store.domain.Upi.valid("akka"))
    }

    @Test fun tamilInEnglishLetters() {
        val prods = com.mks.store.domain.Catalog.products().mapIndexed { i, p -> p.copy(id = i + 1L) }
        val a = VoiceParser.priceList("kathirika rendara kilo irunoothambathu rooba munnooru rooba vikkanum", prods)
        assertEquals(1, a.size)
        assertEquals(2500L, a[0].qty)
        assertEquals(10000L, a[0].costPerUnit)
        assertEquals(12000L, a[0].sellPerUnit)
    }

    @Test fun profitAndDrawerCash() {
        val A = com.mks.store.domain.Accounts
        assertEquals(60000L - 500 - 2000 - 1500 - 10000 + 50, A.profit(60000, 50, 500, 2000, 1500, 10000))
        // opening 1000, bills 5000 of which UPI 2000, collected 500, paid supplier 1200 + 300, expenses 400
        assertEquals(100000L + 300000 + 50000 - 120000 - 30000 - 40000, A.expectedCash(100000, 500000, 200000, 50000, 120000, 30000, 40000))
    }

    @Test fun moonAndFestivals() {
        val F = com.mks.store.domain.Festivals
        val days = F.between(F.dayStart(2026, 11, 1), F.dayStart(2027, 9, 1)).associate { it.day to it.en }
        assertEquals("Pournami (full moon)", days[F.dayStart(2026, 11, 24)]) // Karthigai Deepam 2026 full moon
        assertEquals("Thai Amavasai", days[F.dayStart(2027, 2, 6)])
        assertEquals("Aadi Amavasai", days[F.dayStart(2027, 8, 2)])
        assertEquals("Pongal", days[F.dayStart(2027, 1, 15)])
    }

    @Test fun fairPrice() {
        val pe = com.mks.store.domain.PriceEngine
        // Document example: rice ₹90, 5% margin, no loss → ₹94.74 exactly, rounds to ₹95
        assertEquals(9474L, pe.priceFor(9000, 500))
        // Coconut ₹30, 1 in 10 bad → real cost ₹33.34 (rounded up), 10% margin → ₹37
        val rc = pe.realCost(3000, 1000)
        assertEquals(3334L, rc)
        assertEquals(3700L, pe.roundPrice(pe.priceFor(rc, 1000), rc))
        // Dal ₹110/kg, 2% loss, 7% margin → ₹121/kg
        val dal = pe.realCost(11000, 200)
        assertEquals(12100L, pe.roundPrice(pe.priceFor(dal, 700), dal))
        // never above MRP, never below real cost
        assertEquals(10000L, pe.roundPrice(10600, 9000, mrp = 10000))
        assertEquals(9100L, pe.roundPrice(9010, 9050))
        // margin vs markup: ₹100 sold, ₹90 cost → margin 10%, markup 11.11%
        assertEquals(1000, pe.marginBp(10000, 9000))
        assertEquals(1111, pe.markupBp(10000, 9000))
        val rule = com.mks.store.domain.PriceEngine.Rule("x", 0, 300, 500, 700)
        val sg = pe.suggest(10000, 0, rule)
        assertEquals(listOf(10300L, 10500L, 10800L), sg.map { it.price })
        assertEquals(listOf(com.mks.store.domain.PriceEngine.Flag.OVER_MRP), pe.check(12000, 10000, 0, rule, 11500).take(1))
        assertEquals(listOf(com.mks.store.domain.PriceEngine.Flag.LOSS), pe.check(9900, 10000, 0, rule, 0))
        assertEquals(listOf(com.mks.store.domain.PriceEngine.Flag.HIGH), pe.check(12000, 10000, 0, rule, 0))
        assertEquals(emptyList<Any>(), pe.check(10500, 10000, 0, rule, 0))
        // loss learned: 10 kg sold, 1 kg spoiled → 9.09%; too little data → none; capped at 25%
        assertEquals(909, pe.learnedLossBp(10_000, 1_000, 0, 5_000))
        assertEquals(null, pe.learnedLossBp(1_000, 100, 0, 5_000))
        assertEquals(2500, pe.learnedLossBp(5_000, 5_000, 0, 5_000))
    }

    @Test fun profitAndLossExample() {
        // opening stock 10,000 + purchases 5,000 − closing 4,000 = COGS 11,000; sales 15,000 → gross 4,000; expenses 1,000 → net 3,000
        val cogs = 1_000_000L + 500_000L - 400_000L
        val gross = 1_500_000L - cogs
        assertEquals(400_000L, gross)
        assertEquals(300_000L, com.mks.store.domain.Accounts.profit(gross, 0, 0, 0, 0, 100_000L))
    }

    @Test fun landedCost() {
        // ₹600 + ₹400 of goods, ₹40 transport, ₹10 discount → ₹30 shared 60:40
        assertEquals(listOf(61800L, 41200L), com.mks.store.domain.Landed.share(listOf(60000L, 40000L), 4000L - 1000L))
        val r = com.mks.store.domain.Landed.share(listOf(100L, 100L, 100L), 100L)
        assertEquals(400L, r.sum())
        assertEquals(listOf(100L, 200L), com.mks.store.domain.Landed.share(listOf(100L, 200L), 0L))
    }

    @Test fun drawerWithVaravu() {
        // ₹70 bill, ₹100 given, ₹30 kept as வரவு: bill money 70 + வரவு 30 = drawer +100
        assertEquals(10000L, com.mks.store.domain.Accounts.expectedCash(0, 7000, 0, 0, 0, 0, 0, 3000))
        // later ₹30 given back
        assertEquals(7000L, com.mks.store.domain.Accounts.expectedCash(0, 7000, 0, 0, 0, 0, 0, 3000 - 3000))
    }

    @Test fun itemCodes() {
        val veg = Catalog.VEG
        val a = Product(id = 10, nameTa = "தக்காளி", nameEn = "Tomato", unitType = UnitType.WEIGHT, costPaise = 0, marginType = MarginType.PERCENT, marginValue = 0, category = veg)
        val b = a.copy(id = 11, nameTa = "வெங்காயம்", nameEn = "Onion", code = "V01")
        val c = a.copy(id = 12, nameTa = "அரிசி", nameEn = "Rice", category = Catalog.GRAIN)
        val d = a.copy(id = 13, nameTa = "பால்", nameEn = "Milk", category = Catalog.MILK, code = "v1")
        val e = a.copy(id = 14, nameTa = "x", nameEn = "x", category = "", code = "V01")
        val got = ItemCode.assign(listOf(a, b, c, d, e))
        // b keeps V01, a gets V02, rice G01, milk "v1" is cleaned to... P01 (V01 taken, so re-assigned), e clashes → O01
        assertEquals("V02", got[10L])
        assertEquals(null, got[11L])
        assertEquals("G01", got[12L])
        assertEquals("P01", got[13L])
        assertEquals("O01", got[14L])
        assertEquals("V07", ItemCode.normalize(" v 7 "))
        assertEquals(null, ItemCode.normalize("X01"))
        assertEquals("V03", ItemCode.next('V', listOf("V01", "V02", "G03")))
        val withCode = listOf(b.copy(barcode = "8901234567890"))
        assertEquals(11L, ItemCode.find("v1", withCode)?.id)
        assertEquals(11L, ItemCode.find("8901234567890", withCode)?.id)
        assertEquals("🍅", ItemCode.emojiOf(a))
    }

    @Test fun lowStockAt20Percent() {
        val L = com.mks.store.domain.StockLevel
        assertEquals(true, L.isLow(2000, 0, 10000, 20))   // 2 kg of 10 kg = 20%
        assertEquals(false, L.isLow(2100, 0, 10000, 20))
        assertEquals(true, L.isLow(900, 0, 10000, 10))
        assertEquals(false, L.isLow(5000, 0, 0, 20))      // never bought: no % alert
        assertEquals(true, L.isLow(500, 500, 0, 20))      // own alert level still works
    }
}
