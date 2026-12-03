package com.odev;

import org.apache.commons.math3.linear.Array2DRowRealMatrix;
import org.apache.commons.math3.linear.EigenDecomposition;
import org.apache.commons.math3.linear.RealMatrix;
import org.apache.commons.math3.stat.correlation.Covariance;
import org.knowm.xchart.BitmapEncoder;
import org.knowm.xchart.XYChart;
import org.knowm.xchart.XYChartBuilder;
import org.knowm.xchart.XYSeries;
import org.knowm.xchart.style.markers.SeriesMarkers;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Temel Bileşenler Analizi (PCA) hesaplama ve sonuçların görselleştirilmesi
 * işlemlerini yürüten servis sınıfıdır.
 *
 * <p>Kovaryans matrisi oluşturma, özdeğer/özvektör ayrışımı, boyut indirgeme
 * (projeksiyon), açıklanan varyans oranlarının hesabı ve XChart ile scatter
 * grafiği çizimi bu sınıfta gerçekleştirilir.</p>
 */
@Service
public class PcaService {

    /**
     * PCA hesaplaması sonucunda üretilen projeksiyon matrisini, sıralı
     * özdeğerleri ve açıklanan varyans oranlarını tutar.
     */
    public static class PcaResult {
        private final double[][] projection;
        private final double[] eigenvalues;
        private final double[] varianceRatios;

        /**
         * Yeni bir {@code PcaResult} nesnesi oluşturur.
         *
         * @param projection     indirgenmiş boyuttaki projeksiyon matrisi (örnek x bileşen)
         * @param eigenvalues    büyükten küçüğe sıralı özdeğerler dizisi
         * @param varianceRatios her bileşenin açıkladığı varyans oranı (0-1 arası)
         */
        public PcaResult(double[][] projection, double[] eigenvalues, double[] varianceRatios) {
            this.projection = projection;
            this.eigenvalues = eigenvalues;
            this.varianceRatios = varianceRatios;
        }

        public double[][] getProjection() {
            return projection;
        }

        public double[] getEigenvalues() {
            return eigenvalues;
        }

        public double[] getVarianceRatios() {
            return varianceRatios;
        }

        @Override
        public String toString() {
            String text = "PcaResult (projeksiyon " + projection.length + "x" + projection[0].length;
            if (varianceRatios.length > 0) {
                text += String.format(", PC1=%%%.2f", varianceRatios[0] * 100);
            }
            if (varianceRatios.length > 1) {
                text += String.format(", PC2=%%%.2f", varianceRatios[1] * 100);
            }
            return text + ")";
        }
    }

    /**
     * Standartlaştırılmış veri matrisine PCA uygular ve veriyi en yüksek varyansa
     * sahip ilk {@code components} adet temel bileşene indirger.
     *
     * @param data       standartlaştırılmış özellik matrisi (n x m)
     * @param components korunacak temel bileşen sayısı (k)
     * @return projeksiyon matrisi, özdeğerler ve varyans oranlarını içeren {@link PcaResult}
     */
    public PcaResult computePca(double[][] data, int components) {
        // 1. Kovaryans matrisini hesapla (m x m)
        Covariance covariance = new Covariance(data);
        RealMatrix covMatrix = covariance.getCovarianceMatrix();

        // 2. Özdeğer ve özvektör ayrışımını uygula
        EigenDecomposition eigen = new EigenDecomposition(covMatrix);
        int m = covMatrix.getRowDimension();

        // 3. Özdeğerleri ve karşılık gelen özvektörleri büyükten küçüğe sırala
        int[] order = new int[m];
        double[] rawEigenvalues = new double[m];
        for (int i = 0; i < m; i++) {
            order[i] = i;
            rawEigenvalues[i] = eigen.getRealEigenvalue(i);
        }

        for (int i = 0; i < m - 1; i++) {
            for (int j = i + 1; j < m; j++) {
                if (rawEigenvalues[order[j]] > rawEigenvalues[order[i]]) {
                    int temp = order[i];
                    order[i] = order[j];
                    order[j] = temp;
                }
            }
        }

        double[] sortedEigenvalues = new double[m];
        RealMatrix selectedVectors = new Array2DRowRealMatrix(m, components);
        for (int i = 0; i < m; i++) {
            sortedEigenvalues[i] = rawEigenvalues[order[i]];
            if (i < components) {
                selectedVectors.setColumnVector(i, eigen.getEigenvector(order[i]));
            }
        }

        // 4. Seçilen özvektörler üzerine projeksiyon: (n x m) * (m x k) = (n x k)
        RealMatrix dataMatrix = new Array2DRowRealMatrix(data);
        double[][] projection = dataMatrix.multiply(selectedVectors).getData();

        // 5. Açıklanan varyans oranlarını hesapla (özdeğer / toplam özdeğer)
        double totalVariance = 0;
        for (int i = 0; i < m; i++) {
            totalVariance += sortedEigenvalues[i];
        }
        double[] ratios = new double[m];
        for (int i = 0; i < m; i++) {
            ratios[i] = sortedEigenvalues[i] / totalVariance;
        }

        return new PcaResult(projection, sortedEigenvalues, ratios);
    }

