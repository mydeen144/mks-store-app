package com.mks.store.domain

import com.mks.store.data.UnitType

/**
 * Built-in grocery dictionary, so voice can find an item name anywhere in a sentence
 * even before the item is added to Stock. Format: Tamil | English | unit (W/V/P) | other names
 */
object Lexicon {

    data class Item(val ta: String, val en: String, val unitType: String, val names: List<String>)

    private const val DATA = """
கத்திரிக்காய்|Brinjal|W|கத்தரிக்காய்,கத்திரி,kathirikai,kathrikai,kathirikkai,eggplant
தக்காளி|Tomato|W|thakkali,tomatoes
வெங்காயம்|Onion|W|பெரிய வெங்காயம்,vengayam,onions,big onion
சின்ன வெங்காயம்|Small onion|W|சின்னவெங்காயம்,chinna vengayam,sambar onion,shallot
உருளைக்கிழங்கு|Potato|W|உருளை,உருளைகிழங்கு,urulai,urulaikizhangu,aloo,potatoes
கேரட்|Carrot|W|carrot,கேரட்டு
பீன்ஸ்|Beans|W|beans
முட்டைக்கோஸ்|Cabbage|W|முட்டைகோஸ்,கோஸ்,muttaikose,cabbage
காலிஃப்ளவர்|Cauliflower|W|காலிபிளவர்,காலிஃபிளவர்,cauliflower,gobi
வெண்டைக்காய்|Ladies finger|W|வெண்டக்காய்,vendakkai,vendaikai,bhindi,okra
முருங்கைக்காய்|Drumstick|W|முருங்கக்காய்,murungakkai,murungaikai,drumstick
பாகற்காய்|Bitter gourd|W|பாவக்காய்,pavakkai,bitter gourd
சுரைக்காய்|Bottle gourd|W|suraikkai,bottle gourd
பீர்க்கங்காய்|Ridge gourd|W|peerkangai,ridge gourd
புடலங்காய்|Snake gourd|W|pudalangai,snake gourd
அவரைக்காய்|Broad beans|W|அவரை,avaraikkai,broad beans
கொத்தவரங்காய்|Cluster beans|W|kothavarangai,cluster beans
பூசணிக்காய்|Pumpkin|W|பூசணி,poosanikai,pumpkin
சேனைக்கிழங்கு|Yam|W|சேனை,senai kizhangu,yam
வாழைக்காய்|Raw banana|P|vazhakkai,raw banana
பச்சை மிளகாய்|Green chilli|W|பச்சமிளகாய்,மிளகாய்,pachai milagai,green chilli
இஞ்சி|Ginger|W|inji,ginger
பூண்டு|Garlic|W|poondu,garlic
பீட்ரூட்|Beetroot|W|beetroot
முள்ளங்கி|Radish|W|mullangi,radish
குடைமிளகாய்|Capsicum|W|kudaimilagai,capsicum
எலுமிச்சை|Lemon|P|எலுமிச்சம்பழம்,lemon,elumichai
கொத்தமல்லி|Coriander leaves|P|மல்லி இலை,kothamalli,coriander
கறிவேப்பிலை|Curry leaves|P|karuveppilai,curry leaves
புதினா|Mint|P|pudina,mint
கீரை|Greens|P|keerai,spinach
தேங்காய்|Coconut|P|thengai,coconut
வாழைப்பழம்|Banana|P|பழம்,vazhaipazham,banana
அரிசி|Rice|W|arisi,rice
பச்சரிசி|Raw rice|W|pacharisi,raw rice
புழுங்கல் அரிசி|Boiled rice|W|புழுங்கலரிசி,puzhungal arisi,boiled rice
இட்லி அரிசி|Idli rice|W|idli arisi,idli rice
பாஸ்மதி அரிசி|Basmati rice|W|basmati
துவரம் பருப்பு|Toor dal|W|துவரம்பருப்பு,துவரை,thuvaram paruppu,toor dal
கடலைப் பருப்பு|Chana dal|W|கடலைப்பருப்பு,கடலை பருப்பு,kadalai paruppu,chana dal
உளுந்து|Urad dal|W|உளுத்தம் பருப்பு,உளுந்தம்பருப்பு,ulundu,ulunthu,urad dal
பாசிப் பருப்பு|Moong dal|W|பாசிப்பருப்பு,பயத்தம் பருப்பு,pasi paruppu,moong dal
பொட்டுக்கடலை|Roasted gram|W|pottukadalai,roasted gram
கொண்டைக்கடலை|Chickpeas|W|கொண்டக்கடலை,kondakadalai,chickpeas,chana
நிலக்கடலை|Groundnut|W|வேர்க்கடலை,nilakadalai,groundnut,peanut
பச்சைப் பயறு|Green gram|W|பாசிப்பயறு,பச்சைப்பயறு,pachai payaru,green gram
சர்க்கரை|Sugar|W|சீனி,sakkarai,seeni,sugar
வெல்லம்|Jaggery|W|vellam,jaggery
உப்பு|Salt|W|uppu,salt
கோதுமை மாவு|Wheat flour|W|கோதுமைமாவு,ஆட்டா,godhumai maavu,atta,wheat flour
மைதா|Maida|W|maida
ரவை|Rava|W|ravai,rava,sooji
அவல்|Poha|W|aval,poha
சேமியா|Vermicelli|P|semiya,vermicelli
கடலை மாவு|Gram flour|W|கடலைமாவு,kadalai maavu,besan
அரிசி மாவு|Rice flour|W|அரிசிமாவு,arisi maavu,rice flour
மிளகாய் தூள்|Chilli powder|W|மிளகாய்த்தூள்,milagai thool,chilli powder
மஞ்சள் தூள்|Turmeric powder|W|மஞ்சள்தூள்,manjal thool,turmeric
மல்லி தூள்|Coriander powder|W|மல்லித்தூள்,malli thool,coriander powder
சாம்பார் பொடி|Sambar powder|W|சாம்பார் தூள்,sambar podi,sambar powder
மிளகு|Pepper|W|milagu,pepper
சீரகம்|Cumin|W|seeragam,jeera,cumin
கடுகு|Mustard|W|kadugu,mustard
வெந்தயம்|Fenugreek|W|venthayam,fenugreek
சோம்பு|Fennel|W|sombu,fennel
பட்டை|Cinnamon|W|pattai,cinnamon
கிராம்பு|Clove|W|kirambu,clove
ஏலக்காய்|Cardamom|W|elakkai,cardamom
புளி|Tamarind|W|puli,tamarind
வத்தல்|Dry chilli|W|காய்ந்த மிளகாய்,வரமிளகாய்,vathal,dry chilli
பெருங்காயம்|Asafoetida|P|perungayam,asafoetida
கடலை எண்ணெய்|Groundnut oil|V|கடலெண்ணெய்,kadalai ennai,groundnut oil
நல்லெண்ணெய்|Gingelly oil|V|நல்ல எண்ணெய்,nallennai,sesame oil,gingelly oil
தேங்காய் எண்ணெய்|Coconut oil|V|தேங்காயெண்ணெய்,thengai ennai,coconut oil
சூரியகாந்தி எண்ணெய்|Sunflower oil|V|sunflower oil
பாமாயில்|Palm oil|V|palm oil
நெய்|Ghee|V|nei,ghee
பால்|Milk|V|paal,milk
தயிர்|Curd|P|thayir,curd
முட்டை|Egg|P|muttai,egg,eggs
பிரட்|Bread|P|ரொட்டி,bread
பிஸ்கட்|Biscuit|P|பிஸ்கெட்,biscuit,biscuits
சோப்|Soap|P|சோப்பு,soap
வாஷிங் பவுடர்|Washing powder|P|சர்ப்,washing powder,surf
ஷாம்பு|Shampoo|P|shampoo
பேஸ்ட்|Toothpaste|P|பற்பசை,paste,toothpaste
டீ தூள்|Tea powder|W|டீத்தூள்,tea thool,tea powder,tea
காபி தூள்|Coffee powder|W|காபித்தூள்,coffee powder,coffee
தீப்பெட்டி|Matchbox|P|theepetti,matchbox
மெழுகுவர்த்தி|Candle|P|candle
ஊதுபத்தி|Agarbatti|P|oodhubathi,agarbatti
கொசுவர்த்தி|Mosquito coil|P|kosuvarthi,mosquito coil
சாக்லேட்|Chocolate|P|chocolate
மிட்டாய்|Candy|P|mittai,candy
அப்பளம்|Appalam|P|appalam,papad
ஊறுகாய்|Pickle|P|oorugai,pickle
ஜவ்வரிசி|Sago|W|javvarisi,sago
கேழ்வரகு|Ragi|W|ராகி,kezhvaragu,ragi
கம்பு|Bajra|W|kambu,bajra
பொரி|Puffed rice|W|pori,puffed rice
முந்திரி|Cashew|W|mundhiri,cashew
திராட்சை|Raisins|W|உலர் திராட்சை,thiratchai,raisins
பாதாம்|Almond|W|badam,almond
"""

    val items: List<Item> by lazy {
        DATA.trim().lines().mapNotNull { line ->
            val p = line.split('|')
            if (p.size < 4) return@mapNotNull null
            val unit = when (p[2].trim()) {
                "V" -> UnitType.VOLUME
                "P" -> UnitType.PIECE
                else -> UnitType.WEIGHT
            }
            val names = (listOf(p[0], p[1]) + p[3].split(',')).map { it.trim() }.filter { it.isNotEmpty() }
            Item(p[0].trim(), p[1].trim(), unit, names)
        }
    }
}
