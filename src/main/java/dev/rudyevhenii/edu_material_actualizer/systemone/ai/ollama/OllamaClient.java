package dev.rudyevhenii.edu_material_actualizer.systemone.ai.ollama;

import dev.rudyevhenii.edu_material_actualizer.systemone.AbstractSystemOneClient;
import dev.rudyevhenii.edu_material_actualizer.systemone.ai.ollama.properties.OllamaProperties;
import dev.rudyevhenii.edu_material_actualizer.systemone.service.SystemOneExecutionService;
import dev.rudyevhenii.edu_material_actualizer.systemone.validator.SystemOneThresholdValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;

@Component
@ConditionalOnProperty(name = "app.system-one.type", havingValue = "ollama")
public class OllamaClient extends AbstractSystemOneClient {

    private final OllamaProperties ollamaProperties;

    public OllamaClient(ExecutorService systemOneExecutor,
                        SystemOneThresholdValidator thresholdValidator,
                        @Value("classpath:prompts/system-one/instructions.st") Resource instructionsResource,
                        SystemOneExecutionService executionService,
                        OllamaProperties ollamaProperties) {
        super(systemOneExecutor, thresholdValidator, instructionsResource, executionService);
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
