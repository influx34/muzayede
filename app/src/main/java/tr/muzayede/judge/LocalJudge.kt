package tr.muzayede.judge

import kotlin.math.roundToInt

/**
 * A deterministic offline rubric. Presets use editorial item profiles, while custom
 * lists use only the topic and wording. No player data or randomness is involved.
 */
internal object LocalJudge {
    private val englishCriteria = listOf(
        Criterion("Theme match", 30), Criterion("Word variety", 25),
        Criterion("Sound harmony", 20), Criterion("Distinct initials", 25)
    )
    private val turkishCriteria = listOf(
        Criterion("Tema bağı", 30), Criterion("Sözcük çeşitliliği", 25),
        Criterion("Ses uyumu", 20), Criterion("Farklı başlangıçlar", 25)
    )
    fun customCriteria(language: String) = if (language == "en") englishCriteria else turkishCriteria

    private val menu = listOf(
        "yumurta|menemen|omlet|sucuk|salam|pastırma|sosis",
        "peynir|yoğurt|lor |kaşar|süt |tereyağ",
        "zeytin|domates|salatalık|biber|roka|söğüş|maydanoz",
        "reçel|bal |kaymak|pekmez|helva|tahin|çikolata",
        "çay|kahve|ayran|limonata|meyve suyu|portakal suyu|kakao",
        "ekmek|pide|simit|börek|gözleme|açma|katmer|pişi|krep|poğaça|tost",
        "çorba|mantı|pilav|tavuk|döner|et |kebap|balık|köfte|makarna",
        "karpuz|kavun|üzüm|kivi|elma|armut|çilek|avokado|yaban mersini|kiraz",
        "turşu|salat|sos|mayonez|hardal|meze|humus"
    ).map(::Regex)
    private val survival = listOf(
        "çadır|battaniye|barınak|uyku tulumu|branda|hamak",
        "pusula|dürbün|işaret|harita|telsiz|telefon|radyo|düdük",
        "ateş|çakmak|kibrit|ocak|fener|mum|güneş paneli",
        "bıçak|çakı|ip |olta|balta|pala|testere|kürek|çekiç|dikiş",
        "matara|su |arıtma|erzak|konserve|tohum|filtre",
        "ilaç|antibiyotik|ilk yardım|bandaj|sağlık|doktor",
        "balık ağı|tencere|olta takımı|ızgara|kepçe"
    ).map(::Regex)
    // Comic, lead, mentor, rival, supporting actor and narrator roles in the imagined film.
    private val cast = listOf(
        "kemal sunal|cem yılmaz|engin günaydın|yılmaz erdoğan",
        "kıvanç tatlıtuğ|kenan imirzalıoğlu|mert fırat|okan yalabık",
        "şener şen|haluk bilginer|ahmet mümtaz taylan|erdal özyağcılar|uğur yücel",
        "nejat işler|timuçin esen|fırat tanış|rıza kocaoğlu",
        "serkan keskin|cengiz bozkurt|ali atay|güven kıraç",
        "ercan kesal|bülent emin yarar|settar tanrıöğen"
    ).map(::Regex)
    private val powers = listOf(
        "uçmak|ışınlan|hız|suyun|su altında",
        "zihin|dil |konuş|rüya|anıları|gelece|zaman",
        "kopya|şekil değiş|görünmez|gölge",
        "telekinezi|çekmek|dondur|şekil ver|renklendir",
        "iyileştir|canlandır|büyüt"
    ).map(::Regex)
    private val englishMenu = listOf(
        "egg|omelet|bacon|sausage|ham |salami|chorizo",
        "cheese|yogurt|yoghurt|butter|milk|cream",
        "tomato|lettuce|cucumber|avocado|mushroom|spinach|veggie|olive|pepper",
        "jam|syrup|honey|chocolate|sugar|caramel|marmalade",
        "coffee|tea |juice|cocoa|latte|smoothie|soda|espresso",
        "toast|bread|pancake|waffle|bagel|muffin|croissant|cereal|granola|oat|porridge",
        "chicken|pork|tuna|fish|shrimp|beef|steak|lamb|salmon",
        "berry|berries|apple|mango|orange|banana|melon|fruit|grape|peach|pineapple",
        "sauce|mustard|dip|ketchup|mayo|pickle|chili|salsa",
        "rice|noodle|pasta|pizza|sandwich|burger|dumpling"
    ).map(::Regex)
    private val englishSurvival = listOf(
        "tent|blanket|shelter|sleeping|hammock|tarp",
        "compass|radio|signal|map|phone|gps|whistle",
        "light|match|stove|fire|torch|lantern|solar",
        "knife|rope|tool|axe|hammer|shovel|saw",
        "water|filter|snack|food|bottle|ration",
        "aid|medical|medicine|bandage|sunscreen",
        "pan |fishing|grill|pot |cook"
    ).map(::Regex)
    private val englishPowers = listOf(
        "flight|speed|teleport|breathing|climbing",
        "mind|language|talking|dream|memory|time",
        "cop(y|ies)|shape|invisib|shadow",
        "telekinesis|control|force|lightning|strength|gravity",
        "heal|grow|summon"
    ).map(::Regex)
    private val instruments = listOf(
        "guitar|bass |violin|cello|sitar|oud|kora|erhu|shamisen",
        "drum|conga|djembe|steel pan|cowbell|washboard",
        "sax|flute|harmonica|clarinet|whistle|kazoo",
        "trumpet|trombone",
        "piano|keyboard|synth|bandoneon"
    ).map(::Regex)
    private val crew = listOf(
        "captain|officer|diplomat|envoy|security",
        "mechanic|engineer|technician|robotics",
        "pilot|navigator|cartographer",
        "doctor|surgeon|medical|medic",
        "scientist|researcher|ologist|botanist|physicist",
        "cook|chef|quartermaster|coach|instructor"
    ).map(::Regex)
    private val foodTitle = Regex("kahvalt|menü|yemek|lezzet|mutfak|hamburger|piknik|sofra|tatlı")
    private val englishFood = Regex("breakfast|menu|meal|food|burger|pizza|fries|topping|soup|dessert|picnic|noodle|dumpling|ice cream|smoothie|snack")

