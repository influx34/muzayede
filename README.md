# Müzayede

**Tek telefon, iki oyuncu, gizli bir havuz.** Menemen için son puanını harcar mısın? Bütçen biterse rakibin sıradaki kokoreci sana ücretsiz verebilir.

[**Android APK’sını indir**](https://github.com/influx34/muzayede/releases/latest/download/Muzayede-Android-debug.apk) · [Sürüm bilgileri](https://github.com/influx34/muzayede/releases) · [İsteğe bağlı moderatör](moderator/README.md)

<p align="center">
<img src="docs/menu.png" width="31%" alt="Müzayede ana menüsü">
<img src="docs/teklif.png" width="31%" alt="Teklif sırası ve iki oyuncunun kadroları">
<img src="docs/juri.png" width="31%" alt="Kupa ve jüri puanları">
</p>

## Telefona kurulum

Android 8.0 veya daha yeni bir telefonda APK’yı indirip aç. Android sorarsa indirmeyi yaptığın uygulamaya bu dosyayı kurma izni ver. Kurulumdan sonra bu izni kapatabilirsin. Bu ilk dağıtım Android debug anahtarıyla imzalanmıştır. Mağaza sürümü değildir.

## Oyun

1. **Yeni Oyun** ile oyuncuların adlarını, kişi başı bütçeyi ve kontenjanı ayarla. Başlangıç değerleri 20 puan ve 5 yer. Bütçe 1–999, kontenjan 1–10 arasında değişir.
2. Hazır listeden bir kategori seç, **Rastgele** düğmesine dokun veya **Kendin yaz** ile kendi kategorini oluştur. Çevrimdışı özel oyunda her satıra bir seçenek yaz. Her iki kadroyu dolduracak kadar farklı seçenek gerekir.
3. İlk oyuncuyu kura belirler. Her yeni üründe açılış hakkı el değiştirir. Teklifler en az 1 puan artar. İlk teklifin ardından **SAT** açılır. Satış gerçekleşince yalnız kazanan ödeme yapar.
4. İki kadroda da yer varken bir oyuncunun bütçesi biterse rakibi sıradaki ürünü 1 puana alabilir veya ücretsiz verebilir. İki bütçe de sıfırsa ürünleri ortak kararla dağıtın.
5. **Bir kadro dolar dolmaz** kalan her şey otomatik olarak karşı tarafa ücretsiz gider. Bu kural bütçe kuralından önce uygulanır. Her ürün sırayla açılır ve oyuncunun boş yerine kayar. Aktarım için düğmeye basman gerekmez.
6. Jüri iki kadroyu 100 üzerinden karşılaştırır. Final ekranında oyuncuların puanlarını, kadrolarını ve yorumlarını görebilir, sistem paylaşım menüsünden sonucu paylaşabilirsin.

**Yeni Turnuva** bölümünde her galibiyet 1 puan getirir. Beraberlikte puan yazılmaz. Seriyi tur sırasında bitirirsen yalnız tamamlanan turlar sayılır. Eşitlikte istersen ek final turu açabilirsin. Geçmişte bölüm bölüm maçlara ve turnuvalara ulaşabilirsin.

## İçerik ve jüri

105 hazır kategoride 32’şer seçenek bulunur. Her oyunun başında toplam kontenjan kadar ürün belirlenir. Tekrar oynarken bir önceki havuzda bulunmayan seçenekler önceliklidir. Oyun sırasında havuz değişmez.

Varsayılan jüri çevrimdışıdır. Kategorinin dört ölçütünün ağırlıkları 100 eder. Hazır oyunlarda seçenek profilleri, çeşitlilik ve uyum gibi özellikler kullanılır. Elle yazılan listelerde otomatik jüri konuyla sözcük ortaklığına, farklı kelimelere, seslere ve başlangıçlara bakar. Bu puanlar bir oyun kuralıdır. Harcamalar, kalan bütçeler ve eski galibiyetler jüriye verilmez.

İsteğe bağlı çevrimiçi hizmet için [sunucu kılavuzuna](moderator/README.md) bak. Sunucu adresi boşken oyun hiçbir model isteği yapmaz. Adres girildiğinde havuz için kategori adı ve adet, final için kategori, ölçütler ve isimsiz kadrolar gönderilir. Anahtar sunucuda kalır. Hazır kategoriler ve otomatik jüri bağlantı kesildiğinde de çalışır.

## Kayıt ve gizlilik

SQLite etkin oyunu, açık teklifleri, havuzu, sonuçları ve turnuvaları yerelde tutar. Ses ayarı ve isteğe bağlı sunucu adresi DataStore’da saklanır. Uygulama tekrar açıldığında yarım kalan oyuna döner. Uygulama verilerini temizlemek yerel kayıtları siler. Özel bir hesap gerekmez. Ağ erişimi isteğe bağlı moderatör içindir.

## Derleme ve test

Android Studio ile proje kökünü aç veya JDK 17, Android SDK Platform 35 ve Build Tools 35.0.0 kullan. SDK yolunu `ANDROID_HOME` ile ya da yerel `local.properties` içindeki `sdk.dir` değeriyle tanımla. Windows PowerShell için komutlar aşağıda. macOS ve Linux’ta `.\gradlew.bat` yerine `./gradlew` kullan.

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug lintDebug
.\gradlew.bat connectedDebugAndroidTest
.\gradlew.bat assembleRelease
node moderator/server.test.mjs
```

Cihaz testlerini boş bir test emülatöründe çalıştır. Bu testler oyun ve turnuva kaydı oluşturur. Sunucu testleri Node.js 22 ve üzeriyle yerel örnek yanıtlar kullanır. Gerçek model hesabı gerekmez.

- Debug APK dosyası `app/build/outputs/apk/debug/app-debug.apk` altında oluşur.
- `app/src/main/java/tr/muzayede/engine` Android’den bağımsız kuralları ve turnuvayı içerir.
- `judge` yerel puanlama ve HTTPS istemcisini, `data` kalıcı kayıtları, `ui` Compose ekranlarıyla ViewModel ve StateFlow bağlantısını içerir.
- `app/src/main/assets/categories.json` hazır kategori listesidir.
- `app/src/test` oyun kuralları, 1.000 rastgele oyun, turnuva, kayıt, moderatör ve katalog testlerini içerir. `app/src/androidTest` cihazdaki SQLite ve Compose akışlarını sınar.

## İmzalı release oluşturma

Android Studio’da **Build → Generate Signed Bundle / APK → APK** yoluyla kendine ait bir anahtar oluştur. Anahtar dosyasını ve parolaları özel tut. Komut satırında imzalama için proje kökünde Git tarafından yok sayılan `keystore.properties` dosyasını oluştur.

```properties
storeFile=C:/imzalar/muzayede.jks
storePassword=YEREL_DEGER
keyAlias=muzayede
keyPassword=YEREL_DEGER
```

`.\gradlew.bat assembleRelease` bu dosya varsa imzalı APK üretir. Dosya olmadan `app/build/outputs/apk/release/app-release-unsigned.apk` üretilir. Güncelleme için aynı imza gerekir. Farklı imzalı bir sürüme geçmek için kurulu uygulamayı kaldırırsan cihazdaki kayıtlar da silinir.
