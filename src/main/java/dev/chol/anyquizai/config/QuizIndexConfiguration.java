package dev.chol.anyquizai.config;

import dev.chol.anyquizai.service.QuizService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class QuizIndexConfiguration {
    @Bean
    @ConditionalOnProperty(name = "application.reindex-quizzes", havingValue = "true")
    ApplicationRunner reindexQuizzes(QuizService quizService) {
        return args -> quizService.reindexQuizzes();
    }
}