    private fun roles(title: String, english: Boolean) = if (english) when {
        englishFood.containsMatchIn(title) -> englishMenu
        "camping" in title || "survival" in title || "road trip" in title -> englishSurvival
        "superpower" in title -> englishPowers
        "instrument" in title -> instruments
        "crew" in title -> crew
        else -> emptyList()
    } else when {
        "aktör" in title -> cast
        "ıssız ada" in title || "hayatta kal" in title -> survival
        "süper güç" in title -> powers
        foodTitle.containsMatchIn(title) -> menu
        else -> emptyList()
    }

    private val words = Regex("[\\p{L}\\p{N}]+")
    private val stopWords = setOf("ve", "ile", "bir", "en", "iyi", "için", "veya")
    private val englishStopWords = setOf("a", "an", "and", "at", "of", "or", "the", "to", "for", "in", "on", "with", "from")
    private fun roots(item: String, lang: String) = words.findAll(item.key(lang)).map { it.value.take(4) }
        .filterNot { if (lang == "en") it in englishStopWords else it in stopWords }.toSet()

    private val variety = Regex("çeşit|farklı|çok yön|zengin|kapsam|yelpaze|variety|range|diversity|versatil|coverage")
    private val originality = Regex("özgün|yaratı|sürpriz|yenilik|merak|hayal gücü|şaşırt|mizah|eğlen|original|creative|creativity|fun|innovation|surprise|humor|novelty")
    private val harmony = Regex("uyum|bütün|denge|tamamla|birlik|ahenk|tutarl|takım|harmony|balance|blend|cohesion|unity|teamwork|flow")
    private val appeal = Regex("gişe|popüler|beğeni|çekici|çekim|ilgi|etki|akılda|appeal|impact|popular|interest|crowd|memorab")

