package dev.rudyevhenii.edu_material_actualizer.metrics.aop;

import dev.rudyevhenii.edu_material_actualizer.document.domain.AggregatedBlock;
import dev.rudyevhenii.edu_material_actualizer.llm.openai.mapper.OpenAiMessageConverter;
import dev.rudyevhenii.edu_material_actualizer.metrics.service.TokenCounterService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.SystemPromptTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Aspect
@Component
public class TokenSavingsAspect {

    private final Counter savedTokensCounter;
    private final TokenCounterService tokenCounterService;
    private final OpenAiMessageConverter messageConverter;
    private final Resource systemPromptResource;

    public TokenSavingsAspect(MeterRegistry registry, TokenCounterService tokenCounterService,
                              OpenAiMessageConverter messageConverter,
                              @Value("classpath:/prompts/llm/actualizationSystemPrompt.st") Resource systemPromptResource) {
        this.tokenCounterService = tokenCounterService;
        this.messageConverter = messageConverter;
        this.systemPromptResource = systemPromptResource;
        this.savedTokensCounter = Counter.builder("system_one.tokens.saved")
                .description("Total number of tokens saved by local filtering")
                .register(registry);
    }

    @AfterReturning("@annotation(dev.rudyevhenii.edu_material_actualizer.metrics.TrackTokenSavings)")
    public void calculateTokenSavings(JoinPoint joinPoint) {
        for (Object arg : joinPoint.getArgs()) {
            if (arg instanceof AggregatedBlock aggregatedBlock) {
                if (!aggregatedBlock.isRequiredActualization()) {
                    String text = aggregatedBlock.getAggregatedText();
                    Message systemMessage = createSystemMessage(text);
                    Message userMessage = createUserMessage(aggregatedBlock);
                    Prompt prompt = new Prompt(List.of(systemMessage, userMessage));

                    int inputTokens = tokenCounterService.countInputTokens(prompt);
                    savedTokensCounter.increment(inputTokens);
                }
                break;
            }
        }
    }

    private Message createSystemMessage(String text) {
        return SystemPromptTemplate.builder()
                .resource(systemPromptResource)
                .variables(Map.of("aggregatedText", text))
                .build()
                .createMessage();
    }

    private Message createUserMessage(AggregatedBlock aggregatedBlock) {
        String textContent = messageConverter.convertToString(aggregatedBlock);
        return new UserMessage(textContent);
    }
}