    /**
     * Özdeğerleri, her bileşenin açıklanan varyans oranını ve kümülatif
     * toplamını yüzde formatında konsola yazdırır.
     *
     * @param result yazdırılacak PCA sonucu
     */
    public void printResults(PcaResult result) {
        double[] eigenvalues = result.getEigenvalues();
        double[] ratios = result.getVarianceRatios();
        int k = result.getProjection()[0].length;

        System.out.println();
        System.out.println("================ PCA SONUÇLARI ================");
        System.out.printf("%-8s %10s %18s %14s%n", "Bileşen", "Özdeğer", "Açıklanan Varyans", "Kümülatif");
        System.out.println("-----------------------------------------------------");

        double cumulative = 0;
        double selectedTotal = 0;
        for (int i = 0; i < eigenvalues.length; i++) {
            cumulative += ratios[i];
            if (i < k) {
                selectedTotal += ratios[i];
            }
            System.out.printf("PC%-6d %10.4f %17.2f%% %13.2f%%%n",
                    i + 1, eigenvalues[i], ratios[i] * 100, cumulative * 100);
        }

        System.out.println("-----------------------------------------------------");
        System.out.printf("Seçilen %d bileşenin açıkladığı toplam varyans: %%%.2f%n", k, selectedTotal * 100);
        System.out.println();
    }

    /**
     * İlk iki temel bileşene (PC1 ve PC2) göre tür bazlı renklendirilmiş
     * scatter grafiği çizer ve {@code outputs/pca_scatter.png} olarak kaydeder.
     *
     * @param result PCA analiz sonucu
     * @param labels her örneğin tür etiketi
     * @return kaydedilen grafik dosyasının yolu
     * @throws IOException grafik dosyası diske yazılamadığında fırlatılır
     */
    public String drawScatter(PcaResult result, List<String> labels) throws IOException {
        double[] ratios = result.getVarianceRatios();
        double[][] projection = result.getProjection();

        XYChart chart = new XYChartBuilder()
                .width(800)
                .height(600)
                .title("Iris Veri Seti - PCA (PC1 / PC2)")
                .xAxisTitle(String.format("PC1 (%%%.2f varyans)", ratios[0] * 100))
                .yAxisTitle(String.format("PC2 (%%%.2f varyans)", ratios[1] * 100))
                .build();

        chart.getStyler().setDefaultSeriesRenderStyle(XYSeries.XYSeriesRenderStyle.Scatter);
        chart.getStyler().setMarkerSize(8);

        addSpeciesSeries(chart, "Iris-setosa", projection, labels, Color.BLUE);
        addSpeciesSeries(chart, "Iris-versicolor", projection, labels, Color.ORANGE);
        addSpeciesSeries(chart, "Iris-virginica", projection, labels, new Color(34, 139, 34));

        File outputDir = new File("outputs");
        if (!outputDir.exists()) {
            outputDir.mkdirs();
        }

        String outputPath = "outputs/pca_scatter.png";
        BitmapEncoder.saveBitmap(chart, outputPath, BitmapEncoder.BitmapFormat.PNG);
        return outputPath;
    }

    /**
     * Belirli bir Iris türüne ait noktaları filtreleyip grafiğe seri olarak ekler.
     */
    private void addSpeciesSeries(XYChart chart, String speciesName, double[][] projection,
                                  List<String> labels, Color color) {
        List<Double> xList = new ArrayList<>();
        List<Double> yList = new ArrayList<>();

        for (int i = 0; i < labels.size(); i++) {
            if (labels.get(i).equals(speciesName)) {
                xList.add(projection[i][0]);
                yList.add(projection[i][1]);
            }
        }

        double[] xData = new double[xList.size()];
        double[] yData = new double[yList.size()];
        for (int i = 0; i < xList.size(); i++) {
            xData[i] = xList.get(i);
            yData[i] = yList.get(i);
        }

        XYSeries series = chart.addSeries(speciesName, xData, yData);
        series.setMarker(SeriesMarkers.CIRCLE);
        series.setMarkerColor(color);
    }
}
