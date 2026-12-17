package tr.muzayede.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tr.muzayede.data.*
import tr.muzayede.engine.*
import tr.muzayede.judge.*
import java.util.Locale

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
private fun Field(value: String, label: String, modifier: Modifier = Modifier, tint: Color = Gold,
                  lines: Int = 1, change: (String) -> Unit) {
    OutlinedTextField(value, change, modifier, label = { Text(label, fontSize = 14.sp) },
        singleLine = lines == 1, minLines = if (lines == 1) 1 else 4, maxLines = lines,
        shape = RoundedCornerShape(15.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = tint, unfocusedBorderColor = tint.copy(.43f),
            focusedLabelColor = tint, unfocusedLabelColor = tint,
            focusedContainerColor = tint.copy(.06f), unfocusedContainerColor = tint.copy(.04f)))
}

@Composable
private fun SelectCategory(all: List<Category>, selected: Category?, close: () -> Unit, pick: (Category) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query, all) {
        all.filter { it.title.lowercase(Locale("tr")).contains(query.trim().lowercase(Locale("tr"))) }
    }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.widthIn(max=560.dp).fillMaxWidth(.94f).fillMaxHeight(.86f)) {
            BoxCard(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Kategori seç", Modifier.weight(1f), color=Paper, fontWeight=FontWeight.Bold,fontSize=22.sp)
                    TinyButton(Glyph.Cross,"Kapat",onClick=close)
                }
                Gap(8)
                Field(query,"Kategori ara",Modifier.fillMaxWidth()) { query = it.take(100) }
                Gap(14)
                Caption(filtered.size.toString() + " kategori")
                Gap(6)
                LazyColumn(Modifier.weight(1f)) {
                    items(filtered, key = { it.title }) { item ->
                        Row(Modifier.fillMaxWidth().clickable { pick(item) }.padding(vertical=15.dp,horizontal=2.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(item.title,Modifier.weight(1f),color=if(item==selected) Gold else Paper)
                            if (item == selected) Mark(Glyph.Check,Gold)
                        }
                        HorizontalDivider(color=Edge)
                    }
                }
            }
        }
    }
}

@Composable
fun SetupScreen(s: MuzayedeState, vm: MuzayedeViewModel) {
    val cfg = s.setup
    var choose by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val count = cfg.capacity*2
    val custom = cfg.preset == null
    Screen {
        Header(when {
            cfg.continuing && s.session?.tieBreak == true -> "Final turu"
            cfg.continuing -> "Yeni tur"
            cfg.tournament -> "Yeni Turnuva"
            else -> "Yeni Oyun"
        }, vm::back)
        if (!cfg.continuing) {
            Caption("Oyuncular", modifier=Modifier.fillMaxWidth())
            Gap(6)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(2) { i ->
                    Field(cfg.names[i],(i+1).toString()+". oyuncu",Modifier.weight(1f),team(i)) { value ->
                        vm.edit(cfg.copy(names = cfg.names.toMutableList().apply { set(i,value.take(20)) }))
                    }
                }
            }
            Label("Kişi başına")
            BoxCard(pad=13) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Bütçe",Modifier.weight(1f),color=Paper,fontWeight=FontWeight.Bold)
                    Stepper(cfg.budget,1,999,"Bütçe") { vm.edit(cfg.copy(budget=it)) }
                }
                Gap(10)
                HorizontalDivider(color=Edge)
                Gap(10)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Kontenjan",Modifier.weight(1f),color=Paper,fontWeight=FontWeight.Bold)
                    Stepper(cfg.capacity,1,10,"Kontenjan") { vm.edit(cfg.copy(capacity=it)) }
                }
            }
        } else {
            BoxCard {
                Text(cfg.names.joinToString("  •  "), color=Paper,fontWeight=FontWeight.Bold)
                Hint("Kişi başı " + cfg.budget + " puan ve " + cfg.capacity + " kontenjan")
            }
        }
        Label("Kategori")
        BoxCard(Modifier.clickable { choose=true },border=Gold.copy(.5f),bg=Gold.copy(.07f)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Caption(s.categories.size.toString() + " hazır kategori", Gold)
                    Gap(4)
                    Text(cfg.preset?.title ?: "Hazır kategori seç", color=Paper, fontSize=18.sp,fontWeight=FontWeight.Bold)
                }
                Mark(Glyph.Next,Gold)
            }
        }
        Gap(8)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Action("Rastgele",Modifier.weight(1f),Lilac,Glyph.Dice,enabled=s.categories.isNotEmpty(),dark=true) {
                s.categories.filter { it != cfg.preset }.randomOrNull()?.let {
                    vm.edit(cfg.copy(preset=it, manual=""))
                }
            }
            Action("Kendin yaz",Modifier.weight(1.12f),if(custom) Gold else Paper,Glyph.Edit,dark=true) {
                vm.edit(cfg.copy(preset=null))
            }
        }
        if (custom) {
            Gap(8)
            Field(cfg.title,"Kategori adı",Modifier.fillMaxWidth()) { vm.edit(cfg.copy(title=it.take(100))) }
            Gap(8)
            Field(cfg.manual,"Her satıra bir seçenek",Modifier.fillMaxWidth(),lines=7) {
                vm.edit(cfg.copy(manual=it.take(9000)))
            }
            Gap(6)
            val manualCount = cfg.manual.lines().map { it.key() }.distinct().count { it.isNotEmpty() }
            Hint("Girilen farklı seçenek sayısı $manualCount / $count. " +
                if (s.options.endpoint.isBlank()) "Çevrimdışı modda en az $count seçenek yaz. Listeyi oyun başlamadan karıştıracağız."
                else "Yapay zekânın havuzu oluşturması için listeyi boş bırak.")
        }
        Gap(20)
        Hint("2 oyuncu    •    $count gizli ürün")
        Gap(10)
        Action(if(cfg.tournament) "Turu Başlat" else "Oyunu Başlat",icon=Glyph.Play) {
            if (!cfg.continuing && s.session != null) confirm = true else vm.start()
        }
    }
    if (choose) SelectCategory(s.categories,cfg.preset,{choose=false}) {
        vm.edit(cfg.copy(preset=it,manual=""))
        choose=false
    }
    if (confirm) Confirm("Yeni oyun başlasın mı?", "Devam eden oyun kapanacak. Tamamlanan turlar geçmişte kalacak.",
        "Yeni oyuna geç", {confirm=false},vm::start)
}

