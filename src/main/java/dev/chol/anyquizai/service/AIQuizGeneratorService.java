package dev.chol.anyquizai.service;

import dev.chol.anyquizai.dto.QuizAIDTO;
import dev.chol.anyquizai.enumeration.Difficulty;

public interface AIQuizGeneratorService {

    QuizAIDTO generateQuiz(String topic, Difficulty difficulty, Integer numberOfQuestions);
}
