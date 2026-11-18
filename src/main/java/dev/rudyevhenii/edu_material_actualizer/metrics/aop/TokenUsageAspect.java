package dev.rudyevhenii.edu_material_actualizer.metrics.aop;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;

@Aspect
@Component
public class TokenUsageAspect {

    private final Counter inputTokensCounter;
    private final Counter outputTokensCounter;

    public TokenUsageAspect(MeterRegistry registry) {
        this.inputTokensCounter = Counter.builder("llm.input.tokens")
                .register(registry);
        this.outputTokensCounter = Counter.builder("llm.output.tokens")
                .register(registry);
    }

    @AfterReturning(
            value = "@annotation(dev.rudyevhenii.edu_material_actualizer.metrics.TrackTokenUsage)",
            returning = "result"
    )
    public void trackTokenUsage(Object result) {
        ChatResponse chatResponse = (ChatResponse) result;
        Usage usage = chatResponse.getMetadata().getUsage();

        if (!ObjectUtils.isEmpty(usage)) {
            inputTokensCounter.increment(usage.getPromptTokens());
            outputTokensCounter.increment(usage.getCompletionTokens());
        }
    }
}
