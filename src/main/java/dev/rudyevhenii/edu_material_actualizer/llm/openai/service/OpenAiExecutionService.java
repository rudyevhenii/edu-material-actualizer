package dev.rudyevhenii.edu_material_actualizer.llm.openai.service;

import dev.rudyevhenii.edu_material_actualizer.document.domain.AggregatedBlock;
import dev.rudyevhenii.edu_material_actualizer.llm.openai.integration.dto.ParagraphResponse;
import dev.rudyevhenii.edu_material_actualizer.metrics.TrackTokenUsage;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OpenAiExecutionService {

    private final ChatClient chatClient;

    @TrackTokenUsage
    public ChatResponse executeCall(BeanOutputConverter<List<ParagraphResponse>> converter,
                                    String paragraph, AggregatedBlock aggregatedBlock) {
        return chatClient.prompt()
                .system(spec -> spec
                        .param("aggregatedText", aggregatedBlock.getAggregatedText()))
                .user(u -> u.text("{format_instructions}\n\n{paragraphText}")
                        .param("format_instructions", converter.getFormat())
                        .param("paragraphText", paragraph))
                .call()
                .chatResponse();
    }
}
