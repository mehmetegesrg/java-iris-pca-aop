package com.odev;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Uygulamadaki tüm kesişen ilgileri (veri doğrulama, loglama, hata yönetimi ve
 * performans analizi) tek bir modülde yöneten AOP Aspect sınıfıdır.
 *
 * <p>
 * Temel AOP Kavramları:
 * </p>
 * <ul>
 * <li><b>Aspect:</b> İş mantığından bağımsız ortak davranışları toplayan sınıf
 * ({@code PcaAspect}).</li>
 * <li><b>Pointcut:</b> Advice'ların hangi metod çağrılarına uygulanacağını
 * seçen ifade.</li>
 * <li><b>Join Point:</b> Program akışında aspect'in devreye girebildiği nokta
 * (servis metodları).</li>
 * <li><b>Advice:</b> Join point üzerinde çalıştırılan eylem ({@code @Before},
 * {@code @AfterReturning},
 * {@code @AfterThrowing}, {@code @Around}).</li>
 * </ul>
 */
@Aspect
@Component
public class PcaAspect {

    private static final Logger log = LoggerFactory.getLogger(PcaAspect.class);

    /** Her servis metodu için toplanan çağrı, süre ve bellek metriklerini tutar. */
    private static class Metric {
        int calls = 0;
        double totalMs = 0;
        double minMs = Double.MAX_VALUE;
        double maxMs = 0;
        long memoryKb = 0;
    }

    private final Map<String, Metric> metrics = new LinkedHashMap<>();

    /**
     * Pointcut tanımı: {@code com.odev} paketindeki tüm {@code *Service}
     * sınıflarının tüm metod çağrılarını hedefler.
     */
    @Pointcut("execution(* com.odev.*Service.*(..))")
    public void serviceMethods() {
    }

    /**
     * {@code @Before} advice: Hedef servis metodu çalışmadan önce devreye girer.
     * Gelen {@code double[][]} matrislerini ve PCA bileşen sayısını doğrular,
     * ardından metod başlangıç logunu kaydeder.
     *
     * @param joinPoint yakalanan metod çağrısı ve argüman bilgileri
     */
    @Before("serviceMethods()")
    public void validateAndLogStart(JoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String methodName = getMethodName(joinPoint);
        Object[] args = joinPoint.getArgs();
        Class<?>[] paramTypes = signature.getParameterTypes();

        // 1. Veri doğrulama kontrolleri (matris yapısı ve bileşen sınırı)
        for (int i = 0; i < args.length; i++) {
            if (paramTypes[i] == double[][].class) {
                checkMatrix((double[][]) args[i], methodName);
            }
        }
        if (methodName.equals("PcaService.computePca")) {
            double[][] matrix = (double[][]) args[0];
            int components = (Integer) args[1];
            int featureCount = matrix[0].length;
            if (components < 1 || components > featureCount) {
                String msg = methodName + " için geçersiz bileşen sayısı: " + components
                        + " (1 ile " + featureCount + " arasında olmalıdır)";
                log.error("[DOĞRULAMA HATASI] {}", msg);
                throw new IllegalArgumentException(msg);
            }
        }

        // 2. Metod başlangıç logu
        StringBuilder params = new StringBuilder();
        for (int i = 0; i < args.length; i++) {
            if (i > 0) {
                params.append(", ");
            }
            params.append(summarize(args[i]));
        }
        String paramText = params.length() == 0 ? "yok" : params.toString();
        log.info("[BAŞLADI] {} | parametreler: {}", methodName, paramText);
    }

    /**
     * {@code @AfterReturning} advice: Metod hata fırlatmadan başarıyla
     * tamamlandığında çalışır ve dönüş değerinin özetini loglar.
     *
     * @param joinPoint yakalanan metod çağrısı
     * @param result    metodun döndürdüğü değer
     */
    @AfterReturning(pointcut = "serviceMethods()", returning = "result")
    public void logEnd(JoinPoint joinPoint, Object result) {
        log.info("[BİTTİ] {} | dönüş: {}", getMethodName(joinPoint), summarize(result));
    }

    /**
     * {@code @AfterThrowing} advice: Metod yürütülürken bir istisna oluştuğunda
     * devreye girer ve hatayı stack trace ile birlikte {@code ERROR} seviyesinde
     * loglar.
     *
     * @param joinPoint yakalanan metod çağrısı
     * @param ex        fırlatılan istisna
     */
    @AfterThrowing(pointcut = "serviceMethods()", throwing = "ex")
    public void logError(JoinPoint joinPoint, Throwable ex) {
        log.error("[HATA] {} - {}", getMethodName(joinPoint), ex.getMessage(), ex);
    }

