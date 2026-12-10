# Süreli Kilit (tek telefon sürümü): kurulum

Ebeveyn ile çocuk aynı telefonu kullanıyorsa Firebase gerekmez. Her şey o telefonda durur. Ayarlar ebeveyn şifresinin arkasındadır.

## 1. GitHub'da APK üret
1. GitHub'da **özel (private)** yeni bir depo aç, adı `sureli-kilit`.
2. Zip'i bilgisayarda aç, içindeki tüm dosyaları (gizli `.github` klasörü dahil) depoya yükle: Add file > Upload files.
3. **Actions** sekmesine gir. "APK derle" kendiliğinden çalışır (çalışmazsa soldan seç > **Run workflow**). Yaklaşık 5 dakika sürer.
4. Bitince çalıştırmanın sayfasında **Artifacts > SureliKilit-apk** dosyasını indir. Zip'in içinden `app-debug.apk` çıkar.
Derleme hata verirse hata metnini bana yapıştır.

## 2. Telefona kur
1. APK'yı telefona gönder (Drive, kablo vb.), aç, "bilinmeyen kaynaklardan kuruluma izin ver" de.
2. Uygulamayı aç, çocuğun adını ve ebeveyn şifresini yaz, Kaydet.
3. Android 13 ve üstünde önce: Ayarlar > Uygulamalar > Süreli Kilit > sağ üst ⋮ > **Kısıtlanmış ayarlara izin ver**.
4. Uygulamada "Erişilebilirlik ayarlarını aç" > **Süreli Kilit Koruma** > Aç.
5. "Silme korumasını aç" > Etkinleştir.
6. Pil ayarlarında Süreli Kilit için "Kısıtlama yok / Optimize etme" seç.

## 3. Dene
Günlük limiti 1 dk yapıp kaydet, YouTube'u aç. Bir dakika sonra kilit ekranı gelmeli. Süre dolunca şifre yazarak 15 dk daha açabilirsin.

## Bilinen sınırlar
- Telefon ortak olduğu için çocuk şifreyi öğrenirse kuralları değiştirebilir. Şifreyi paylaşma.
- Shorts algılama YouTube'un iç yapısına bağlı, güncellemede bozulabilir. Toplam süre yine çalışır.
- Tarayıcıda youtube.com tespiti Chrome, Samsung İnternet, Firefox ve Edge adres çubuğundan yapılır.
- Onaylı kanal listesi yok. YouTube Kids'in onaylı içerik modunu ve "Sadece YouTube Kids" seçeneğini kullan.
- Çocuk ileri düzeyde uğraşırsa (güvenli mod, fabrika ayarı) aşabilir. Silme koruması sıradan silmeyi engeller.
