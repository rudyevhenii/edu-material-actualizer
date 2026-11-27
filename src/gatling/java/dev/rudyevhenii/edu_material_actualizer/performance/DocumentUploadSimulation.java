package dev.rudyevhenii.edu_material_actualizer.performance;

import io.gatling.javaapi.core.FeederBuilder;
import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Simulation;
import io.gatling.javaapi.http.HttpProtocolBuilder;

import java.time.Duration;

import static io.gatling.javaapi.core.CoreDsl.*;
import static io.gatling.javaapi.http.HttpDsl.*;

public class DocumentUploadSimulation extends Simulation {

    private static final String BASE_URL =
            System.getProperty("baseUrl", "http://localhost:8080");

    private static final int TARGET_USERS = Integer.getInteger("targetUsers", 1);
    private static final int RAMP_SECONDS = Integer.getInteger("rampSeconds", 10);
    private static final int HOLD_SECONDS = Integer.getInteger("holdSeconds", 60);

    private static final int POLL_INTERVAL_SECONDS =
            Integer.getInteger("pollIntervalSeconds", 5);
    private static final int MAX_STATUS_POLL_ATTEMPTS =
            Integer.getInteger("maxStatusPollAttempts", 480);
    private static final String DOCX_MIME_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private final HttpProtocolBuilder httpProtocol = http
            .baseUrl(BASE_URL)
            .acceptHeader("application/json")
            .userAgentHeader("Gatling/edu-material-actualizer");

    private final FeederBuilder<String> documentFeeder =
            csv("feeders/documents.csv").circular();

    private final ScenarioBuilder documentScenario = scenario("DOCX full processing")
            .feed(documentFeeder)
            .group("Full document processing").on(
                    exec(
                            http("Upload DOCX")
                                    .post("/api/documents")
                                    .bodyPart(
                                            RawFileBodyPart("file", "#{filePath}")
                                                    .contentType(DOCX_MIME_TYPE)
                                                    .fileName("#{fileName}")
                                    )
                                    .asMultipartForm()
                                    .requestTimeout(Duration.ofMinutes(2))
                                    .check(status().is(202))
                                    .check(jsonPath("$.id").saveAs("documentId"))
                    ),
                    exec(exitHereIfFailed()),
                    exec(session -> session
                            .set("documentStatus", "PENDING")
                            .set("pollAttempts", 0)),
                    asLongAs(session -> {
                        String status = session.getString("documentStatus");
                        int attempts = session.getInt("pollAttempts");
                        boolean terminal = "COMPLETED".equals(status)
                                || "FAILED".equals(status);
                        return !terminal && attempts < MAX_STATUS_POLL_ATTEMPTS;
                    }).on(
                            pause(Duration.ofSeconds(POLL_INTERVAL_SECONDS)),
                            exec(
                                    http("Poll document status")
                                            .get("/api/documents/#{documentId}/status")
                                            .requestTimeout(Duration.ofSeconds(30))
                                            .check(
                                                    status().is(200),
                                                    jsonPath("$.status").saveAs("documentStatus")
                                            )
                            ),
                            exec(exitHereIfFailed()),
                            exec(session -> session.set(
                                    "pollAttempts", session.getInt("pollAttempts") + 1
                            ))
                    ),
                    exec(session -> "COMPLETED".equals(session.getString("documentStatus"))
                            ? session
                            : session.markAsFailed())
            );

    public DocumentUploadSimulation() {
        if (TARGET_USERS < 1) {
            throw new IllegalArgumentException("targetUsers must be >= 1");
        }
        if (RAMP_SECONDS < 1 || HOLD_SECONDS < 1) {
            throw new IllegalArgumentException("rampSeconds and holdSeconds must be >= 1");
        }
        if (POLL_INTERVAL_SECONDS < 1 || MAX_STATUS_POLL_ATTEMPTS < 1) {
            throw new IllegalArgumentException(
                    "pollIntervalSeconds and maxStatusPollAttempts must be >= 1"
            );
        }

        setUp(
                documentScenario.injectClosed(
                        rampConcurrentUsers(0)
                                .to(TARGET_USERS)
                                .during(Duration.ofSeconds(RAMP_SECONDS)),
                        constantConcurrentUsers(TARGET_USERS)
                                .during(Duration.ofSeconds(HOLD_SECONDS))
                )
        ).protocols(httpProtocol);
    }
}