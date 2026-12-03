# SpectraS — Google Play Store Yayınlama & ASO Rehberi

Bu klasördeki tüm dosyalar **Google Play Console** yüklemesi için yüksek dönüşüm odaklı (ASO + yerelleştirilmiş vitrin görselleri) eksiksiz olarak hazırlanmıştır.

---

## 1. Hazır Teknik & Görsel Dosyalar
- **Paket Adı (`applicationId`):** `com.alisamilaytekin.spectras`
- **Hedef Android Sürümü:** `targetSdk = 36` (Android 16 — Google Play 2026 zorunluluğu karşılandı)
- **Play Store Paketi (`.aab`):** GitHub Releases (`v5.0`) sayfasındaki **`SpectraS-playstore.aab`** dosyası
- **Uygulama İkonu (`512 × 512 px`):** `play-store/icon-512x512.png`
- **Özellik Grafiği (`1024 × 500 px`):** `play-store/feature-graphic-1024x500.png`
- **İngilizce Ekran Görüntüleri (`1080 × 1920 px`, 6 kart):** `play-store/screenshots/en/01..06.png`
- **Türkçe Ekran Görüntüleri (`1080 × 1920 px`, 6 kart):** `play-store/screenshots/tr/01..06.png`
- **Gizlilik Politikası Sayfası:** `docs/privacy-policy.html`

### 6 Kartlık Ekran Görüntüsü Sıralaması (Play Console'a Sırayla Yükleyin)
1. **`01-hero-color-swap.png`** — Öncesi/Sonrası Kırmızı Gül → Mor Gül (*"Dokun, İstediğin Rengi Değiştir · Ten Rengi Bozulmaz"*)
2. **`02-continuous-color-table.png`** — Kesintisiz 2D Renk Tablosu ile 360° Canlı Renk Geçişi
3. **`03-real-world-uses.png`** — Günlük Kullanım: Elbise & Kıyafet, Araba Rengi, Çiçek & Doğa
4. **`04-photo-studio-mixer.png`** — Dahili Fotoğraf Stüdyosu & 12 Bantlı Renk Mikseri
5. **`05-film-looks-3-modes.png`** — 26 Hazır Film Filtresi (Portra 400, Kodak Gold) & 3 Çekim Modu
6. **`06-ir-lab-pro-raw.png`** — Pro & Kızılötesi (IR Lab), Canlı R↔B Takas, RAW DNG & %100 Gizlilik

---

## 2. Mağaza Metinleri (ASO Optimize — Kopyala-Yapıştır)

### İngilizce (Varsayılan — Global)
- **App Name (`29/30` karakter):**
  `SpectraS: Color Changer & Cam`
- **Short Description (`79/80` karakter):**
  `Tap any color to change it live! 2D color table, photo studio, 26 film & IR RAW`
- **Full Description:**
  > **Tap any color in real life—or in any photo—and transform it smoothly into any shade you imagine, while keeping skin tones 100% natural.**
  >
  > **SpectraS** is a real-time **Live Color Changer Camera & Photo Editor Studio** powered by a precision GPU color engine. Change the color of **outfits, dresses, cars, flowers, eyes, hair, or landscapes** live in your camera viewfinder or on any gallery photo—with zero edge halos, zero subscriptions, and zero cloud uploads.
  >
  > **WHY USERS LOVE SPECTRAS**
  > • **Live Color Swap Mode (Tap & Recolor):** Point your camera, tap any object, and glide your finger across the **Continuous 2D Color Table** to shift its hue and tone smoothly in real time—or turn just that object black & white with 1 tap.
  > • **Skin Tones Stay Natural:** Precision narrow/balanced/wide hue isolation replaces only the exact color you pick without turning hands or faces unnatural.
  > • **Built-in Photo Editor Studio:** Edit any photo from your gallery with the exact same live GPU engine, press-and-hold Original compare, 12-band HSL Color Mixer, and full-resolution export.
  > • **3 Dedicated Shooting Modes:** Switch effortlessly between **Live Color Swap**, **Aesthetic & Filters** (crisp portraits & film looks), and **Pro & IR Lab** (full manual controls, 590nm–850nm infrared profiles, 1-tap R↔B swap & RAW DNG).
  > • **26 Built-in Film & Creative Presets:** Instant Portra 400, Kodak Gold, Rose Gold, Classic Cuban, Aerochrome IR, IR 590nm Gold (R↔B), 665nm False Color, 720nm/850nm B&W IR, Teal & Orange, and Cyberpunk Neon.
  > • **True Pro Camera Controls:** Universal RAW (DNG) + JPEG capture, Spot White Balance, Kelvin & Tint, Exposure EV, AE-L Lock, 5-mode Live RGB & Spectrum Histogram, Highlight Zebra, Focus Peaking, Horizon Level, Flash/Torch, and Front/Rear Cameras.
  > • **100% Private, Offline & Ad-Free:** No accounts, no tracking, no watermarks, no cloud uploads. Full support in 13 global languages.

