# MultiUserPaint

MultiUserPaint, birden fazla kullanıcının aynı tuval üzerinde eş zamanlı çalışabildiği masaüstü bir resim düzenleme uygulamasıdır. Uygulama istemci-sunucu mimarisiyle çalışır ve iletişim **Java-WebSocket** kütüphanesi üzerinden WebSocket protokolü ile kurulur.

## Genel Özellikler

- Kullanıcı adı ile sunucuya bağlanma
- Paylaşılan dosyaları listede görme ve birden fazla dosyayı ayrı sekmelerde açma
- Aynı tuval üzerinde çok kullanıcılı çizim desteği
- Fırça rengi ve fırça boyutu değiştirme
- Kes-Kopyala-Yapıştır desteği
- Tuvali temizleme
- Sunucu tarafında otomatik kayıt (her 10 saniyede bir ve bağlantı kapanışında)
- Yeni boş tuval açma veya dosyadan resim yükleyip paylaşma

## Kullanılan Teknolojiler

- **Java** — uygulama dili
- **Java Swing** — masaüstü arayüz
- **Java-WebSocket 1.5.6** — WebSocket sunucu/istemci altyapısı
- **SLF4J** — loglama

## Proje Yapısı

```
src/
├── client/
│   ├── Client.java               — WebSocket bağlantı yöneticisi
│   └── PaintWebSocketClient.java — WebSocket istemci sınıfı
├── server/
│   ├── Server.java               — Sunucu başlatma giriş noktası
│   ├── PaintWebSocketServer.java — Mesaj yönlendirme ve oda yönetimi
│   └── SharedFile.java           — Sunucu taraflı canvas durumu ve otomatik kayıt
└── ui/
    ├── MainFrame.java            — Ana pencere ve mesaj işleme
    ├── CanvasPanel.java          — Tuval bileşeni
    ├── FileRoomPanel.java        — Dosya odası arayüzü
    └── LoginPanel.java           — Giriş ekranı
```

## Eclipse ile Çalıştırma

1. Eclipse açın.
2. `File > Import > Existing Projects into Workspace` yolunu izleyin.
3. Proje klasörü olarak `MultiUserPaint` klasörünü seçin.
4. Proje içe aktarıldıktan sonra `src` klasörünün source folder olarak tanındığını kontrol edin.
5. Gerekirse `Project > Clean` ile projeyi temizleyin.

### Sunucuyu Başlatma

1. `src/server/Server.java` dosyasını açın.
2. `Run As > Java Application` ile çalıştırın.
3. Sunucu varsayılan olarak `ws://localhost:5005` adresinde dinlemeye başlar.

### İstemciyi Başlatma

1. `src/ui/MainFrame.java` dosyasını açın.
2. `Run As > Java Application` ile çalıştırın.
3. Uygulama açılınca kullanıcı adınızı girin ve bağlanın.

## Kullanım

- Giriş yaptıktan sonra mevcut paylaşılmış dosyalar ana listede görünür.
- Listeden bir dosyayı çift tıklayarak ya da `Seçilene Gir` butonuyla açabilirsiniz.
- `+ Yeni Boş Tuval` ile yeni bir boş çalışma alanı oluşturabilirsiniz.
- `Dosyadan Aç` ile yerel bir resim seçip paylaşabilirsiniz.
- Tuval içinde normal çizim yapabilir, renk ve kalem boyutu değiştirebilirsiniz.
- Seçim modunu açarak bir alan seçebilir, sağ tık menüsünden `Kopyala`, `Kes` ve `Yapıştır` işlemlerini yapabilirsiniz.
- `Kaydet` butonu açık tuvali yerel bilgisayarınıza PNG olarak kaydeder.
- Sunucu tarafında dosyalar `server_records/` klasörüne otomatik olarak kaydedilir.

## Protokol Özeti

Uygulama, istemci ve sunucu arasında metin tabanlı karma bir mesaj protokolü kullanır. İki farklı format kullanılır:

- **JSON formatı** — bağlantı, dosya paylaşımı, tuval katılımı ve çizim işlemleri için
- **Pipe-delimited format** — kes, yapıştır ve temizleme işlemleri için (`MESAJ_TIPI|alan1|alan2|...`)

