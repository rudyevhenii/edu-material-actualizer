package dev.rudyevhenii.edu_material_actualizer.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class DocumentProcessingMetrics {

    private final MeterRegistry registry;
    private final Counter completedDocuments;
    private final Counter failedDocuments;
    private final Timer completedDuration;
    private final Timer failedDuration;
    private final AtomicInteger activeDocuments = new AtomicInteger();

    public DocumentProcessingMetrics(MeterRegistry registry) {
        this.registry = registry;

        this.completedDocuments = Counter.builder("document.processing.completed")
                .description("Number of documents processed successfully")
                .register(registry);

        this.failedDocuments = Counter.builder("document.processing.failed")
                .description("Number of documents whose processing failed")
                .register(registry);

        this.completedDuration = buildDurationTimer(registry, "completed");
        this.failedDuration = buildDurationTimer(registry, "failed");

        Gauge.builder("document.processing.active", activeDocuments, AtomicInteger::get)
                .description("Number of documents currently being processed")
                .register(registry);
    }

    public Timer.Sample start() {
        activeDocuments.incrementAndGet();
        return Timer.start(registry);
    }

    public void recordCompleted(Timer.Sample sample) {
        try {
            completedDocuments.increment();
            sample.stop(completedDuration);
        } finally {
            activeDocuments.decrementAndGet();
        }
    }

    public void recordFailed(Timer.Sample sample) {
        try {
            failedDocuments.increment();
            sample.stop(failedDuration);
        } finally {
            activeDocuments.decrementAndGet();
        }
    }

    private static Timer buildDurationTimer(MeterRegistry registry, String result) {
        return Timer.builder("document.processing.duration")
                .description("Time spent processing a document in the asynchronous listener")
                .tag("result", result)
                .publishPercentileHistogram()
                .minimumExpectedValue(Duration.ofMillis(1))
                .maximumExpectedValue(Duration.ofMinutes(60))
                .serviceLevelObjectives(
                        Duration.ofSeconds(30),
                        Duration.ofMinutes(1),
                        Duration.ofMinutes(2),
                        Duration.ofMinutes(3),
                        Duration.ofMinutes(5),
                        Duration.ofMinutes(10),
                        Duration.ofMinutes(15),
                        Duration.ofMinutes(20),
                        Duration.ofMinutes(30),
                        Duration.ofMinutes(45),
                        Duration.ofMinutes(60)
                )
                .register(registry);
    }
}