package dev.chol.anyquizai.service;

import dev.chol.anyquizai.config.ApplicationProperties;
import dev.chol.anyquizai.domain.jpa.Category;
import dev.chol.anyquizai.domain.jpa.Quiz;
import dev.chol.anyquizai.dto.QuizAIDTO;
import dev.chol.anyquizai.dto.QuizDTO;
import dev.chol.anyquizai.exception.QuizNotFoundException;
import dev.chol.anyquizai.exception.SavePhotoException;
import dev.chol.anyquizai.repository.jpa.QuizRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 *  Quiz Service is responsible for interacting with OpenAI through Spring AI and
 *  generating a Quiz DTO
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class QuizService {

    private final QuizRepository quizRepository;
    private final CategoryService categoryService;
    private final AIImageGeneratorService aiImageGeneratorService;
    private final QuizSearchService quizSearchService;
    private final ApplicationProperties applicationProperties;

    /**
     * Save a generated quiz for a given category and generate its photo and save it to disk
     *
     * @param quizAIDTO  the newly generated quiz to save
     * @param categoryId the category to save the quiz under
     * @return an entity persisted of the new quiz
     */
    @Transactional
    public Quiz saveQuizForCategory(QuizAIDTO quizAIDTO, Long categoryId) {
        Category category = categoryService.getCategoryById(categoryId);
        Quiz quiz = quizRepository.save(quizAIDTO.toQuiz(category));
        byte[] photoBytes = aiImageGeneratorService.generateImage(quizAIDTO.thumbnailGenerationPrompt(), applicationProperties.quizPhotoWidth(),
                applicationProperties.quizPhotoHeight());
        String quizPhotoPath = "%s/%d.png".formatted(applicationProperties.quizPhotosPath(), quiz.getId());
        savePhoto(quizPhotoPath, photoBytes);
        quiz.setCreated(LocalDateTime.now());
        quiz.setPhotoPath(quizPhotoPath);
        indexQuiz(quiz);
        return quiz;
    }

    /** Restore search documents from MariaDB after starting a fresh Elasticsearch cluster. */
    public void reindexQuizzes() {
        var page = quizRepository.findAll(PageRequest.of(0, 100, Sort.by("id")));
        while (true) {
            page.forEach(this::indexQuiz);
            if (!page.hasNext()) {
                return;
            }
            page = quizRepository.findAll(page.nextPageable());
        }
    }

    private void indexQuiz(Quiz quiz) {
        quizSearchService.createQuizIndex(dev.chol.anyquizai.domain.elasticsearch.Quiz.builder()
                .id(quiz.getId())
                .title(quiz.getTitle())
                .categoryId(quiz.getCategory().getId())
                .difficulty(quiz.getDifficulty().name())
                ._difficulty(quiz.getDifficulty().getValue())
                .uniqueCode(quiz.getUniqueCode())
                .questions(quiz.getTotalQuestions())
                .created(quiz.getCreated())
                .build());
    }

    /**
     * Retrieves a quiz by specified id
     *
     * @param id the id of the quiz to retrieve
     * @return a quiz that is found or else RuntimeException is thrown
     */
    public Quiz getQuizById(Long id) {
        return quizRepository.findById(id).orElseThrow(() -> new QuizNotFoundException(id));
    }

    /**
     * Convenience method that allows us fetch a quiz and use our hibernate session to convert to DTO allowing
     * lazy initialisation to work
     *
     * @param id quiz Id
     * @return a QuizDTO
     */
    public QuizDTO getQuizByIdAsDTO(Long id) {
        return this.getQuizById(id).toDTO();
    }


    /**
     * Saves an already generated quiz photo to disk
     *
     * @param quizPhotoPath the path to save the photo  to
     * @param photoBytes    the bytes for the photo (retrieve from AI or otherwise)
     */
    public void savePhoto(String quizPhotoPath, byte[] photoBytes) {
        try {
            Path path = Path.of(quizPhotoPath);
            Files.write(path, photoBytes);
        } catch (IOException e) {
            throw new SavePhotoException(quizPhotoPath, e.getMessage());
        }
    }

    /**
     * Retrieves all quizzes saved in DB
     *
     * @return list of quizzes
     */
    public List<Quiz> getAll() {
        return this.quizRepository.findAll();
    }


}