    fun review(category: Category, roster: List<String>): Review {
        val lang = category.language
        val english = lang == "en"
        val title = category.title.key(lang)
        val terms = roster.map { roots(it, lang) }
        val vocab = terms.flatten()
        val richness = vocab.distinct().size.toDouble() / vocab.size.coerceAtLeast(1)
        val profiles = category.groups.mapIndexed { i, entries ->
            entries.associate { it.key(lang) to i }
        }.fold(emptyMap<String, Int>()) { map, items -> map + items }
        val groups = roster.map { profiles[it.key(lang)] ?: 1 }
        val labels = category.criteria.map { it.name.key(lang) }
        val manual = category.groups.size == 1
        val signals: List<Double>
        val focus: String
        if (manual) {
            // A custom list has no popularity profile. Both sides play the same word game.
            val topic = roots(title, lang)
            fun affinity(i: Int): Double = if (terms[i].any { it in topic }) 1.0 else 0.65
            val alphabet = if (english) "aeiou" else "aeıioöuü"
            val vowels = roster.map { it.key(lang).filter { ch -> ch in alphabet }.toSet() }
            val echo = alphabet.maxOf { v -> vowels.count { v in it } }.toDouble() / roster.size
            val initials = roster.map { it.key(lang).take(1) }.distinct().size.toDouble() / roster.size
            signals = listOf(
                roster.indices.map { affinity(it) }.average(), 0.32 + 0.68 * richness,
                0.35 + 0.65 * echo, 0.45 + 0.55 * initials
            )
            focus = roster[roster.indices.maxBy { affinity(it) }]
        } else {
            val quality = groups.map { listOf(1.0, 0.81, 0.57, 0.27)[it] }
            val interest = groups.map { listOf(1.0, 0.73, 0.82, 0.45)[it] }.average()
            val surprise = groups.map { listOf(0.65, 0.61, 1.0, 0.84)[it] }.average()
            val fit = quality.average()
            val breadth = groups.distinct().size.toDouble() / minOf(4, roster.size)
            val roles = roles(title, english)
            val tags = roster.map { item -> roles.indexOfFirst { it.containsMatchIn(item.key(lang) + " ") } }
            val different = tags.filter { it >= 0 }.distinct().size
            val mix = if (tags.count { it >= 0 } * 2 >= roster.size) {
                different.toDouble() / minOf(roles.size, roster.size)
            } else breadth
            val diversity = 0.43 * richness + 0.37 * mix + 0.20 * fit
            val cohesion = 0.57 * fit + 0.25 * diversity + 0.18 * quality.min()
            signals = labels.mapIndexed { i, label ->
                when {
                    variety.containsMatchIn(label) -> diversity
                    originality.containsMatchIn(label) -> surprise * 0.75 + diversity * 0.25
                    harmony.containsMatchIn(label) -> cohesion
                    appeal.containsMatchIn(label) -> interest
                    i == 0 -> fit
                    i == 1 -> 0.72 * fit + 0.28 * interest
                    i == 2 -> 0.62 * fit + 0.38 * diversity
                    else -> 0.5 * fit + 0.5 * cohesion
                }
            }
            focus = roster[quality.indices.maxBy { quality[it] }]
        }

        val scores = category.criteria.mapIndexed { i, criterion ->
            (signals[i].coerceIn(0.0, 1.0) * criterion.weight).roundToInt()
        }
        return describe(category, scores, focus)
    }

