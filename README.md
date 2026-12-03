# Iris Veri Seti Üzerinde PCA ve AOP ile İzleme

Bu proje, Iris veri seti üzerinde Temel Bileşenler Analizi (PCA) uygulayarak 4 boyutlu veriyi 2 boyuta indirger. Analiz sürecindeki tüm servis çağrıları Aspect Oriented Programming (AOP) kullanılarak doğrulanır, loglanır ve performans açısından ölçülür.

## Grup Üyeleri

- Ad Soyad - Öğrenci No
- Ad Soyad - Öğrenci No
- Ad Soyad - Öğrenci No

## Kullanılan Teknolojiler

- Java 17
- Maven
- Spring Boot 3.5 (konsol uygulaması) ve spring-boot-starter-aop
- Apache Commons Math 3 (kovaryans matrisi, özdeğer ayrışımı ve istatistikler)
- XChart (scatter grafiği çizimi)
- SLF4J / Logback (Spring Boot hazır loglama sistemi)

## Proje Yapısı

```text
iris-pca-aop/
├── pom.xml                         # Maven bağımlılıkları ve proje ayarları
├── README.md                       # Proje açıklaması ve kullanım bilgileri
├── .gitignore                      # Git tarafından yok sayılacak dosya ve klasörler
├── outputs/
│   └── pca_scatter.png             # Oluşturulan PCA grafiği
└── src/main/
    ├── java/com/odev/
    │   ├── Main.java               # Uygulamayı başlatır ve servisleri sırayla çağırır
    │   ├── IrisService.java        # CSV okuma, veri özeti ve z-score standartlaştırma
    │   ├── PcaService.java         # PCA hesaplama, sonuç yazdırma ve grafik çizimi
    │   └── PcaAspect.java          # Doğrulama, loglama, hata yakalama ve süre/bellek ölçümü
    └── resources/
        ├── iris.csv                # UCI Iris veri seti (150 örnek)
        └── application.properties  # Log dosyası ve format ayarları
```

## Kurulum ve Çalıştırma

Projeyi derlemek ve çalıştırmak için bilgisayarda JDK 17+ ve Maven kurulu olmalıdır (veya IntelliJ IDEA üzerinden doğrudan `Main.java` çalıştırılabilir).

```bash
# Projeyi derleme
mvn clean package

# Normal modda çalıştırma
mvn spring-boot:run

# Hata yönetimi demosu ile çalıştırma
mvn spring-boot:run -Dspring-boot.run.arguments=--hata
```

Program çalıştırıldığında loglar hem konsola hem de `logs/app.log` dosyasına yazılır, grafik ise `outputs/pca_scatter.png` konumuna kaydedilir.

## Iris Veri Seti Hakkında

Projede UCI Machine Learning Repository üzerinde bulunan standart Iris veri seti kullanılmıştır.

- Örnek sayısı: 150 (her türden 50 adet)
- Özellikler: `sepal_length`, `sepal_width`, `petal_length`, `petal_width`
- Türler: `Iris-setosa`, `Iris-versicolor`, `Iris-virginica`

## PCA: Yöntem ve Sonuçlar

Veri setindeki 4 özelliği 2 temel bileşene indirgemek için şu adımlar izlenir:

1. Özellikler farklı ölçeklerde olduğu için z-score yöntemiyle standartlaştırma yapılır.
2. Standartlaştırılmış matris üzerinden 4x4 kovaryans matrisi hesaplanır.
3. Kovaryans matrisinin özdeğer ve özvektörleri bulunur.
4. Özdeğerler büyükten küçüğe sıralanır ve özvektörler aynı sıraya dizilir.
5. İlk 2 özvektör kullanılarak veri 150x4 boyutundan 150x2 boyutuna projekte edilir.
6. Her özdeğer, toplam özdeğerlere bölünerek açıklanan varyans oranları bulunur.

Elde edilen sonuçlar:

| Bileşen | Özdeğer | Açıklanan Varyans | Kümülatif |
|---------|---------|-------------------|-----------|
| PC1 | 2.9108 | %72.77 | %72.77 |
| PC2 | 0.9212 | %23.03 | %95.80 |
| PC3 | 0.1474 | %3.68 | %99.48 |
| PC4 | 0.0206 | %0.52 | %100.00 |

İlk iki bileşen toplam varyansın %95.80'ini açıklamaktadır.

![PCA Scatter](outputs/pca_scatter.png)

## AOP Yapısı

Loglama, veri doğrulama, hata yakalama ve performans ölçümü gibi işlemler her servis metodunda tekrar eden ortak işlerdir. Bu kodları servis sınıflarının içine yazmak yerine `PcaAspect` sınıfında toplayarak servislerin sadece kendi iş mantığına odaklanmasını sağladık.

| Advice Türü | Görevi |
|-------------|--------|
| `@Before` | `double[][]` matrislerini, bileşen sayısını doğrular ve `[BAŞLADI]` logunu yazar |
| `@AfterReturning` | Metod başarıyla bitince `[BİTTİ]` logunu ve dönüş özetini yazar |
| `@AfterThrowing` | Hata oluştuğunda `[HATA]` mesajını stack trace ile ERROR seviyesinde loglar |
| `@Around` | Metodun çalışma süresini (ms) ve bellek farkını (KB) ölçer, metrikleri toplar |

Tüm advice'lar ortak olarak `execution(* com.odev.*Service.*(..))` pointcut ifadesini kullanır.

## Örnek Log Çıktısı

```text
2026-11-29 14:20:50.081 | INFO  | PcaAspect        | [BAŞLADI] IrisService.loadData | parametreler: yok
2026-11-29 14:20:50.087 | INFO  | PcaAspect        | [SÜRE] IrisService.loadData -> 3.498 ms
2026-11-29 14:20:50.088 | INFO  | PcaAspect        | [BİTTİ] IrisService.loadData | dönüş: Dataset (150x4, 150 etiket)
2026-11-29 14:20:50.103 | INFO  | PcaAspect        | [BAŞLADI] IrisService.standardize | parametreler: matris 150x4
2026-11-29 14:20:50.104 | INFO  | PcaAspect        | [SÜRE] IrisService.standardize -> 0.114 ms
2026-11-29 14:20:50.104 | INFO  | PcaAspect        | [BİTTİ] IrisService.standardize | dönüş: matris 150x4
2026-11-29 14:20:50.104 | INFO  | PcaAspect        | [BAŞLADI] PcaService.computePca | parametreler: matris 150x4, 2
2026-11-29 14:20:50.122 | INFO  | PcaAspect        | [SÜRE] PcaService.computePca -> 17.662 ms
2026-11-29 14:20:50.124 | INFO  | PcaAspect        | [BİTTİ] PcaService.computePca | dönüş: PcaResult (projeksiyon 150x2, PC1=%72.77, PC2=%23.03)
```

## Performans Metrikleri

Program sonunda `PcaAspect.printReport()` ile üretilen örnek tablo:

```text
Metod                         Çağrı   Toplam(ms)     Ort.(ms)      Min(ms)      Max(ms)   Bellek(KB)
----------------------------------------------------------------------------------------------------
IrisService.loadData              1        3.498        3.498        3.498        3.498          339
IrisService.printDatasetInfo      1       14.763       14.763       14.763       14.763         1113
IrisService.standardize           1        0.114        0.114        0.114        0.114            0
PcaService.computePca             1       17.662       17.662       17.662       17.662         1034
PcaService.printResults           1        3.064        3.064        3.064        3.064            0
PcaService.drawScatter            1      332.543      332.543      332.543      332.543          146
```

## Hata Yönetimi

`--hata` parametresi ile çalıştırıldığında `computePca` metoduna içinde `NaN` bulunan bir matris ve geçersiz bileşen sayısı (`10`) gönderilir. `PcaAspect` bunu servise girmeden yakalayıp `IllegalArgumentException` fırlatır, `Main` içindeki `try/catch` ise programın çökmesini engeller.

## Video Linki

Proje anlatım videosu: [Video Linki](https://youtube.com/...)
