package com.odev;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.Locale;

/**
 * Uygulamanın ana giriş sınıfıdır.
 *
 * <p>Spring Boot konsol uygulaması olarak çalışır ve {@link CommandLineRunner}
 * arayüzü sayesinde uygulama bağlamı hazır olduğunda analiz akışını başlatır.
 * Servis sınıfları Spring tarafından constructor injection ile enjekte edilir;
 * böylece Spring AOP proxy mekanizması devreye girer ve {@link PcaAspect}
 * tüm servis çağrılarını izleyebilir.</p>
 */
@SpringBootApplication
public class Main implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    private final IrisService irisService;
    private final PcaService pcaService;
    private final PcaAspect pcaAspect;

    /**
     * Bağımlı servisleri ve AOP bileşenini Spring konteynerinden alır.
     *
     * @param irisService Iris veri seti yükleme ve ön işleme servisi
     * @param pcaService  PCA hesaplama ve görselleştirme servisi
     * @param pcaAspect   doğrulama, loglama ve performans izleme aspect'i
     */
    public Main(IrisService irisService, PcaService pcaService, PcaAspect pcaAspect) {
        this.irisService = irisService;
        this.pcaService = pcaService;
        this.pcaAspect = pcaAspect;
    }

    /**
     * Uygulamayı başlatır. Sayısal çıktılarda ondalık ayırıcı olarak nokta
     * kullanılması için varsayılan yerel ayar {@link Locale#US} olarak belirlenir.
     *
     * @param args komut satırı argümanları ({@code --hata} verilirse hata demosu çalışır)
     */
    public static void main(String[] args) {
        Locale.setDefault(Locale.US);
        SpringApplication.run(Main.class, args);
    }

    /**
     * Komut satırı argümanlarına göre normal PCA akışını veya hata yönetimi
     * demosunu çalıştırır.
     *
     * @param args komut satırı argümanları
     * @throws Exception veri okuma veya grafik kaydetme sırasında oluşabilecek G/Ç hatası
     */
    @Override
    public void run(String... args) throws Exception {
        boolean hataModu = false;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--hata")) {
                hataModu = true;
                break;
            }
        }

        if (hataModu) {
            runErrorDemo();
            return;
        }

        // 1. Veri setini yükle ve özet istatistikleri yazdır
        IrisService.Dataset dataset = irisService.loadData();
        irisService.printDatasetInfo(dataset);

        // 2. Özellikleri Z-score ile standartlaştır ve 2 bileşene PCA uygula
        double[][] standardized = irisService.standardize(dataset.getFeatures());
        PcaService.PcaResult result = pcaService.computePca(standardized, 2);
        pcaService.printResults(result);

        // 3. Sonuçları scatter grafiği olarak kaydet
        String chartPath = pcaService.drawScatter(result, dataset.getLabels());
        log.info("Grafik kaydedildi: {}", chartPath);

        // 4. AOP tarafından toplanan performans metriklerini raporla
        pcaAspect.printReport();
    }

    /**
     * Hata yakalama ve veri doğrulama mekanizmasını göstermek için bilerek
     * {@code NaN} değer içeren bir matris ve geçersiz bileşen sayısı (10) gönderir.
     */
    private void runErrorDemo() {
        log.warn("HATA DEMOSU: computePca metoduna NaN içeren matris ve components = 10 gönderiliyor.");
        double[][] badData = {
                {5.1, 3.5, 1.4, 0.2},
                {4.9, Double.NaN, 1.4, 0.2},
                {6.3, 3.3, 6.0, 2.5}
        };

        try {
            pcaService.computePca(badData, 10);
        } catch (IllegalArgumentException e) {
            log.warn("Hatalı veri aspect tarafından yakalandı, program çökmeden sonlanıyor.");
            log.warn("Hata mesajı: {}", e.getMessage());
        }
    }
}