    /** Commentary stays local and cannot change the predicted points. */
    fun describe(category: Category, scores: List<Int>, focus: String): Review {
        val lang = category.language
        val english = lang == "en"
        val title = category.title.key(lang)
        val manual = category.groups.size == 1
        val labels = category.criteria.map { it.name.key(lang) }
        val ratios = scores.indices.map { scores[it].toDouble() / category.criteria[it].weight }
        val strongest = ratios.indices.maxBy { ratios[it] }
        val weakest = ratios.indices.reversed().minBy { ratios[it] }
        val best = category.criteria[strongest].name
        val weak = category.criteria[weakest].name
        if (english) {
            val points = scores[strongest]
            val limit = category.criteria[strongest].weight
            val missed = category.criteria[weakest].weight - scores[weakest]
            val strength = "“$best” stood out with $points out of $limit points."
            val weakness = when {
                scores.sum() == 100 -> "A perfect round. The real challenge is doing it twice!"
                manual && weakest == 0 -> "Try a pick that shares a word with the category title."
                manual && weakest == 2 -> "A repeated vowel across your picks could improve their sound harmony."
                manual && weakest == 3 -> "Try more picks that start with different letters."
                variety.containsMatchIn(labels[weakest]) -> "For more points in “$weak”, try picks that serve different roles."
                harmony.containsMatchIn(labels[weakest]) -> "For “$weak”, pair your strongest pick with one that complements it."
                originality.containsMatchIn(labels[weakest]) -> "Save a spot for a surprise to lift your score in “$weak”."
                else -> "You left $missed ${if (missed == 1) "point" else "points"} on the table in “$weak”."
            }
            return Review(scores, strength, weakness, englishComment(title, focus, scores.sum()))
        }
        val strength = "“$best” öne çıktı. Bu başlıkta ${scores[strongest]}/${category.criteria[strongest].weight} puan aldın."
        val weakness = when {
            scores.sum() == 100 -> "Kusur aradık, bulamadık. Bu dengeyi korumak zor olacak!"
            variety.containsMatchIn(labels[weakest]) -> "“$weak” için birbirinden daha uzak seçimleri dene."
            harmony.containsMatchIn(labels[weakest]) -> "“$weak” için her seçimin yanına onu tamamlayan bir eş bul."
            originality.containsMatchIn(labels[weakest]) -> "“$weak” için bir dahaki tura beklenmedik bir seçim sakla."
            else -> "“$weak” biraz geride kaldı. Buradan ${category.criteria[weakest].weight - scores[weakest]} puan daha çıkabilirdi."
        }
        val comment = when {
            "kahvalt" in title -> "“$focus” masada yerini alınca jüri ikinci çayı söyledi!"
            "ada" in title && "ıssız" in title -> "“$focus” tamam. Peki dönüş için salı kim yapıyor?"
            "film" in title || "dizi" in title || "aktör" in title ->
                "“$focus” için önden iki koltuk ayırdık. Fragman ne zaman?"
            "süper güç" in title -> "“$focus” için pelerin ölçüsü aldık. Yan etkileri kim test edecek?"
            "tatil" in title -> "“$focus” dediğin an jüri valizleri çıkardı!"
            "evin özellikleri" in title -> "“$focus” için anahtarı nereye bıraktın? Jüri taşınmaya hazır."
            "meslek" in title -> "“$focus” için ilk iş görüşmen burada. Kahveyi nasıl alırsın?"
            "oyuncak" in title -> "“$focus” görünce jüri teneffüse çıktı!"
            foodTitle.containsMatchIn(title) ->
                "“$focus” derken not kâğıdına tarif yazmaya başladık!"
            scores.sum() >= 85 -> "“$focus” alkışı kaptı. Jüri ayakta, tokmak havada!"
            scores.sum() >= 70 -> "“$focus” jürinin diline dolandı. Bir tur daha desek?"
            else -> "“$focus” için jüri ikiye bölündü. Tokmağın bile fikri var!"
        }
        return Review(scores, strength, weakness, comment)
    }

