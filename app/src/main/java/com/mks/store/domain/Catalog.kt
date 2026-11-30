package com.mks.store.domain

import com.mks.store.data.MarginType
import com.mks.store.data.Product
import com.mks.store.data.UnitType

/**
 * Default items for a grocery shop, added on first run.
 * Format: category | Tamil | English | unit (W = kg, V = litre, P = piece/packet) | price | other names
 * price: a fixed packet price (₹) such as milk; blank = owner sets it (shows in the "price needed" list).
 * Only prices the owner gave are filled in; shop prices differ, so nothing is guessed.
 */
object Catalog {

    const val VEG = "காய்கறி"
    const val FRUIT = "பழம்"
    const val MILK = "பால் & தயிர்"
    const val GRAIN = "அரிசி & பருப்பு"
    const val FLOUR = "மாவு & ரவை"
    const val OIL = "எண்ணெய்"
    const val SPICE = "மசாலா"
    const val SUGAR = "சர்க்கரை & உப்பு"
    const val TEA = "டீ & காபி"
    const val SOAP = "சோப் & ஷாம்பு"
    const val SNACK = "பிஸ்கட் & ஸ்நாக்ஸ்"
    const val HOME = "வீட்டு பொருள்"

    val categories = listOf(VEG, FRUIT, MILK, GRAIN, FLOUR, OIL, SPICE, SUGAR, TEA, SOAP, SNACK, HOME)

    data class Entry(val category: String, val ta: String, val en: String, val unitType: String, val pricePaise: Long?, val aliases: String)

