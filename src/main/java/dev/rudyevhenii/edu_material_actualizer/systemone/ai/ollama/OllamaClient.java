package dev.rudyevhenii.edu_material_actualizer.systemone.ai.ollama;

import dev.rudyevhenii.edu_material_actualizer.systemone.AbstractSystemOneClient;
import dev.rudyevhenii.edu_material_actualizer.systemone.ai.ollama.properties.OllamaProperties;
import dev.rudyevhenii.edu_material_actualizer.systemone.validator.SystemOneThresholdValidator;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.concurrent.ExecutorService;

@Component
@ConditionalOnProperty(name = "app.system-one.type", havingValue = "ollama")
public class OllamaClient extends AbstractSystemOneClient {

    private final OllamaProperties ollamaProperties;

    public OllamaClient(ExecutorService systemOneExecutor, RestClient ollamaRestClient,
                        SystemOneThresholdValidator thresholdValidator,
                        @Value("classpath:prompts/system-one/instructions.st") Resource instructionsResource,
                        MeterRegistry meterRegistry,
                        OllamaProperties ollamaProperties) {
        super(systemOneExecutor, ollamaRestClient, thresholdValidator, instructionsResource, meterRegistry);
        this.ollamaProperties = ollamaProperties;
    }

    @Override
    protected String getEndpoint() {
        return ollamaProperties.endpoint();
    }

    @Override
    public String getModel() {
        return ollamaProperties.model().getModel();
    }
}
