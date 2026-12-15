package dev.chol.anyquizai.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.chol.anyquizai.OpenAiFixture;
import dev.chol.anyquizai.enumeration.Difficulty;
import dev.chol.anyquizai.exception.QuizGenerationException;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;

class SpringAIQuizGeneratorServiceTest {
    private final OpenAiFixture provider = new OpenAiFixture();
    private final AIQuizGeneratorService service = new SpringAIQuizGeneratorServiceImpl(ChatClient.builder(
            OpenAiChatModel.builder().options(OpenAiChatOptions.builder()
                    .baseUrl(provider.url()).apiKey("test").model("gpt-5.4-mini").build()).build()));

    @AfterEach
    void stopProvider() {
        provider.close();
    }

    @Test
    void sendsNativeSchemaAndUsesRequestedMetadata() {
        var quiz = service.generateQuiz("Java", Difficulty.HARD, 10);
        assertEquals(Difficulty.HARD, quiz.difficulty());
        assertEquals(10, quiz.numberOfQuestions());
        assertEquals(10, quiz.questions().size());
        assertTrue(provider.chatRequest.path("messages").toString()
                .contains("10 distinct questions of HARD difficulty about Java"));
        assertEquals("Draw a coffee cup", quiz.thumbnailGenerationPrompt());
        var format = provider.chatRequest.path("response_format");
        assertEquals("json_schema", format.path("type").asString());
        assertTrue(format.at("/json_schema/strict").asBoolean());
        assertFalse(format.at("/json_schema/schema/additionalProperties").asBoolean());
        var properties = format.at("/json_schema/schema/properties");
        assertTrue(properties.has("questions"));
        assertFalse(properties.has("id"));
        assertFalse(properties.has("categoryId"));
    }

    static Stream<String> invalidResponses() {
        String quiz = OpenAiFixture.quiz(5);
        return Stream.of(null, "invalid JSON", "{}", OpenAiFixture.quiz(6),
                quiz.replace("Java question 1", "Java question 2"),
                quiz.replace("Java question 1", " "),
                quiz.replace("Draw a coffee cup", ""),
                quiz.replace("\"D\"", "\"A\""),
                quiz.replace("\"correctAnswerLetter\":\"A\"", "\"correctAnswerLetter\":\"E\""),
                quiz.replaceFirst(",\\{[^{}]*\"List\"[^{}]*}", ""));
    }

    @ParameterizedTest
    @MethodSource("invalidResponses")
    void rejectsUnusableOutput(String response) {
        provider.content = response;
        assertThrows(QuizGenerationException.class, () -> service.generateQuiz("Java", Difficulty.EASY, 5));
    }
}
