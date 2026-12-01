package dev.rudyevhenii.edu_material_actualizer.llm.openai.service;

import dev.rudyevhenii.edu_material_actualizer.core.util.JsonNormalizationUtils;
import dev.rudyevhenii.edu_material_actualizer.document.domain.AggregatedBlock;
import dev.rudyevhenii.edu_material_actualizer.document.domain.Document;
import dev.rudyevhenii.edu_material_actualizer.document.domain.ParagraphChunk;
import dev.rudyevhenii.edu_material_actualizer.document.domain.TextChunk;
import dev.rudyevhenii.edu_material_actualizer.llm.openai.integration.dto.ParagraphResponse;
import dev.rudyevhenii.edu_material_actualizer.llm.openai.integration.dto.TextResponse;
import dev.rudyevhenii.edu_material_actualizer.llm.openai.mapper.OpenAiMessageConverter;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OpenAiActualizerServiceImpl implements OpenAiActualizerService {

    private static final ParameterizedTypeReference<List<ParagraphResponse>> PARAGRAPH_TYPE_REF =
            new ParameterizedTypeReference<>() {
    };

    private final ExecutorService llmExecutor;
    private final OpenAiMessageConverter messageConverter;
    private final OpenAiExecutionService executionService;

    @Override
    public void actualizeMaterials(Document document) {
        List<CompletableFuture<Void>> futures = document.getAggregatedBlocks().stream()
                .filter(AggregatedBlock::isRequiredActualization)
                .map(block -> fetchActualizedDocument(block)
                        .thenAccept(responses -> applyUpdatesToBlock(block, responses)))
                .toList();

        CompletableFuture<Void> allOf = CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));
        allOf.join();
    }

    private CompletableFuture<List<ParagraphResponse>> fetchActualizedDocument(AggregatedBlock aggregatedBlock) {
        String paragraph = messageConverter.convertToString(aggregatedBlock);
        BeanOutputConverter<List<ParagraphResponse>> converter = new BeanOutputConverter<>(PARAGRAPH_TYPE_REF);

        return CompletableFuture.supplyAsync(
                () -> {
                    ChatResponse response = executionService.executeCall(converter, paragraph, aggregatedBlock);
                    String rawOutput = response.getResult().getOutput().getText();
                    String normalizedOutput = JsonNormalizationUtils.escapeInvalidJsonEscapes(rawOutput);

                    return converter.convert(normalizedOutput);
                },
                llmExecutor
        );
    }

    private void applyUpdatesToBlock(AggregatedBlock aggregatedBlock, List<ParagraphResponse> paragraphResponses) {
        Map<UUID, TextChunk> textChunksMap = aggregatedBlock.getParagraphChunks().stream()
                .map(ParagraphChunk::getTextChunks)
                .flatMap(Collection::stream)
                .collect(Collectors.toMap(TextChunk::getId, Function.identity()));

        for (ParagraphResponse paragraphResponse : paragraphResponses) {
            for (TextResponse textResponse : paragraphResponse.textResponses()) {
                TextChunk textChunk = textChunksMap.get(textResponse.id());
                if (textChunk != null) {
                    textChunk.setUpdatedText(textResponse.updatedText());
                }
            }
        }
    }
}
