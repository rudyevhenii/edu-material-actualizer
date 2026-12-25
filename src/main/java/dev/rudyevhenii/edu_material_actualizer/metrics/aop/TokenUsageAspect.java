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

    private final Counter promptTokensCounter;
    private final Counter outputTokensCounter;
    private final Counter cacheReadInputTokensCounter;
    private final Counter processedBlocksCounter;

    public TokenUsageAspect(MeterRegistry registry) {
        this.promptTokensCounter = Counter.builder("llm.input.tokens").register(registry);
        this.outputTokensCounter = Counter.builder("llm.output.tokens").register(registry);
        this.cacheReadInputTokensCounter = Counter.builder("llm.cache.read.input.tokens").register(registry);
        this.processedBlocksCounter = Counter.builder("llm.blocks.processed").register(registry);
    }

    @AfterReturning(
            value = "@annotation(dev.rudyevhenii.edu_material_actualizer.metrics.TrackTokenUsage)",
            returning = "result"
    )
    public void trackTokenUsage(Object result) {
        ChatResponse chatResponse = (ChatResponse) result;

        if (ObjectUtils.isEmpty(chatResponse)) return;
        processedBlocksCounter.increment();

        if (ObjectUtils.isEmpty(chatResponse.getMetadata())) return;
        Usage usage = chatResponse.getMetadata().getUsage();

        if (ObjectUtils.isEmpty(usage)) return;

        Integer promptTokens = usage.getPromptTokens();
        Integer outputTokens = usage.getCompletionTokens();
        Long cacheReadInputTokens = usage.getCacheReadInputTokens();

        if (!ObjectUtils.isEmpty(promptTokens) && promptTokens > 0) {
            promptTokensCounter.increment(promptTokens);
        }
        if (!ObjectUtils.isEmpty(outputTokens) && outputTokens > 0) {
            outputTokensCounter.increment(outputTokens);
        }
        if (!ObjectUtils.isEmpty(cacheReadInputTokens) && cacheReadInputTokens > 0) {
            cacheReadInputTokensCounter.increment(cacheReadInputTokens);
        }
    }
}
