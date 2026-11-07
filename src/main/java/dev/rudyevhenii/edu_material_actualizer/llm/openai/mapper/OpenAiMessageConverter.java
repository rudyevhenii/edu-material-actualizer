package dev.rudyevhenii.edu_material_actualizer.llm.openai.mapper;

import dev.rudyevhenii.edu_material_actualizer.document.domain.AggregatedBlock;
import dev.rudyevhenii.edu_material_actualizer.llm.openai.integration.dto.ParagraphRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

@Component
@RequiredArgsConstructor
public class OpenAiMessageConverter {

    private final OpenAiActualizerMapper mapper;
    private final ObjectMapper objectMapper;

    public String convertToString(AggregatedBlock aggregatedBlock) {
        List<ParagraphRequest> list = aggregatedBlock.getParagraphChunks().stream()
                .map(mapper::map)
                .toList();
        return objectMapper.writeValueAsString(list);
    }
}