    private const val DATA = """
காய்கறி|கத்திரிக்காய்|Brinjal|W||கத்தரிக்காய்,kathirikai
காய்கறி|தக்காளி|Tomato|W||thakkali
காய்கறி|பெரிய வெங்காயம்|Onion|W||வெங்காயம்,vengayam
காய்கறி|சின்ன வெங்காயம்|Small onion|W||chinna vengayam,sambar onion
காய்கறி|உருளைக்கிழங்கு|Potato|W||உருளை,urulai
காய்கறி|கேரட்|Carrot|W||carrot
காய்கறி|பீன்ஸ்|Beans|W||beans
காய்கறி|முட்டைக்கோஸ்|Cabbage|W||கோஸ்,cabbage
காய்கறி|காலிஃப்ளவர்|Cauliflower|W||காலிபிளவர்,gobi
காய்கறி|வெண்டைக்காய்|Ladies finger|W||vendakkai,bhindi
காய்கறி|முருங்கைக்காய்|Drumstick|W||murungakkai
காய்கறி|பாகற்காய்|Bitter gourd|W||பாவக்காய்,pavakkai
காய்கறி|சுரைக்காய்|Bottle gourd|W||suraikkai
காய்கறி|பீர்க்கங்காய்|Ridge gourd|W||peerkangai
காய்கறி|புடலங்காய்|Snake gourd|W||pudalangai
காய்கறி|அவரைக்காய்|Broad beans|W||அவரை,avaraikkai
காய்கறி|கொத்தவரங்காய்|Cluster beans|W||kothavarangai
காய்கறி|பூசணிக்காய்|Pumpkin|W||பூசணி,poosanikai
காய்கறி|சேனைக்கிழங்கு|Yam|W||சேனை,senai
காய்கறி|சேப்பங்கிழங்கு|Colocasia|W||seppankizhangu
காய்கறி|பீட்ரூட்|Beetroot|W||beetroot
காய்கறி|முள்ளங்கி|Radish|W||mullangi
காய்கறி|குடைமிளகாய்|Capsicum|W||capsicum
காய்கறி|வெள்ளரிக்காய்|Cucumber|W||vellarikai,cucumber
காய்கறி|மாங்காய்|Raw mango|W||mangai
காய்கறி|பச்சை மிளகாய்|Green chilli|W||மிளகாய்,pachai milagai
காய்கறி|இஞ்சி|Ginger|W||inji
காய்கறி|பூண்டு|Garlic|W||poondu
காய்கறி|வாழைக்காய்|Raw banana|P||vazhakkai
காய்கறி|எலுமிச்சை|Lemon|P||எலுமிச்சம்பழம்,lemon
காய்கறி|தேங்காய்|Coconut|P||thengai
காய்கறி|கொத்தமல்லி|Coriander leaves|P||மல்லி இலை,kothamalli
காய்கறி|கறிவேப்பிலை|Curry leaves|P||karuveppilai
காய்கறி|புதினா|Mint|P||pudina
காய்கறி|கீரை|Greens|P||keerai
காய்கறி|வாழை இலை|Banana leaf|P||vazhai ilai
பழம்|வாழைப்பழம்|Banana|P||பழம்,vazhaipazham
பழம்|ஆப்பிள்|Apple|W||apple
பழம்|ஆரஞ்சு|Orange|W||orange
பழம்|சாத்துக்குடி|Mosambi|W||sathukudi
பழம்|மாதுளை|Pomegranate|W||pomegranate
பழம்|பப்பாளி|Papaya|W||pappali
பால் & தயிர்|ஆரோக்யா பால் ₹11|Arokya milk ₹11|P|11|arokya 11,ஆரோக்கியா பால் 11,ஆரோக்யா 11
பால் & தயிர்|ஆரோக்யா பால் ₹15|Arokya milk ₹15|P|15|arokya 15,ஆரோக்கியா பால் 15,ஆரோக்யா 15
பால் & தயிர்|ஆரோக்யா பால் ₹22|Arokya milk ₹22|P|22|arokya 22,ஆரோக்கியா பால் 22,ஆரோக்யா 22
பால் & தயிர்|ஆரோக்யா பால் ₹43|Arokya milk ₹43|P|43|arokya 43,ஆரோக்கியா பால் 43,ஆரோக்யா 43
பால் & தயிர்|ஆவின் பால் ₹23|Aavin milk ₹23|P|23|aavin 23,ஆவின் 23
பால் & தயிர்|ஆவின் பால் ₹25|Aavin milk ₹25|P|25|aavin 25,ஆவின் 25
பால் & தயிர்|பால் ₹10|Milk ₹10|P|10|பால் பாக்கெட் 10,milk 10
பால் & தயிர்|பால் ₹11|Milk ₹11|P|11|பால் பாக்கெட் 11,milk 11
பால் & தயிர்|தயிர் ₹10|Curd ₹10|P|10|தயிர் பாக்கெட்,curd 10
பால் & தயிர்|ஆரோக்யா தயிர்|Arokya curd|P||arokya curd,ஆரோக்கியா தயிர்
பால் & தயிர்|ஆவின் தயிர்|Aavin curd|P||aavin curd
பால் & தயிர்|மோர்|Buttermilk|P||mor,buttermilk
பால் & தயிர்|ஆவின் நெய்|Aavin ghee|P||aavin ghee,நெய்
பால் & தயிர்|வெண்ணெய்|Butter|P||butter
பால் & தயிர்|பன்னீர்|Paneer|P||paneer
பால் & தயிர்|முட்டை|Egg|P||muttai,egg
அரிசி & பருப்பு|பொன்னி அரிசி|Ponni rice|W||பொன்னி,ponni,அரிசி,rice
அரிசி & பருப்பு|பச்சரிசி|Raw rice|W||pacharisi
அரிசி & பருப்பு|புழுங்கல் அரிசி|Boiled rice|W||puzhungal arisi
அரிசி & பருப்பு|இட்லி அரிசி|Idli rice|W||idli arisi
அரிசி & பருப்பு|பாஸ்மதி அரிசி|Basmati rice|W||basmati
அரிசி & பருப்பு|சீரக சம்பா அரிசி|Seeraga samba rice|W||seeraga samba
அரிசி & பருப்பு|துவரம் பருப்பு|Toor dal|W||துவரம்பருப்பு,thuvaram paruppu,toor dal
அரிசி & பருப்பு|கடலைப் பருப்பு|Chana dal|W||கடலைப்பருப்பு,kadalai paruppu
அரிசி & பருப்பு|உளுந்து|Urad dal|W||உளுத்தம் பருப்பு,ulundu
அரிசி & பருப்பு|பாசிப் பருப்பு|Moong dal|W||பாசிப்பருப்பு,pasi paruppu
அரிசி & பருப்பு|பொட்டுக்கடலை|Roasted gram|W||pottukadalai
அரிசி & பருப்பு|கொண்டைக்கடலை|Chickpeas|W||kondakadalai,chana
அரிசி & பருப்பு|பச்சைப் பயறு|Green gram|W||பாசிப்பயறு,pachai payaru
அரிசி & பருப்பு|நிலக்கடலை|Groundnut|W||வேர்க்கடலை,nilakadalai
அரிசி & பருப்பு|கொள்ளு|Horse gram|W||kollu
அரிசி & பருப்பு|காராமணி|Cowpea|W||karamani
அரிசி & பருப்பு|ஜவ்வரிசி|Sago|W||javvarisi
அரிசி & பருப்பு|கேழ்வரகு|Ragi|W||ராகி,ragi
அரிசி & பருப்பு|கம்பு|Bajra|W||kambu
அரிசி & பருப்பு|அவல்|Poha|W||aval
அரிசி & பருப்பு|பொரி|Puffed rice|W||pori
மாவு & ரவை|கோதுமை மாவு|Wheat flour|W||ஆட்டா,atta
மாவு & ரவை|மைதா|Maida|W||maida
மாவு & ரவை|ரவை|Rava|W||rava,sooji
மாவு & ரவை|கடலை மாவு|Gram flour|W||besan
மாவு & ரவை|அரிசி மாவு|Rice flour|W||arisi maavu
மாவு & ரவை|இட்லி மாவு|Idli batter|P||idli maavu,தோசை மாவு
மாவு & ரவை|சேமியா|Vermicelli|P||semiya
எண்ணெய்|கடலை எண்ணெய்|Groundnut oil|V||கடலெண்ணெய்,kadalai ennai
எண்ணெய்|நல்லெண்ணெய்|Gingelly oil|V||நல்ல எண்ணெய்,sesame oil,இதயம்
எண்ணெய்|தேங்காய் எண்ணெய்|Coconut oil|V||thengai ennai
எண்ணெய்|சூரியகாந்தி எண்ணெய்|Sunflower oil|V||gold winner,sunflower
எண்ணெய்|பாமாயில்|Palm oil|V||palm oil
எண்ணெய்|ஆயில் பாக்கெட்|Oil sachet|P||oil packet,எண்ணெய் பாக்கெட்
மசாலா|மிளகாய் தூள்|Chilli powder|W||மிளகாய்த்தூள்,milagai thool
மசாலா|மஞ்சள் தூள்|Turmeric powder|W||மஞ்சள்தூள்,manjal thool
மசாலா|மல்லி தூள்|Coriander powder|W||malli thool
மசாலா|சாம்பார் பொடி|Sambar powder|P||சாம்பார் தூள்,sambar podi
மசாலா|ரசப் பொடி|Rasam powder|P||rasam podi
மசாலா|கறி மசாலா|Curry masala|P||curry masala
மசாலா|சிக்கன் மசாலா|Chicken masala|P||chicken masala
மசாலா|கரம் மசாலா|Garam masala|P||garam masala
மசாலா|சக்தி மசாலா பாக்கெட்|Sakthi masala sachet|P||sakthi masala
மசாலா|ஆச்சி மசாலா பாக்கெட்|Aachi masala sachet|P||aachi masala
மசாலா|மிளகு|Pepper|W||milagu
மசாலா|சீரகம்|Cumin|W||seeragam,jeera
மசாலா|கடுகு|Mustard|W||kadugu
மசாலா|வெந்தயம்|Fenugreek|W||venthayam
மசாலா|சோம்பு|Fennel|W||sombu
மசாலா|பட்டை|Cinnamon|W||pattai
மசாலா|கிராம்பு|Clove|W||kirambu
மசாலா|ஏலக்காய்|Cardamom|W||elakkai
மசாலா|புளி|Tamarind|W||puli
மசாலா|வத்தல்|Dry chilli|W||காய்ந்த மிளகாய்,vathal
மசாலா|பெருங்காயம்|Asafoetida|P||perungayam
மசாலா|அப்பளம்|Appalam|P||appalam
மசாலா|ஊறுகாய்|Pickle|P||oorugai
சர்க்கரை & உப்பு|சர்க்கரை|Sugar|W||சீனி,sakkarai,sugar
சர்க்கரை & உப்பு|வெல்லம்|Jaggery|W||vellam
சர்க்கரை & உப்பு|கல் உப்பு|Crystal salt|W||kal uppu
சர்க்கரை & உப்பு|தூள் உப்பு|Salt packet|P||உப்பு,salt
டீ & காபி|டீ தூள்|Tea powder|W||டீத்தூள்,tea powder
டீ & காபி|3 ரோசஸ் டீ பாக்கெட்|3 Roses tea sachet|P||3 roses,த்ரீ ரோசஸ்
டீ & காபி|ரெட் லேபிள் டீ பாக்கெட்|Red Label tea sachet|P||red label
டீ & காபி|டாடா டீ பாக்கெட்|Tata tea sachet|P||tata tea
டீ & காபி|காபி தூள்|Coffee powder|W||காபித்தூள்,coffee powder
டீ & காபி|ப்ரூ காபி பாக்கெட்|Bru coffee sachet|P||bru
டீ & காபி|நரசுஸ் காபி பாக்கெட்|Narasus coffee sachet|P||narasus
டீ & காபி|பூஸ்ட்|Boost|P||boost
டீ & காபி|ஹார்லிக்ஸ்|Horlicks|P||horlicks
டீ & காபி|போர்ன்விட்டா|Bournvita|P||bournvita
சோப் & ஷாம்பு|ஹமாம் சோப்|Hamam soap|P||hamam
சோப் & ஷாம்பு|லைஃப்பாய் சோப்|Lifebuoy soap|P||lifebuoy
சோப் & ஷாம்பு|லக்ஸ் சோப்|Lux soap|P||lux
சோப் & ஷாம்பு|மெடிமிக்ஸ் சோப்|Medimix soap|P||medimix
சோப் & ஷாம்பு|சந்தூர் சோப்|Santoor soap|P||santoor
சோப் & ஷாம்பு|ரின் சோப்|Rin bar|P||rin
சோப் & ஷாம்பு|வீல் சோப்|Wheel bar|P||wheel
சோப் & ஷாம்பு|சர்ஃப் எக்செல் பாக்கெட்|Surf Excel sachet|P||surf,சர்ப்
சோப் & ஷாம்பு|வாஷிங் பவுடர்|Washing powder|P||washing powder
சோப் & ஷாம்பு|விம் பார்|Vim bar|P||vim
சோப் & ஷாம்பு|கிளினிக் பிளஸ் ஷாம்பு பாக்கெட்|Clinic Plus sachet|P||clinic plus
சோப் & ஷாம்பு|சிக் ஷாம்பு பாக்கெட்|Chik shampoo sachet|P||chik
சோப் & ஷாம்பு|மீரா ஷாம்பு பாக்கெட்|Meera shampoo sachet|P||meera
சோப் & ஷாம்பு|தேங்காய் எண்ணெய் பாக்கெட்|Coconut oil sachet|P||parachute,பாராசூட்
சோப் & ஷாம்பு|கோல்கேட் பேஸ்ட்|Colgate paste|P||colgate,பேஸ்ட்
சோப் & ஷாம்பு|க்ளோஸ்அப் பேஸ்ட்|Close-up paste|P||closeup
சோப் & ஷாம்பு|பல் பிரஷ்|Toothbrush|P||brush,பிரஷ்
சோப் & ஷாம்பு|பவுடர்|Talcum powder|P||powder,பாண்ட்ஸ்
பிஸ்கட் & ஸ்நாக்ஸ்|பார்லே ஜி பிஸ்கட்|Parle-G|P||parle g,பார்லே
பிஸ்கட் & ஸ்நாக்ஸ்|குட் டே பிஸ்கட்|Good Day|P||good day
பிஸ்கட் & ஸ்நாக்ஸ்|மேரி கோல்ட் பிஸ்கட்|Marie Gold|P||marie
பிஸ்கட் & ஸ்நாக்ஸ்|டைகர் பிஸ்கட்|Tiger biscuit|P||tiger
பிஸ்கட் & ஸ்நாக்ஸ்|போர்பன் பிஸ்கட்|Bourbon|P||bourbon
பிஸ்கட் & ஸ்நாக்ஸ்|மேகி|Maggi|P||maggi,நூடுல்ஸ்
பிஸ்கட் & ஸ்நாக்ஸ்|யிப்பி நூடுல்ஸ்|Yippee noodles|P||yippee
பிஸ்கட் & ஸ்நாக்ஸ்|லேஸ் சிப்ஸ்|Lays|P||lays,சிப்ஸ்
பிஸ்கட் & ஸ்நாக்ஸ்|குர்குரே|Kurkure|P||kurkure
பிஸ்கட் & ஸ்நாக்ஸ்|டெய்ரி மில்க்|Dairy Milk|P||dairy milk,சாக்லேட்
பிஸ்கட் & ஸ்நாக்ஸ்|5 ஸ்டார்|5 Star|P||five star
பிஸ்கட் & ஸ்நாக்ஸ்|மிட்டாய்|Candy|P||mittai,chocolate
பிஸ்கட் & ஸ்நாக்ஸ்|பிரட்|Bread|P||ரொட்டி,bread
பிஸ்கட் & ஸ்நாக்ஸ்|முந்திரி|Cashew|W||mundhiri,cashew
பிஸ்கட் & ஸ்நாக்ஸ்|திராட்சை|Raisins|W||kismis,raisins
பிஸ்கட் & ஸ்நாக்ஸ்|பாதாம்|Almond|W||badam
வீட்டு பொருள்|தீப்பெட்டி|Matchbox|P||theepetti,matchbox
வீட்டு பொருள்|மெழுகுவர்த்தி|Candle|P||candle
வீட்டு பொருள்|ஊதுபத்தி|Agarbatti|P||oodhubathi,cycle
வீட்டு பொருள்|சாம்பிராணி|Sambrani|P||sambrani
வீட்டு பொருள்|கற்பூரம்|Camphor|P||karpooram
வீட்டு பொருள்|குங்குமம்|Kumkum|P||kungumam
வீட்டு பொருள்|கொசுவர்த்தி|Mosquito coil|P||kosuvarthi,good knight
வீட்டு பொருள்|பேட்டரி|Battery|P||battery
வீட்டு பொருள்|பாக்கு|Areca|P||pakku
வீட்டு பொருள்|வெற்றிலை|Betel leaf|P||vetrilai
வீட்டு பொருள்|கேரி பேக்|Carry bag|P||cover,carry bag
"""

