package dev.rudyevhenii.edu_material_actualizer.metrics.service;

import com.knuddels.jtokkit.api.Encoding;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.messages.AbstractMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TokenCounterService {
    private final Encoding encoding;

    public int countInputTokens(Prompt prompt) {
        int totalCount = 0;
        for (Message instruction : prompt.getInstructions()) {
            AbstractMessage message = (AbstractMessage) instruction;
            totalCount += countTokens(message.getText());
        }
        return totalCount;
    }
    
    private int countTokens(String text) {
        return encoding.countTokens(text);
    }
}
