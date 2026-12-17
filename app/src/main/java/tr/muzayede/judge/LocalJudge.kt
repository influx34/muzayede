package tr.muzayede.judge

import kotlin.math.roundToInt

/**
 * Çevrimdışı, tekrarlanabilir bir oyun jürisi. Hazır listelerde editörlerin verdiği
 * içerik profillerini, elle yazılanlarda yalnızca başlık ve metin özelliklerini kullanır.
 * İsim, sıra, bedel, bütçe, geçmiş ve rastgele sayı girdi olarak bile alınmaz.
 */
internal object LocalJudge {
    val customCriteria = listOf(
        Criterion("Tema bağı", 30), Criterion("Sözcük çeşitliliği", 25),
        Criterion("Ses uyumu", 20), Criterion("Farklı başlangıçlar", 25)
    )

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
    // Bu oyundaki hayalî film için komedyen, başrol, akıl hocası, rakip, yardımcı ve anlatıcı.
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
    private val foodTitle = Regex("kahvalt|menü|yemek|lezzet|mutfak|hamburger|piknik|sofra|tatlı")
    private fun roles(title: String) = when {
        "aktör" in title -> cast
        "ıssız ada" in title || "hayatta kal" in title -> survival
        "süper güç" in title -> powers
        foodTitle.containsMatchIn(title) -> menu
        else -> emptyList()
    }

    private val words = Regex("[\\p{L}\\p{N}]+")
    private val stopWords = setOf("ve", "ile", "bir", "en", "iyi", "için", "veya")
    private fun roots(item: String) = words.findAll(item.key()).map { it.value.take(4) }
        .filterNot { it in stopWords }.toSet()

    private val variety = Regex("çeşit|farklı|çok yön|zengin|kapsam|yelpaze")
    private val originality = Regex("özgün|yaratı|sürpriz|yenilik|merak|hayal gücü|şaşırt|mizah|eğlen")
    private val harmony = Regex("uyum|bütün|denge|tamamla|birlik|ahenk|tutarl|takım")
    private val appeal = Regex("gişe|popüler|beğeni|çekici|çekim|ilgi|etki|akılda")

    fun review(category: Category, roster: List<String>): Review {
        val title = category.title.key()
        val terms = roster.map(::roots)
        val vocab = terms.flatten()
        val richness = vocab.distinct().size.toDouble() / vocab.size.coerceAtLeast(1)
        val profiles = category.groups.mapIndexed { i, entries ->
            entries.associate { it.key() to i }
        }.fold(emptyMap<String, Int>()) { map, items -> map + items }
        val groups = roster.map { profiles[it.key()] ?: 1 }
        val labels = category.criteria.map { it.name.key() }
        val manual = category.groups.size == 1
        val signals: List<Double>
        val focus: String
        if (manual) {
            // Bilinmeyen bir konuda popülerliği tahmin etmeyiz. Aynı kurallar iki tarafa da uygulanır.
            val topic = roots(title)
            fun affinity(i: Int): Double = if (terms[i].any { it in topic }) 1.0 else 0.65
            val vowels = roster.map { it.key().filter { ch -> ch in "aeıioöuü" }.toSet() }
            val echo = "aeıioöuü".maxOf { v -> vowels.count { v in it } }.toDouble() / roster.size
            val initials = roster.map { it.key().take(1) }.distinct().size.toDouble() / roster.size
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
            val roles = roles(title)
            val tags = roster.map { item -> roles.indexOfFirst { it.containsMatchIn(item.key() + " ") } }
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
        val ratios = scores.indices.map { scores[it].toDouble() / category.criteria[it].weight }
        val strongest = ratios.indices.maxBy { ratios[it] }
        val weakest = ratios.indices.reversed().minBy { ratios[it] }
        val best = category.criteria[strongest].name
        val weak = category.criteria[weakest].name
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
}
