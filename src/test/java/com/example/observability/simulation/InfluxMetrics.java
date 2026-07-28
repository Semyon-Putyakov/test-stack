package com.example.observability.simulation;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;


//Gatling → HTTP CLIENT → InfluxDB → Grafana
final class InfluxMetrics {
    private static final String RUN_ID = System.getenv().getOrDefault("TEST_RUN_ID", UUID.randomUUID().toString());
    private static final String INFLUX_URL = System.getenv().getOrDefault("INFLUX_URL", "http://localhost:8086");
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private static final List<CompletableFuture<?>> WRITES = Collections.synchronizedList(new ArrayList<>());
    private static final AtomicInteger WRITE_ERRORS = new AtomicInteger();

    private InfluxMetrics() {}

    static void record(String requestName, boolean successful, int statusCode, long responseTimeMs) {
        String line = "gatling_request"
                + ",run_id=" + escapeTag(RUN_ID)
                + ",request=" + escapeTag(requestName)
                + ",outcome=" + (successful ? "OK" : "KO")
                + ",status_code=" + statusCode
                + " response_time_ms=" + responseTimeMs + "i"
                + ",count=1i "
                + System.currentTimeMillis();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(INFLUX_URL + "/write?db=gatling&precision=ms"))
                .timeout(Duration.ofSeconds(3))
                .header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString(line))
                .build();

        //асинхронно отправляет через POST в базу gatling
        CompletableFuture<?> write = CLIENT.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .thenAccept(response -> {
                    if (response.statusCode() >= 300) {
                        WRITE_ERRORS.incrementAndGet();
                    }
                })
                .exceptionally(error -> {WRITE_ERRORS.incrementAndGet();return null;});

        WRITES.add(write);
    }
    //sendAsync() отправляет данные в фоне и сразу продолжает выполнение программы.
    //Gatling может закончить тест и остановить JVM раньше, чем фоновые HTTP-запросы успеют записать все метрики в InfluxDB, поэтому awaitWrites() ожидает их завершения
    static void awaitWrites() {
        CompletableFuture<?>[] pending;
        synchronized (WRITES) {
            pending = WRITES.toArray(CompletableFuture[]::new);
        }
        try {
            CompletableFuture.allOf(pending).get(30, TimeUnit.SECONDS);
        } catch (Exception error) {System.err.println("Не все записи были отправлены в InfluxDB: " + error.getMessage());}

        System.out.printf("InfluxDB: идентификатор запуска=%s, записей=%d, ошибок записи=%d%n", RUN_ID, pending.length, WRITE_ERRORS.get());
    }

    private static String escapeTag(String value) {
        return value.replace(" ", "\\ ").replace(",", "\\,").replace("=", "\\=");
    }
}
