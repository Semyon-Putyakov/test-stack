package com.example.observability.simulation;

import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Session;
import io.gatling.javaapi.core.Simulation;
import io.gatling.javaapi.http.HttpProtocolBuilder;

import java.time.Duration;

import static io.gatling.javaapi.core.CoreDsl.global;
import static io.gatling.javaapi.core.CoreDsl.jsonPath;
import static io.gatling.javaapi.core.CoreDsl.rampUsers;
import static io.gatling.javaapi.core.CoreDsl.responseTimeInMillis;
import static io.gatling.javaapi.core.CoreDsl.scenario;
import static io.gatling.javaapi.core.CoreDsl.StringBody;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;

public class MessageApiSimulation extends Simulation {

    private final String baseUrl = System.getenv().getOrDefault("BASE_URL", "http://localhost:8080");
    private final int users = Integer.parseInt(System.getenv().getOrDefault("USERS", "10"));
    private final int durationSeconds = Integer.parseInt(System.getenv().getOrDefault("DURATION_SECONDS", "20"));

    private final HttpProtocolBuilder httpProtocol = http
            .baseUrl(baseUrl)
            .contentTypeHeader("application/json")
            .acceptHeader("application/json");

    private final ScenarioBuilder scenario = scenario("Сценарий")
            .exec(http("Создание сообщения")
                    .post("/api/messages")
                    .body(StringBody(session -> "{\"text\":\"нагрузка-" + session.userId() + "\"}"))
                    .check(
                            status().saveAs("statusCode"),
                            responseTimeInMillis().saveAs("responseTime"),
                            status().is(201),
                            jsonPath("$.id").saveAs("messageId")))
            .exec(session -> record(session, "Создание сообщения")) //берёт из сессии код ответа и время выполнения проверки 201, а затем записывает эти данные в InfluxDB
            .pause(Duration.ofMillis(100))
            .exec(http("Получение сообщения")
                    .get("/api/messages/#{messageId}")
                    .check(
                            status().saveAs("statusCode"),
                            responseTimeInMillis().saveAs("responseTime"),
                            status().is(200)))
            .exec(session -> record(session, "Получение сообщения"))
            .exec(http("Список сообщений")
                    .get("/api/messages")
                    .check(
                            status().saveAs("statusCode"),
                            responseTimeInMillis().saveAs("responseTime"),
                            status().is(200)))
            .exec(session -> record(session, "Список сообщений"))
            .exec(http("Удаление сообщения")
                    .delete("/api/messages/#{messageId}")
                    .check(
                            status().saveAs("statusCode"),
                            responseTimeInMillis().saveAs("responseTime"),
                            status().is(204)))
            .exec(session -> record(session, "Удаление сообщения"))
            .exec(http("Проверка 404 после удаления")
                    .get("/api/messages/#{messageId}")
                    .check(
                            status().saveAs("statusCode"),
                            responseTimeInMillis().saveAs("responseTime"),
                            status().is(404)))
            .exec(session -> record(session, "Проверка 404 после удаления"));

    public MessageApiSimulation() {
        setUp(scenario.injectOpen(rampUsers(users).during(Duration.ofSeconds(durationSeconds))))
                .protocols(httpProtocol)
                .assertions( //ожидания
                        global().failedRequests().percent().lte(1.0),//не более 1% неуспешных запросов
                        global().responseTime().percentile3().lt(1000));//95% запросов должны выполняться быстрее одной секунды
    }

    @Override
    public void after() {
        InfluxMetrics.awaitWrites();
    }

    private Session record(Session session, String requestName) {
        int statusCode = valueOrDefault(session, "statusCode", 0).intValue();
        long responseTime = valueOrDefault(session, "responseTime", 0).longValue();
        InfluxMetrics.record(requestName, !session.isFailed(), statusCode, responseTime);
        return session.remove("statusCode").remove("responseTime");
    }

    //Метод пытается получить число из сессии Gatling по ключу
    //Если значения нет или возникает ошибка, он возвращает запасное значение fallback, например 0
    private Number valueOrDefault(Session session, String key, Number fallback) {
        try {
            return session.get(key);
        } catch (RuntimeException error) {
            return fallback;
        }
    }
}
