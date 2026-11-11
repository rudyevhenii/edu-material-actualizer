package dev.rudyevhenii.edu_material_actualizer.systemone;

import dev.rudyevhenii.edu_material_actualizer.core.exceptions.InstructionsReadException;
import dev.rudyevhenii.edu_material_actualizer.document.domain.AggregatedBlock;
import dev.rudyevhenii.edu_material_actualizer.document.domain.Document;
import dev.rudyevhenii.edu_material_actualizer.systemone.constants.QuestionKey;
import dev.rudyevhenii.edu_material_actualizer.systemone.integration.dto.Question;
import dev.rudyevhenii.edu_material_actualizer.systemone.integration.dto.Request;
import dev.rudyevhenii.edu_material_actualizer.systemone.integration.dto.Response;
import dev.rudyevhenii.edu_material_actualizer.systemone.validator.SystemOneThresholdValidator;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.core.io.Resource;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

public abstract class AbstractSystemOneClient implements SystemOneClient {

    private final ExecutorService systemOneExecutor;
    private final RestClient restClient;
    private final SystemOneThresholdValidator thresholdValidator;
    private final String instructionsText;
    private final MeterRegistry meterRegistry;

    public AbstractSystemOneClient(ExecutorService systemOneExecutor, RestClient restClient,
                                   SystemOneThresholdValidator thresholdValidator,
                                   Resource instructionsResource,
                                   MeterRegistry meterRegistry) {
        this.systemOneExecutor = systemOneExecutor;
        this.restClient = restClient;
        this.thresholdValidator = thresholdValidator;
        try {
            this.instructionsText = instructionsResource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new InstructionsReadException("Could not read instructions from file");
        }
        this.meterRegistry = meterRegistry;
    }

    protected abstract String getEndpoint();

    @Override
    public void doActualizationCheck(Document document) {
        List<CompletableFuture<Void>> futures = document.getAggregatedBlocks().stream()
                .map(block -> makeAsyncCall(block)
                        .thenAccept(response -> thresholdValidator.verifyThreshold(block, response)))
                .toList();

        CompletableFuture<Void> allOf = CompletableFuture.allOf(
                futures.toArray(new CompletableFuture[0])
        );

        allOf.join();
    }

    private CompletableFuture<Response> makeAsyncCall(AggregatedBlock aggregatedBlock) {
        return CompletableFuture.supplyAsync(() -> retrieveResponseWithTimer(aggregatedBlock), systemOneExecutor);
    }

    private Response retrieveResponseWithTimer(AggregatedBlock aggregatedBlock) {
        Timer.Sample sample = Timer.start(meterRegistry);
        Response response;
        try {
            response = restClient.post()
                    .uri(getEndpoint())
                    .body(Request.builder()
                            .state(aggregatedBlock.getAggregatedText())
                            .questions(Map.of(QuestionKey.REQUIRES_ACTUALIZATION.getValue(), Question.Noul.builder()
                                    .instructions(instructionsText)
                                    .build()))
                            .model(getModel())
                            .build())
                    .retrieve()
                    .body(Response.class);
        } finally {
            sample.stop(meterRegistry.timer("system_one.block.duration"));
        }

        return response;
    }
}