    private fun englishComment(title: String, pick: String, total: Int): String = when {
        "roommate" in title || "apartment" in title || "dream home" in title ->
            "With “$pick” on the list, the panel is already arguing over bedrooms."
        "meeting" in title || "workplace" in title || "office" in title ->
            "We voted for “$pick” before anyone could schedule a follow-up meeting."
        "jobs" in title || "chore" in title -> "“$pick” goes on the résumé. Can you start Monday?"
        "classroom" in title || "school" in title || "student" in title ->
            "The bell rang five minutes ago and the judges are still discussing “$pick”."
        "phone" in title || "notifications" in title || "app" in title.split(' ') ->
            "Our panel tried “$pick” once and immediately pinned it to the home screen."
        "wildlife" in title || "animal abilities" in title ->
            "“$pick” caught our eye. Nobody on the panel remembered to bring binoculars."
        "morning" in title || "wake up" in title -> "“$pick” just beat the snooze button by a landslide."
        "country" in title || "public spaces" in title ->
            "The votes are in. “$pick” has landed a spot on the mayor's desk."
        "group chat" in title || "conversation" in title || "friend" in title ->
            "The judges are still typing their replies to “$pick”."
        "excuses" in title -> "“$pick” bought you five extra minutes. Use them wisely!"
        "library" in title -> "“$pick” already has a waiting list. Bring it back on time!"
        "breakfast" in title -> "“$pick” got the judges out of bed before the alarm!"
        "pizza" in title -> "We were going to share “$pick”. Then someone hid the pizza cutter."
        "dessert" in title || "ice cream" in title -> "The judges made room for “$pick”. The diet starts tomorrow."
        englishFood.containsMatchIn(title) -> "The judges wrote down “$pick” on the back of the score sheet. They want the recipe!"
        "soccer" in title -> "“$pick” made the starting lineup before the coach finished the team talk."
        "sport" in title || "team" in title -> "“$pick” had the whole bench on its feet!"
        "island" in title || "beach" in title -> "One mention of “$pick” and the judges put their out-of-office replies on."
        "camping" in title || "hike" in title -> "We packed “$pick” first. Who remembered the tent?"
        "mural" in title || "museum" in title || "sculpture" in title || "artist" in title || "exhibition" in title ->
            "We gave “$pick” a spotlight and a velvet rope. Please keep your hands off the exhibit."
        "city" in title || "trip" in title || "resort" in title || "layover" in title || "souvenir" in title ->
            "We heard “$pick” and started checking ticket prices."
        "superpower" in title -> "“$pick” made the cut. Now we just need your cape size."
        "band of adventurers" in title -> "“$pick” made the quest board. The tavern is taking bets."
        "band" in title || "music" in title || "song" in title ->
            "The judges want an encore for “$pick”. Someone plug the speakers back in!"
        "film" in title || "movie" in title || "documentary" in title ->
            "We saved a front-row seat for “$pick”. When does the trailer drop?"
        "show" in title || "stage" in title -> "“$pick” stole the show. The stage crew wants a raise."
        "escape room" in title -> "“$pick” had the judges stumped. Is there a hint button?"
        "theme park" in title -> "We tried “$pick” twice. That second lap was strictly for research."
        "planet" in title || "alien" in title || "lunar" in title || "starship" in title || "interstellar" in title ->
            "Mission control just cleared “$pick” for launch. Fingers crossed!"
        "magic" in title || "dragon" in title || "wizard" in title || "fantasy" in title || "castle" in title ->
            "“$pick” is going straight into the legend. The bard is already looking for a rhyme."
        "detective" in title || "mystery" in title -> "We circled “$pick” twice. Even the detective wants a second look."
        total >= 85 -> "“$pick” earned a standing ovation. Even the gavel took a bow."
        total >= 70 -> "“$pick” had the judges asking for another round."
        else -> "“$pick” split the panel. The gavel is keeping its opinion to itself."
    }
}