### Türkçe (Türkçe Mağaza Kaydı)
- **Uygulama Adı (`29/30` karakter):**
  `SpectraS: Renk Değiştir & Kam`
- **Kısa Açıklama (`79/80` karakter):**
  `Dokun, canlı renk değiştir! Kesintisiz renk tablosu, foto stüdyo, film & IR RAW`
- **Tam Açıklama:**
  > **Kameradaki veya galerindeki herhangi bir renge dokun; ten rengini hiç bozmadan saniyeler içinde hayalindeki renge dönüştür!**
  >
  > **SpectraS**, profesyonel GPU renk motoruyla çalışan **Canlı Renk Değiştirme Kamerası ve Fotoğraf Stüdyosu**dur. **Elbise ve kıyafet rengi, araba rengi, çiçek, doğa, saç veya göz rengini** ister çekim anında canlı kamerada, ister galerindeki fotoğraflarda kenar halesi olmadan anında değiştirebilirsin.
  >
  > **ÖNE ÇIKAN ÖZELLİKLER**
  > • **Canlı Renk Değiştir Modu & Kesintisiz 2D Renk Tablosu:** Kamerayı tut, objeye tek dokunuşla kilitlen ve parmağını **kesintisiz renk tablosunda** gezdirerek 360° tüm renkler ile açık/koyu tonlar arasında akıcı geçiş yap; istersen tek dokunuşla sadece o objeyi Siyah-Beyaz yap.
  > • **Ten Rengi Doğal Kalır:** Dar / Dengeli / Geniş hassas renk izolasyonu sayesinde gülün veya elbisenin rengi değişirken eller ve yüz tamamen doğal kalır.
  > • **Dahili Fotoğraf Düzenleme Stüdyosu:** Galerindeki tüm fotoğrafları aynı canlı motorla düzenle, 12 bantlı Renk Mikseri ve 360° pipetle ince ayar yap, basılı tutarak Orijinal ile karşılaştır ve tam çözünürlükte kaydet/paylaş.
  > • **3 Özel Çekim Modu:** **Canlı Renk Değiştir**, **Estetik & Filtre** (net portre ve film görünümleri) ve **Pro & Kızılötesi (IR)** (tam manuel kontrol, 590nm–850nm IR profilleri, tek tuş R↔B takas & RAW DNG) arasında tek tıkla geç.
  > • **26 Hazır Film & Kızılötesi Filtresi:** Portra 400, Kodak Gold, Rose Gold, Classic Cuban, Aerochrome IR, IR 590nm Altın (R↔B), 665nm Yapay Renk, 720nm/850nm S&B IR, Teal & Orange ve Cyberpunk Neon.
  > • **Gerçek Pro Kamera Araçları:** Evrensel RAW (DNG) + JPEG çekim, Noktasal Beyaz Dengesi, Kelvin & Ton, Pozlama (EV), Işık Kilidi (AE-L), 5 modlu canlı RGB & Spektrum Histogramı, Zebra, Odak Vurgulama, Su Terazisi ve Ön/Arka Kamera.
  > • **%100 Çevrimdışı, Gizli ve Ücretsiz:** Hesap yok, filigran yok, veri toplama yok, bulut yüklemesi yok. 13 küresel dil desteği sunar.

---

## 3. Gizlilik Politikası Linki
- Yayında olan adres:
  `https://alisamilaytekin.github.io/infrared-photography-app/privacy-policy.html`
- Google Play Console → **App content → Privacy policy** alanına yapıştırın.

---

## 4. Veri Güvenliği (Data Safety) Formu Yanıtları
- **"Does your app collect or share any of the required user data types?"** → **No (Hayır)**
- **Category:** Photography (Fotoğrafçılık)
- **Content Rating (IARC):** Tüm yaş grupları (PEGI 3 / Everyone)

## 5. Kapalı Test & Yayınlama Adımları (Bireysel Hesap)
1. **Testing → Closed testing** bölümünden yeni sürüm oluşturup `SpectraS-playstore.aab` dosyasını yükleyin.
2. **Main store listing** bölümüne İngilizce (Default) metinleri, `feature-graphic-1024x500.png` ve `screenshots/en/01..06.png` görsellerini yükleyin.
3. **Manage translations → Turkish (tr-TR)** ekleyip Türkçe metinleri ve `screenshots/tr/01..06.png` görsellerini yükleyin.
4. En az **12 test kullanıcısının** 14 gün kesintisiz testi sonrası **Production** başvurusunu gönderin.
