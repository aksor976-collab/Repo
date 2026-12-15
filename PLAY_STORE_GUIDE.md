# Google Play Console Yayınlama Rehberi — USB Tools Pro (v1.0.0)

Bu rehber, **USB Tools Pro** uygulamasını Google Play Console ve Google AdMob politikalarına %100 uygun şekilde yayına almanız için gereken tüm adımları içerir.

---

## Adım 1: Google Play Console & AdMob Hesapları
1. **Google Play Console** (`play.google.com/console`) adresinden geliştirici hesabı açın (tek seferlik \$25).
2. **Google AdMob** (`admob.google.com`) adresinden ücretsiz hesap açın → **Uygulamalar → Uygulama Ekle → Android** seçin.
3. AdMob size 1 adet **App ID** ve 3 adet **Reklam Birimi ID'si** (Banner, Interstitial, Rewarded) verecektir.

> **Önemli Kural:** Geliştirme ve test süresince yalnızca projedeki **resmi Google Test ID'lerini** (`ca-app-pub-3940256099942544/...`) kullanın. Kendi gerçek reklamlarınıza tıklamak AdMob hesabının askıya alınmasına yol açar. Gerçek ID'leri yalnızca Play Store'a `.aab` yüklemeden hemen önce değiştirin.

---

## Adım 2: Release `.aab` (Android App Bundle) Üretme
Google Play artık `.apk` yerine **`.aab`** ister. Projeyi (`USBTools-source.zip` içindeki Gradle projesi) Android Studio'da açın:
1. **Build → Generate Signed App Bundle / APK → Android App Bundle (`.aab`)** seçin.
2. Yeni bir **Upload Keystore (`.jks`)** oluşturun ve şifresini güvenli bir yerde saklayın (**asla kaybetmeyin!**).
3. `release` seçeneğiyle derleyin → `app/release/app-release.aab` dosyası oluşacaktır.

---

## Adım 3: Play Console'da Uygulama Oluşturma & Mağaza Girişi
Play Console → **Uygulama Oluştur**:
- **Uygulama Adı:** `USB Tools Pro: OTG Disk & ISO`
- **Varsayılan Dil:** Türkçe (veya İngilizce)
- **Uygulama / Oyun:** Uygulama
- **Ücretsiz / Ücretli:** Ücretsiz

### Hazır Mağaza Metinleri (Kopyala-Yapıştır)
- **Kısa Açıklama (TR — max 80 karakter):**
  `Root olmadan USB OTG biçimlendir, ISO yazdır, sahte USB test et ve yönet.`
- **Short Description (EN — max 80 chars):**
  `Rootless USB OTG formatter, ISO writer, Fake Flash tester & partition wizard.`
- **Tam Açıklama (TR):**
  `USB Tools Pro, Android cihazınızda root gerektirmeden USB OTG belleklerinizi yönetmenizi sağlayan kapsamlı bir disk ve tanılama aracıdır. Özellikler: FAT32 biçimlendirme, MBR/GPT Partition Wizard, Bootable ISO/IMG yazıcı, H2testw Sahte USB Kapasite Testi, Hız Testi (Benchmark), Bozuk Blok Kontrolü, Ham Hex Görüntüleyici, RAW Dosya Kurtarma, AES-256 Şifreli Kasa ve PS2/PS3 oyun araçları.`

### Gerekli Görseller
- **Uygulama İkonu:** 512x512 px PNG
- **Özellik Grafiği (Feature Graphic):** 1024x500 px PNG
- **Ekran Görüntüleri:** En az 2 adet telefon ekran görüntüsü (1080x1920)

---

## Adım 4: Politika, Gizlilik ve Veri Güvenliği (Zorunlu Formlar)
Play Console sol menü → **Uygulama İçeriği (App Content)**:
1. **Gizlilik Politikası:** Projedeki `PRIVACY_POLICY.md` metnini ücretsiz bir **Google Sites** veya **GitHub Pages** sayfasına koyup linkini buraya yapıştırın.
2. **Reklamlar:** *"Evet, uygulamam reklam içeriyor"* seçeneğini işaretleyin.
3. **Veri Güvenliği (Data Safety):**
   - Kullanıcı dosyaları/USB verileri: **Toplanmıyor / Paylaşılmıyor**.
   - Cihaz veya diğer kimlikler (**Reklam Kimliği / Advertising ID**): **Toplanıyor** (Yalnızca *Reklamcılık / Google AdMob* amacıyla).
4. **Hedef Kitle:** 13+ veya 18+ seçin (çocuklara yönelik değildir).

---

## Adım 5: Kapalı Test (12 Kişi / 14 Gün) ve Yayına Alma
1. Sol menü → **Test → Kapalı Test (Closed Testing)** → Yeni sürüm oluştur → `app-release.aab` dosyasını yükleyin.
2. En az **12 test kullanıcısının** Gmail adresini ekleyin ve davet linkini paylaşın.
3. 14 gün boyunca test aktif kaldıktan sonra **Üretim (Production)** sekmesinden **Üretime Başvur** butonuna basarak tüm dünyaya yayınlayın!
