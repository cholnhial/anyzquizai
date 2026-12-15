package dev.chol.anyquizai.exception;

public class QuizGenerationException extends RuntimeException {
    public QuizGenerationException(Throwable cause) {
        super("The quiz provider could not generate a valid quiz.", cause);
    }
}