    /**
     * {@code @Around} advice: Hedef metodu tamamen sarmalar. Metodun çalışma
     * süresini nanosaniye hassasiyetinde ve heap bellek kullanım farkını kilobayt
     * cinsinden ölçerek performans metriklerini günceller.
     *
     * @param joinPoint çalıştırılacak metod çağrısı
     * @return hedef metodun dönüş değeri
     * @throws Throwable hedef metoddan fırlatılan istisnayı yukarı iletir
     */
    @Around("serviceMethods()")
    public Object measurePerformance(ProceedingJoinPoint joinPoint) throws Throwable {
        String methodName = getMethodName(joinPoint);
        Runtime runtime = Runtime.getRuntime();
        long memoryBefore = runtime.totalMemory() - runtime.freeMemory();
        long startTime = System.nanoTime();

        try {
            return joinPoint.proceed();
        } finally {
            long endTime = System.nanoTime();
            double elapsedMs = (endTime - startTime) / 1_000_000.0;
            long memoryAfter = runtime.totalMemory() - runtime.freeMemory();
            long memoryDiffKb = (memoryAfter - memoryBefore) / 1024;

            log.info("[SÜRE] {} -> {} ms", methodName, String.format("%.3f", elapsedMs));

            Metric metric = metrics.get(methodName);
            if (metric == null) {
                metric = new Metric();
                metrics.put(methodName, metric);
            }
            metric.calls++;
            metric.totalMs += elapsedMs;
            if (elapsedMs < metric.minMs) {
                metric.minMs = elapsedMs;
            }
            if (elapsedMs > metric.maxMs) {
                metric.maxMs = elapsedMs;
            }
            metric.memoryKb += memoryDiffKb;
        }
    }

    /**
     * Çalışma boyunca toplanan tüm metod metriklerini hizalı bir özet tablo
     * olarak konsola ve log dosyasına yazar.
     */
    public void printReport() {
        String line = "----------------------------------------------------------------------------------------------------";
        log.info(line);
        log.info("PERFORMANS RAPORU");
        log.info(line);
        log.info(String.format("%-28s %6s %12s %12s %12s %12s %12s",
                "Metod", "Çağrı", "Toplam(ms)", "Ort.(ms)", "Min(ms)", "Max(ms)", "Bellek(KB)"));
        log.info(line);

        for (Map.Entry<String, Metric> entry : metrics.entrySet()) {
            String name = entry.getKey();
            Metric m = entry.getValue();
            double avgMs = m.totalMs / m.calls;
            log.info(String.format("%-28s %6d %12.3f %12.3f %12.3f %12.3f %12d",
                    name, m.calls, m.totalMs, avgMs, m.minMs, m.maxMs, m.memoryKb));
        }
        log.info(line);
    }

    /**
     * Matrisin null/boş olmadığını, satır uzunluklarının eşitliğini ve NaN/Infinity
     * içermediğini doğrular.
     */
    private void checkMatrix(double[][] matrix, String methodName) {
        if (matrix == null || matrix.length == 0) {
            fail(methodName, "Matris null veya boş olamaz.");
        }

        int expectedLength = -1;
        for (int i = 0; i < matrix.length; i++) {
            if (matrix[i] == null || matrix[i].length == 0) {
                fail(methodName, i + ". satır null veya boş.");
            }
            if (expectedLength == -1) {
                expectedLength = matrix[i].length;
            } else if (matrix[i].length != expectedLength) {
                fail(methodName, "Tüm satırlar aynı uzunlukta olmalıdır (" + i + ". satır farklı).");
            }

            for (int j = 0; j < matrix[i].length; j++) {
                double val = matrix[i][j];
                if (Double.isNaN(val) || Double.isInfinite(val)) {
                    fail(methodName, "[" + i + "][" + j + "] konumunda geçersiz değer: " + val);
                }
            }
        }
    }

    /**
     * Doğrulama hatasını ERROR seviyesinde loglar ve
     * {@link IllegalArgumentException} fırlatır.
     */
    private void fail(String methodName, String reason) {
        String msg = methodName + " için geçersiz veri: " + reason;
        log.error("[DOĞRULAMA HATASI] {}", msg);
        throw new IllegalArgumentException(msg);
    }

    /** Join point için {@code SınıfAdı.metodAdı} biçiminde kısa isim üretir. */
    private String getMethodName(JoinPoint joinPoint) {
        return joinPoint.getSignature().getDeclaringType().getSimpleName()
                + "." + joinPoint.getSignature().getName();
    }

    /**
     * Log çıktılarının okunaklı kalması için parametre ve dönüş değerlerini
     * özetler.
     */
    private String summarize(Object value) {
        if (value == null) {
            return "yok";
        }
        if (value instanceof double[][]) {
            double[][] matrix = (double[][]) value;
            int cols = (matrix.length > 0 && matrix[0] != null) ? matrix[0].length : 0;
            return "matris " + matrix.length + "x" + cols;
        }
        if (value instanceof Collection<?>) {
            Collection<?> list = (Collection<?>) value;
            return "liste(" + list.size() + ")";
        }
        return value.toString();
    }
}
