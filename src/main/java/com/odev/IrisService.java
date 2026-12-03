package com.odev;

import org.apache.commons.math3.stat.descriptive.DescriptiveStatistics;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Iris veri setinin yüklenmesi, özet istatistiklerinin çıkarılması ve
 * Z-score standartlaştırma (ön işleme) adımlarını yöneten servis sınıfıdır.
 *
 * <p>Bu sınıf yalnızca iş mantığını içerir. Loglama, girdi doğrulama ve
 * performans ölçümü gibi kesişen ilgiler (cross-cutting concerns)
 * {@link PcaAspect} tarafından dışarıdan uygulanır.</p>
 */
@Service
public class IrisService {

    /** Veri setindeki sayısal özelliklerin sütun isimleri. */
    public static final String[] FEATURES = {"sepal_length", "sepal_width", "petal_length", "petal_width"};

    /**
     * Yüklenen veri setini sayısal özellik matrisi ve tür etiketleri olarak taşır.
     */
    public static class Dataset {
        private final double[][] features;
        private final List<String> labels;

        /**
         * Yeni bir {@code Dataset} nesnesi oluşturur.
         *
         * @param features örnek x özellik boyutunda sayısal veri matrisi
         * @param labels   her örneğe karşılık gelen tür etiketleri listesi
         */
        public Dataset(double[][] features, List<String> labels) {
            this.features = features;
            this.labels = labels;
        }

        public double[][] getFeatures() {
            return features;
        }

        public List<String> getLabels() {
            return labels;
        }

        @Override
        public String toString() {
            return "Dataset (" + features.length + "x" + features[0].length + ", " + labels.size() + " etiket)";
        }
    }

    /**
     * Classpath altındaki {@code iris.csv} dosyasını okur ve {@link Dataset} olarak döndürür.
     *
     * @return yüklenen özellik matrisi ve tür etiketleri
     * @throws IOException dosya okunamadığında fırlatılır
     */
    public Dataset loadData() throws IOException {
        ClassPathResource resource = new ClassPathResource("iris.csv");
        List<double[]> rows = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8));

        // İlk satır sütun başlıklarını içerdiği için atlanır
        String line = reader.readLine();
        while ((line = reader.readLine()) != null) {
            if (line.trim().isEmpty()) {
                continue;
            }
            String[] parts = line.split(",");
            double[] row = new double[4];
            for (int i = 0; i < 4; i++) {
                row[i] = Double.parseDouble(parts[i].trim());
            }
            rows.add(row);
            labels.add(parts[4].trim());
        }
        reader.close();

        double[][] matrix = new double[rows.size()][4];
        for (int i = 0; i < rows.size(); i++) {
            matrix[i] = rows.get(i);
        }
        return new Dataset(matrix, labels);
    }

    /**
     * Veri setinin örnek sayısını, tür dağılımını ve her özelliğin
     * min, max, ortalama ve standart sapma değerlerini konsola yazdırır.
     *
     * @param dataset özetlenecek Iris veri seti
     */
    public void printDatasetInfo(Dataset dataset) {
        double[][] data = dataset.getFeatures();
        List<String> labels = dataset.getLabels();

        // Türlere göre örnek sayılarını alfabetik sırada hesapla
        Map<String, Integer> counts = new TreeMap<>();
        for (int i = 0; i < labels.size(); i++) {
            String species = labels.get(i);
            if (counts.containsKey(species)) {
                counts.put(species, counts.get(species) + 1);
            } else {
                counts.put(species, 1);
            }
        }

        System.out.println();
        System.out.println("=============== IRIS VERİ SETİ ===============");
        System.out.println("Örnek sayısı   : " + data.length);
        System.out.println("Özellik sayısı : " + FEATURES.length);
        System.out.println("Özellikler     : sepal_length, sepal_width, petal_length, petal_width");
        System.out.println("Tür dağılımı   :");
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            System.out.printf("  %-16s : %d örnek%n", entry.getKey(), entry.getValue());
        }

        System.out.println();
        System.out.printf("%-14s %8s %8s %10s %12s%n", "Özellik", "Min", "Max", "Ortalama", "Std. Sapma");
        System.out.println("--------------------------------------------------------");
        for (int j = 0; j < FEATURES.length; j++) {
            double[] col = getColumn(data, j);
            DescriptiveStatistics stats = new DescriptiveStatistics(col);
            System.out.printf("%-14s %8.2f %8.2f %10.3f %12.3f%n",
                    FEATURES[j],
                    stats.getMin(),
                    stats.getMax(),
                    stats.getMean(),
                    stats.getStandardDeviation());
        }
        System.out.println();
    }

    /**
     * Her özelliği ortalaması 0, standart sapması 1 olacak şekilde
     * Z-score yöntemiyle standartlaştırır: {@code z = (x - ortalama) / std}.
     *
     * @param data standartlaştırılacak ham özellik matrisi
     * @return standartlaştırılmış yeni veri matrisi
     */
    public double[][] standardize(double[][] data) {
        int rows = data.length;
        int cols = data[0].length;
        double[][] result = new double[rows][cols];

        for (int j = 0; j < cols; j++) {
            double[] col = getColumn(data, j);
            DescriptiveStatistics stats = new DescriptiveStatistics(col);
            double mean = stats.getMean();
            double std = stats.getStandardDeviation();

            for (int i = 0; i < rows; i++) {
                result[i][j] = (data[i][j] - mean) / std;
            }
        }
        return result;
    }

    /**
     * Verilen matrisin belirtilen sütununu tek boyutlu dizi olarak döndürür.
     */
    private double[] getColumn(double[][] data, int colIndex) {
        double[] col = new double[data.length];
        for (int i = 0; i < data.length; i++) {
            col[i] = data[i][colIndex];
        }
        return col;
    }
}
