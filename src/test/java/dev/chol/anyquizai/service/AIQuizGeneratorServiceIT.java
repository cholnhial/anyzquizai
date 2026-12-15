package dev.chol.anyquizai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.chol.anyquizai.enumeration.Difficulty;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;

@EnabledIfEnvironmentVariable(named = "RUN_LIVE_OPENAI_TESTS", matches = "true")
class AIQuizGeneratorServiceIT {
    @Test
    void generateQuizWithOpenAi() {
        var options = OpenAiChatOptions.builder().apiKey(System.getenv("OPENAI_API_KEY"))
                .model(System.getenv().getOrDefault("OPENAI_CHAT_MODEL", "gpt-5.4-mini")).build();
        var model = OpenAiChatModel.builder().options(options).build();
        var service = new SpringAIQuizGeneratorServiceImpl(ChatClient.builder(model));
        var quiz = service.generateQuiz("Goats", Difficulty.MEDIUM, 5);
        assertTrue(quiz.title().toLowerCase(java.util.Locale.ROOT).contains("goat"));
        assertEquals(Difficulty.MEDIUM, quiz.difficulty());
        assertEquals(5, quiz.questions().size());
    }
}