### Temel Akış

1. İstemci sunucuya WebSocket bağlantısı kurar.
2. `CONNECT` mesajı ile kullanıcı adı bildirilir; sunucu `OK` ve mevcut dosya listesini (`FILE_LIST`) gönderir.
3. Kullanıcı yeni dosya paylaşır (`SHARE_FILE`) veya mevcut bir dosyaya katılır (`JOIN_FILE`).
4. Sunucu `CANVAS_SYNC` ile güncel tuval durumunu gönderir, ilgili sekme açılır.
5. Çizim, kesme, yapıştırma ve temizleme işlemleri aynı dosyaya bağlı diğer istemcilere anlık olarak yayınlanır.
6. Sunucu tuvali her 10 saniyede bir ve bağlantı kapanışında otomatik olarak diske kaydeder.

### Mesajlar ve İşlemler

| Mesaj         | Format | Yön                                   | Amaç                           | Alındığında Yapılan İşlem                                                        |
| ------------- | ------ | ------------------------------------- | ------------------------------ | -------------------------------------------------------------------------------- |
| `CONNECT`     | JSON   | İstemci → Sunucu                      | Kullanıcı adı ile bağlanma     | `OK` gönderilir, mevcut dosya listesi iletilir                                   |
| `SHARE_FILE`  | JSON   | İstemci → Sunucu                      | Yeni dosya veya resim paylaşma | `SharedFile` oluşturulur, otomatik kayıt başlar, diğer istemcilere bildirilir    |
| `JOIN_FILE`   | JSON   | İstemci → Sunucu                      | Var olan bir tuvale katılma    | Güncel canvas snapshot'ı `CANVAS_SYNC` ile iletilir                              |
| `DRAW`        | JSON   | İstemci → Sunucu → Diğer istemciler   | Çizim çizgisi gönderme         | Sunucudaki canvas'a uygulanır, aynı odadaki diğer istemcilere yayılır            |
| `CUT`         | Pipe   | İstemci → Sunucu → Diğer istemciler   | Seçilen alanı silme            | Sunucudaki canvas'ta alan beyaza boyanır, diğer istemcilere iletilir             |
| `PASTE`       | Pipe   | İstemci → Sunucu → Diğer istemciler   | Kopyalanan alanı yapıştırma    | Görsel veri sunucu canvas'ına eklenir, diğer istemcilere iletilir                |
| `CLEAR`       | Pipe   | İstemci → Sunucu → Diğer istemciler   | Tuvali tamamen temizleme       | Sunucu canvas'ı sıfırlanır, işlem diğer istemcilere yayılır                      |
| `FILE_LIST`   | Pipe   | Sunucu → İstemci                      | Mevcut dosya listesi           | Dosya odası listesi güncellenir                                                   |
| `FILE_ADDED`  | Pipe   | Sunucu → İstemci                      | Yeni dosya eklendi bildirimi   | Dosya odası listesine yeni giriş eklenir                                          |
| `CANVAS_SYNC` | Pipe   | Sunucu → İstemci                      | Tuvalin tam kopyasını gönderme | İstemci ilgili sekmeyi açar ve güncel canvas görüntüsünü yükler                  |
| `OK`          | Pipe   | Sunucu → İstemci                      | Başarılı bağlantı onayı        | Durum etiketi güncellenir                                                         |
| `ERROR`       | Pipe   | Sunucu → İstemci                      | Hata bildirimi                 | Hata türüne göre kullanıcı uyarılır                                               |

### Durum Mantığı

```
Bağlanma → Dosya Listesi Alma → Dosya Seçme / Dosya Oluşturma → Tuval Senkronizasyonu → Çizim İşlemleri
```

Aynı dosyaya bağlanan istemciler arasında işlem yayını oda bazlı yapılır; farklı dosyaları düzenleyen kullanıcılar birbirini etkilemez.

## Not

Bu proje, TCP soket tabanlı birinci projenin Java-WebSocket altyapısı kullanılarak yeniden yazılmış halidir. Arayüz sade tutulmuş, asıl odak çok kullanıcılı veri iletimi ve senkronizasyona verilmiştir.