@Composable
fun Settings(s: MuzayedeState, vm: MuzayedeViewModel) {
    var audio by rememberSaveable { mutableStateOf(s.options.audio) }
    var endpoint by rememberSaveable { mutableStateOf(s.options.endpoint) }
    Screen {
        Header("Ayarlar", vm::back)
        BoxCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mark(if(audio) Glyph.Sound else Glyph.Mute,Gold)
                Spacer(Modifier.width(12.dp))
                Text("Tokmak sesi",Modifier.weight(1f),color=Paper,fontWeight=FontWeight.Bold)
                Switch(audio,{ audio=it })
            }
        }
        Label("Moderatör")
        BoxCard {
            Text(if(endpoint.isBlank()) "Çevrimdışı mod" else "Yapay zekâ bağlantısı",color=Green,fontWeight=FontWeight.Bold)
            Gap(8)
            Hint("Adres boşken hazır kategoriler ve otomatik jüri cihazda çalışır. Bağlantı kurulamazsa yerel jüri devreye girer.")
            Gap(12)
            Field(endpoint,"HTTPS sunucu adresi",Modifier.fillMaxWidth()) { endpoint=it.take(300) }
            Gap(10)
            Hint("Yalnızca güvendiğin bir Müzayede sunucusu kullan. API anahtarını buraya yazma. Bağlanırsan kategori, ölçütler ve isimsiz kadrolar sunucuya gönderilir.")
        }
        Gap(20)
        Action("Kaydet",icon=Glyph.Check) { vm.saveOptions(Options(audio,endpoint.trim())) }
        Gap(24)
        Caption("Müzayede   ·   1.0.0")
    }
}

@Composable
fun Rules(vm: MuzayedeViewModel) = Screen {
    Header("Oyun Kuralları", vm::back)
    val rules = listOf(
        "Kadronu kur" to "Bir telefonu sırayla kullanın. Herkes aynı bütçe ve kontenjanla başlar. Ürün sayısı iki oyuncunun toplam kontenjanı kadardır. Sıralama baştan belirlenir ve değişmez.",
        "Sırayla teklif ver" to "İlk ürüne kimin başlayacağı kurayla belirlenir. Her üründe başlama hakkı el değiştirir. En az 1 puanla aç, sonraki teklifi en az 1 artır. Kalan bütçenden fazlasını veremezsin.",
        "Satışı onayla" to "İlk tekliften itibaren SAT düğmesi açılır. Sıradaki oyuncu artırmak istemezse SAT’a dokunur. Ürün en yüksek teklifi verene gider. Sadece onun bütçesi, satış anında azalır.",
        "Kontenjan dolunca" to "İlk kadro tamamlandığı anda kalan tüm ürünler rakibe ücretsiz gider. Bu kural bütçeye bakılmadan önce uygulanır.",
        "Bütçen avantajın" to "İkinizde de yer varsa ve birinizin puanı biterse puanı kalan oyuncu her ürünü 1 puana alabilir ya da rakibine bedava verebilir. İkinizde de puan kalmazsa birlikte ücretsiz dağıtın.",
        "Jüri ve turnuva" to "Jüri yalnızca tamamlanan kadroları kategoriye özel ölçütlerle 100 üzerinden değerlendirir. Bütçe, fiyat ve önceki sonuçlar etkisizdir. Turnuvada galibiyet 1 puan, beraberlik 0 puandır. Seriyi eşit bitirirseniz final turu açabilirsiniz."
    )
    rules.forEachIndexed { i, (name,body) ->
        BoxCard {
            Text((i+1).toString()+".  "+name, color = Gold, fontWeight = FontWeight.ExtraBold,fontSize=18.sp)
            Gap(6)
            Hint(body)
        }
        Gap(10)
    }
    Action("Anladım",icon=Glyph.Check,onClick=vm::back)
}