    val entries: List<Entry> by lazy {
        DATA.trim().lines().mapNotNull { line ->
            val p = line.split('|')
            if (p.size < 6) return@mapNotNull null
            val unit = when (p[3].trim()) {
                "V" -> UnitType.VOLUME
                "P" -> UnitType.PIECE
                else -> UnitType.WEIGHT
            }
            val price = p[4].trim().toLongOrNull()?.times(100)
            Entry(p[0].trim(), p[1].trim(), p[2].trim(), unit, price, p[5].trim())
        }
    }

    /**
     * Items as Products. A fixed packet price (milk ₹23) is stored as cost = price with ₹0 margin,
     * so it sells at exactly that price until the owner enters the buying price.
     * Items without a price start at ₹0 with 10% margin and appear in the "price needed" list.
     */
    fun products(): List<Product> = entries.map { e ->
        Product(
            nameTa = e.ta, nameEn = e.en, aliases = e.aliases, unitType = e.unitType,
            costPaise = e.pricePaise ?: 0L,
            marginType = if (e.pricePaise != null) MarginType.FIXED else MarginType.PERCENT,
            marginValue = if (e.pricePaise != null) 0L else 1000L,
            isDaily = e.category == VEG || e.category == FRUIT,
            category = e.category
        )
    }
}
