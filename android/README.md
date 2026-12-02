# MEKOTEK GÖZ — Android

MEKOTEK GÖZ, fabrikalardaki makine ve parçaları telefon kamerasıyla tanıyan,
çevrimdışı çalışan görsel varlık ve üretim takip uygulamasıdır. Arayüz; MEKOTEK
logosundaki antrasit ve altın sarısı renklerinden türetilmiş, turkuaz, mavi,
turuncu ve yeşil destek renkleriyle hareketlendirilmiştir.

## İş akışı

1. **Önce makine:** Kamera açılır, makinenin fotoğrafı çekilir; ad, kod, hat/konum,
   açıklama ve notlar girilir.
2. **Sonra parçalar:** Makine detayından parça eklenir. Parçanın fotoğrafı,
   kodu, kullanım yeri, bakım bilgisi ve kritiklik seviyesi kaydedilir.
3. **Örnekleri çoğaltın:** Her makine ve parça için farklı açı ve ışıkta 3–5
   eğitim fotoğrafı önerilir.
4. **Tanıma:** Canlı tanıma ekranında nesne kameraya gösterilir. Uygulama yerel
   görsel parmak izlerini karşılaştırır; kayıt adı, benzerlik, kullanıldığı
   makine, parça kodu, kullanım ve bakım bilgisini gösterir.
5. **Üretim kontrolü:** Tanıma sonucundan ürün/seri no, Uygun / Kontrol gerekli /
   Uygunsuz durumu ve operatör notu kaydedilir. Kayıtlar ürün bazında listelenir
   ve CSV olarak dışa aktarılır.

## Teknik özellikler

- Android 7.0 (API 24) ve üzeri; telefonlarda dikey kullanım.
- Camera2 API, otomatik netleme, flaş/torch, dokunmatik odak akışı ve kare
  içi yönlendirme.
- Tamamen cihaz üzerinde çalışan görsel eşleştirme: renk dağılımı, uzamsal renk,
  HOG kenar yapısı, yerel ikili doku (LBP) ve algısal özet.
- SQLite veri tabanı; `machine -> part -> sample` ilişkisi ve üretim kontrol
  kayıtları.
- Fotoğraf ve özellik verileri uygulamanın özel alanında saklanır. İnternet
  izni yoktur; görüntüler sunucuya gönderilmez.
- ZIP yedekleme/geri yükleme, CSV üretim raporu, arama, makine/parça detayı,
  eğitim fotoğrafı yönetimi, eşik ayarı ve animasyonlu vektör ikonlar.

## Derleme

Python 3, Node/npm ve Java erişimi olan bir ortamda:

```bash
python android/tools/bootstrap_tools.py
python android/build_apk.py
```

Hazır bir toolchain varsa:

```bash
python android/build_apk.py \
  --tools-dir /yol/toolchain \
  --java /yol/java-runtime/bin/java
```

Çıktı:

```text
android/dist/MekotekGoz-1.0.0.apk
```

`toolchain` klasöründe `aapt2`, `android-29.jar` (aapt2 bağlantı kaynakları),
`android-35.jar` (derleme), `dx.jar`, `tools.jar` ve `apksigner.jar`
bulunmalıdır. İmza anahtarı ilk derlemede `android/.build` altında üretilir.
Kalıcı dağıtım için aynı anahtarın yedeklenmesi önemlidir.

## Dizinler

```text
app/src/main/java/com/mekotek/goz/
  MainActivity.java          Panel, makine/parça yönetimi, kontrol ve raporlar
  CameraController.java      Ortak Camera2 kontrolü
  CameraActivity.java        Veri seti fotoğraf çekimi ve önizleme
  RecognitionActivity.java   Canlı tanıma ve üretim kontrolü kaydı
  Vision.java                Çevrimdışı görsel parmak izi ve eşleştirme
  Db.java                    SQLite veri katmanı
  DatasetExporter.java       ZIP yedekleme ve CSV raporu
  Ui.java / IconView.java    Tasarım sistemi ve hareketli vektör ikonlar
  ImageTools.java            EXIF, JPEG, küçük resim ve dosya işlemleri
```

## Not

Tanıma, kontrollü üretim ortamında aynı varlıkların benzer açı ve ışıkta
fotoğraflanması için optimize edilmiştir. Benzer parçalarda en az 3–5 örnek,
sade arka plan ve benzer çekim mesafesi kullanılması yanlış eşleşmeyi azaltır.
Tanınmayan görüntülerde uygulama düşük güvenli sonucu "Emin değilim" olarak
işaretler; yanlış kaydı kesin sonuç gibi göstermez.