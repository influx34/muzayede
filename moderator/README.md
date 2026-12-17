# İsteğe bağlı yapay zekâ moderatörü

Adres alanı boşken oyun hiçbir model isteği göndermez. Hazır kategorilerin havuzları ve jüri cihazda çalışır. Kendi başlığın için çevrimdışı oynarken en az iki oyuncunun toplam kontenjanı kadar benzersiz seçenek yaz.

## Sunucuyu çalıştırma

Bu örnek ek paket gerektirmez. Node.js 22 veya daha yeni bir sürüm kullan. Aşağıdaki komutları `moderator` klasöründe çalıştır.

1. Sunucu ortamında `MODEL_URL`, `MODEL_NAME` ve `MODEL_KEY` değerlerini tanımla. İlki model sağlayıcısının HTTPS sohbet tamamlama uç noktasının **tam adresi**, ikincisi model kimliği, üçüncüsü sağlayıcının erişim anahtarıdır. Anahtarı yalnızca sunucunun gizli değer yöneticisinden ver. Uygulamaya veya depoya ekleme.
2. `node server.test.mjs` komutuyla yerel ve ücretsiz sözleşme testlerini çalıştır. Bu testler örnek model yanıtları kullanır.
3. `node server.mjs` komutunu çalıştır. Süreç sadece `127.0.0.1:8787` üzerinden dinler.
4. Geçerli TLS sertifikalı, erişimi sınırlandırılmış bir ağ geçidinde `/plan` ve `/judge` yollarını bu yerel porta yönlendir. Örneğin sunucuya yalnızca kendi özel ağından erişim ver. İstemcinin bağlanacağı HTTPS temel adresini oyunun ayarlarına yaz. Örnek adres `https://oyun.example.org` biçimindedir.

Örnek sunucu, sohbet mesajlarıyla JSON nesnesi üreten bir HTTP hizmeti bekler. İstek gövdesinde `model`, `messages`, `temperature`, `max_tokens` ve `response_format` alanlarını kullanır. Yanıtı `choices[0].message.content` içindeki JSON metninden okur. Sağlayıcın farklı bir şema kullanıyorsa `server.mjs` içindeki `chatModel` işlevini değiştir. Mobil istemci aynı kalabilir.

**Erişim ve maliyet**
Bu örnekte hesap girişi yoktur. Sunucuyu herkese açık ve korumasız bir adreste çalıştırma. Sunucunun tüm kullanıcılar için ortak sınırı dakikada 8, UTC günü başına 200 model çağrısıdır. Sayaçlar bellekte tutulur ve süreç yeniden başladığında sıfırlanır. Ücretli kullanım için sağlayıcı tarafında da harcama sınırı uygula. İstek gövdelerini günlüklerden uzak tut.

## Mobil istemci sözleşmesi

Her iki yol UTF-8 JSON gövdeli POST istekleri alır. Başarı yanıtı HTTP 200 ve `application/json` içerik türündedir.

### Havuz oluşturma

`/plan` isteği yalnızca başlık ve aday sayısı içerir.

```json
{"title":"Kahvaltı menüsü","count":4}
```

Yanıttaki dört liste sırasıyla popüler, orta düzey, beklenmedik ve absürt seçenekleri tutar. Bu bilgi oyunculara gösterilmez. Listelerin boyutları arasında en fazla bir fark olabilir. Dört ölçütün ağırlıkları toplamı 100 olmalıdır.

```json
{
  "groups":[["Menemen"],["Beyaz peynir"],["Tarhana çorbası"],["Kokoreç"]],
  "criteria":[
    {"name":"Kahvaltıya uygunluk","weight":30},
    {"name":"Lezzet","weight":30},
    {"name":"Çeşitlilik","weight":20},
    {"name":"Menü bütünlüğü","weight":20}
  ]
}
```

Uygulama önceki seçimleri paylaşmadan tekrarları azaltmak için bazen ek aday ister. Yerel seçici tam kontenjan kadar ürünü tur başlamadan belirler. Hazır kategorilerde yerleşik ölçütler korunur. Elle yazılmış seçenekler varsa havuz için model çağrısı yapılmaz.

### Jüri

`/judge` isteği sadece başlık, ölçütler ve iki anonim kadro içerir. Oyuncu adları, bütçe, alış fiyatı ve geçmiş gönderilmez. Seçenekler ve iki kadro tutarlı bir sıraya sokulur. Modelin yanıtı telefonda tekrar doğru oyuncularla eşleştirilir. Elle yazılmış seçenekler de çevrimiçi finalde gönderileceğinden hassas bilgi kullanma.

```json
{
  "title":"Kahvaltı menüsü",
  "criteria":[
    {"name":"Kahvaltıya uygunluk","weight":30},
    {"name":"Lezzet","weight":30},
    {"name":"Çeşitlilik","weight":20},
    {"name":"Menü bütünlüğü","weight":20}
  ],
  "rosters":[["Beyaz peynir","Menemen"],["Kokoreç","Tarhana çorbası"]]
}
```

İki değerlendirmenin ve puanların sırası istekteki kadrolar ve ölçütlerle aynı olmalıdır. Uygulama puan aralıklarını denetler, toplamları kendisi hesaplar ve kazananı belirler.

```json
{"reviews":[
  {"scores":[29,27,16,17],"strength":"Menemen sofrayı taşıyor.","weakness":"Bir içecek iyi giderdi.","comment":"Jüri ekmeği kaptı bile!"},
  {"scores":[16,18,13,9],"strength":"Çorba iç ısıtıyor.","weakness":"İki ağır seçim kahvaltı dengesini bozdu.","comment":"Sabahın sekizinde gece büfesi açtık!"}
]}
```

İstemci bağlantı hatası, zaman aşımı veya geçersiz yanıtta hazır havuza ve yerel jüriye döner. Sadece başlık girilmiş özel bir tur için yeterli yerel seçenek yoksa oyuncudan liste istenir. Yerel jüri hazır seçeneklerin içerik profillerini, çeşitliliği ve uyumu ölçüt ağırlıklarıyla birleştirir. Elle yazılan seçeneklerde içerik profili olmadığı için başlık ve sözcük özelliklerini kullanan basit bir dil oyunu uygular. Bu sonuçların kaynağı finalde belirtilir.
