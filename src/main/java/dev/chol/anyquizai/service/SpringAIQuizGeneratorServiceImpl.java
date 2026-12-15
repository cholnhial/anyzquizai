package dev.chol.anyquizai.service;

import dev.chol.anyquizai.dto.AnswerDTO;
import dev.chol.anyquizai.dto.QuestionDTO;
import dev.chol.anyquizai.dto.QuizAIDTO;
import dev.chol.anyquizai.enumeration.Difficulty;
import dev.chol.anyquizai.exception.QuizGenerationException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class SpringAIQuizGeneratorServiceImpl implements AIQuizGeneratorService {
    private final ChatClient chatClient;

    public SpringAIQuizGeneratorServiceImpl(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    @Override
    public QuizAIDTO generateQuiz(String topic, Difficulty difficulty, Integer numberOfQuestions) {
        try {
            GeneratedQuiz quiz = chatClient.prompt()
                    .system("""
                            Write a quiz on the user's topic. Give each question four answers
                            labeled A, B, C and D with exactly one correct answer. Use its letter
                            for correctAnswerLetter. Include a descriptive title and a prompt for
                            a thumbnail illustrating the quiz. Limit each title, question and
                            answer to 255 characters.
                            """)
                    .user(user -> user.text("Create {count} distinct questions of {difficulty} difficulty about {topic}.")
                            .param("count", numberOfQuestions).param("difficulty", difficulty).param("topic", topic))
                    .call()
                    .entity(GeneratedQuiz.class, spec -> spec.useProviderStructuredOutput());
            if (quiz == null || !quiz.isValid(numberOfQuestions)) {
                throw new IllegalArgumentException("Invalid generated quiz");
            }
            return new QuizAIDTO(null, null, quiz.title(), numberOfQuestions, difficulty,
                    quiz.questions(), quiz.thumbnailGenerationPrompt());
        } catch (RuntimeException e) {
            throw new QuizGenerationException(e);
        }
    }

    record GeneratedQuiz(String title, List<QuestionDTO> questions, String thumbnailGenerationPrompt) {
        private static final Set<String> LETTERS = Set.of("A", "B", "C", "D");

        boolean isValid(int count) {
            if (!validTitle(title) || thumbnailGenerationPrompt == null || thumbnailGenerationPrompt.isBlank()
                    || questions == null || questions.size() != count) {
                return false;
            }
            Set<String> titles = new HashSet<>();
            for (QuestionDTO question : questions) {
                if (question == null || !validTitle(question.question()) || !titles.add(question.question().strip())
                        || question.answers() == null || question.answers().size() != LETTERS.size()) {
                    return false;
                }
                Set<String> letters = new HashSet<>();
                for (AnswerDTO answer : question.answers()) {
                    if (answer == null || !validTitle(answer.answerTitle()) || !letters.add(answer.answerLetter())) {
                        return false;
                    }
                }
                if (!letters.equals(LETTERS) || !letters.contains(question.correctAnswerLetter())) {
                    return false;
                }
            }
            return true;
        }

        private static boolean validTitle(String value) {
            return value != null && !value.isBlank() && value.length() <= 255;
        }
    }
}
