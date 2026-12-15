package dev.chol.anyquizai.web.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.chol.anyquizai.OpenAiFixture;
import dev.chol.anyquizai.dto.QuizCreationRequestDTO;
import dev.chol.anyquizai.enumeration.Difficulty;
import dev.chol.anyquizai.service.QuizService;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.http.MediaType;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mariadb.MariaDBContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@AutoConfigureMockMvc
@ActiveProfiles("test")
class QuizRestControllerIT {

    private static final OpenAiFixture PROVIDER = new OpenAiFixture();

    @TempDir
    static Path photos;

    @AfterAll
    static void stopProvider() {
        PROVIDER.close();
    }

    @Autowired
    private ElasticsearchOperations elasticsearch;

    @Container
    static MariaDBContainer mariaDB = new MariaDBContainer("mariadb:latest")
            .withDatabaseName("testdb")
            .withUsername("testuser")
            .withPassword("testpass")
            .withStartupTimeout(Duration.ofSeconds(120))
            .waitingFor(Wait.forListeningPort());

    @Autowired
    private Flyway flyway;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private QuizService quizService;

    @Autowired
    private DataSource dataSource;

    private final Long TEST_QUIZ_ID = 16L;

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.openai.base-url", PROVIDER::url);
        registry.add("spring.ai.openai.chat.base-url", PROVIDER::url);
        registry.add("spring.ai.openai.image.base-url", PROVIDER::url);
        registry.add("application.quiz-photos-path", photos::toString);
        registry.add("spring.datasource.password", mariaDB::getPassword);
        registry.add("spring.datasource.url", mariaDB::getJdbcUrl);
        registry.add("spring.datasource.username", mariaDB::getUsername);
    }

    @Container
    static ElasticsearchContainer elasticsearchContainer = new ElasticsearchContainer("docker.elastic.co/elasticsearch/elasticsearch:9.5.6")
            .withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m");

    @DynamicPropertySource
    static void elasticsearchProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.elasticsearch.uris", elasticsearchContainer::getHttpHostAddress);
    }

    @BeforeEach
    void setupDatabase() {
        PROVIDER.content = OpenAiFixture.quiz(10);
        PROVIDER.imageRequest = null;
        try (Connection conn = dataSource.getConnection()) {
            flyway.clean();
            flyway.migrate();
            ScriptUtils.executeSqlScript(conn, new ClassPathResource("db/testdata/data.sql"));
        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize the database", e);
        }
        var index = elasticsearch.indexOps(dev.chol.anyquizai.domain.elasticsearch.Quiz.class);
        if (index.exists()) {
            index.delete();
        }
        index.createWithMapping();
        quizService.reindexQuizzes();
        index.refresh();
    }

    @Test
    void getQuizById_ShouldReturnQuizWithQuestionsAndAnswers() throws Exception {
        Long quizId = TEST_QUIZ_ID;

        mockMvc.perform(get("/api/quiz/{id}", quizId))
            .andExpect(status().isOk())
            // Validate the quiz structure
            .andExpect(jsonPath("$.id", is(quizId.intValue())))
            .andExpect(jsonPath("$.categoryId", is(notNullValue())))
            .andExpect(jsonPath("$.title", is(notNullValue())))
            .andExpect(jsonPath("$.numberOfQuestions", is(notNullValue())))
            .andExpect(jsonPath("$.difficulty", is(notNullValue())))
            .andExpect(jsonPath("$.created", is(notNullValue())))
            // Validate the questions array is present
            .andExpect(jsonPath("$.questions", hasSize(10)))
            // Validate structure of first question
            .andExpect(jsonPath("$.questions[0].question", is(notNullValue())))
            .andExpect(jsonPath("$.questions[0].correctAnswerLetter", is(notNullValue())))
            .andExpect(jsonPath("$.questions[0].answers", hasSize(4)))
            // Validate structure of the first answer of the first question
            .andExpect(jsonPath("$.questions[0].answers[0].answerLetter", is(notNullValue())))
            .andExpect(jsonPath("$.questions[0].answers[0].answerTitle", is(notNullValue())));
    }

    @Test
    void getAll_returnsQuizzes() throws Exception {
        mockMvc.perform(get("/api/quiz"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.content", not(empty())))
                .andExpect(jsonPath("$.numberOfElements", greaterThan(0)));
    }

    @Test
    void getAll_withParameters_returnsFilteredQuizzes() throws Exception {
        mockMvc.perform(get("/api/quiz?title=Kenya%20Quiz&difficulty=EASY&page=1&size=9"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.content", notNullValue()))
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.number", is(0)))  // Page numbers are zero-based
                .andExpect(jsonPath("$.numberOfElements", is(1)));
    }

    @Test
    void getAll_givenSortOrderOfCreatedDesc_shouldHaveQuizzesInRightOrder() throws Exception {
        mockMvc.perform(get("/api/quiz?page=1&size=100&sort_created=DESC"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.content", notNullValue()))
            .andExpect(jsonPath("$.content[0].title", is("Hard Rap Music Quiz")));
    }

    @Test
    void getAll_givenDifficultyOfEasy_shouldOnlyReturnEasyQuizzes() throws Exception {
        mockMvc.perform(get("/api/quiz?page=1&size=100&difficulty=EASY"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.content", notNullValue()))
            .andExpect(jsonPath("$.content[*].difficulty", everyItem(is("EASY"))));
    }

    @Test
    void getAll_givenDifficultyOfMedium_shouldOnlyReturnMediumQuizzes() throws Exception {
        mockMvc.perform(get("/api/quiz?page=1&size=100&difficulty=MEDIUM"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.content", notNullValue()))
            .andExpect(jsonPath("$.content[*].difficulty", everyItem(is("MEDIUM"))));
    }

    @Test
    void getAll_givenSortingDifficultyDESC_shouldExpectFirstToBeHardAndLastToBeEasy()
        throws Exception {
        mockMvc.perform(get("/api/quiz?page=1&size=100&sort_difficulty=DESC"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.content", notNullValue()))
            .andExpect(jsonPath("$.content[0].difficulty", is("HARD")))
            .andExpect(jsonPath("$.content[-1].difficulty", is("EASY")));
    }

    @Test
    void getAll_givenDifficultyOfHard_shouldOnlyReturnHardQuizzes() throws Exception {
        mockMvc.perform(get("/api/quiz?page=1&size=100&difficulty=HARD"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.content", notNullValue()))
            .andExpect(jsonPath("$.content[*].difficulty", everyItem(is("HARD"))));
    }

    @Test
    void getAll_givenNumberOfQuestionsOfFive_ShouldOnlyReturnQuizzesWithFiveQuestions() throws Exception {
        mockMvc.perform(get("/api/quiz?page=1&size=100&questions=5"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.content", notNullValue()))
            .andExpect(jsonPath("$.content[*].numberOfQuestions", everyItem(is(5))));
    }

    @Test
    void getAll_givenCategoryOfOther_shouldOnlyReturnQuizzesWithCategoryOther() throws Exception {
        mockMvc.perform(get("/api/quiz?page=1&size=100&categoryId=18"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.content", notNullValue()))
            .andExpect(jsonPath("$.content[*].categoryId", everyItem(is(18))));
    }

    @Test
    void generateQuiz_givenValidQuizRequest_ShouldGenerateQuizWithPhoto() throws Exception {

        QuizCreationRequestDTO requestDTO = new QuizCreationRequestDTO(
                "Java Programming",
                Difficulty.MEDIUM,
                10,
                18L
        );

        // Act & Assert
        MvcResult generateQuizResult = mockMvc.perform(post("/api/quiz")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestDTO)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/quiz/")))
                .andExpect(jsonPath("$.categoryId", is(18)))
                .andExpect(jsonPath("$.difficulty", is("MEDIUM")))
                .andExpect(jsonPath("$.numberOfQuestions", is(10)))
                .andReturn();

        String responseContent = generateQuizResult.getResponse().getContentAsString();
        JsonNode root = objectMapper.readTree(responseContent);
        Long quizId = root.path("id").asLong();

        mockMvc.perform(get("/api/quiz/{id}", quizId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions", hasSize(10)))
                .andExpect(jsonPath("$.questions[0].answers", hasSize(4)));
        elasticsearch.indexOps(dev.chol.anyquizai.domain.elasticsearch.Quiz.class).refresh();
        mockMvc.perform(get("/api/quiz").param("title", "Java Programming"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItem(quizId.intValue())));
        assertEquals("gpt-5.4-mini", PROVIDER.chatRequest.path("model").asString());
        assertEquals("gpt-image-2.6-flare", PROVIDER.imageRequest.path("model").asString());
        assertEquals("1024x1024", PROVIDER.imageRequest.path("size").asString());
        assertTrue(PROVIDER.imageRequest.path("response_format").isMissingNode());
        assertTrue(PROVIDER.imageRequest.path("style").isMissingNode());
        assertTrue(PROVIDER.imageRequest.path("prompt").asString().contains("coffee cup"));

        // Check photo
        mockMvc.perform(get("/api/quiz/%d/photo".formatted(quizId))
                        .accept(MediaType.IMAGE_PNG))
                .andExpect(status().isOk()) // Assert that the response status is 200
                .andExpect(content().contentType(MediaType.IMAGE_PNG)) // Assert content type
                .andExpect(result -> {
                    byte[] responseBytes = result.getResponse().getContentAsByteArray();
                    assertTrue(responseBytes.length > 0, "Response byte array should not be empty");
                });
    }

    @Test
    void invalidQuizDoesNotPersistOrRequestAnImage() throws Exception {
        int before = quizService.getAll().size();
        PROVIDER.content = "malformed";
        var input = new QuizCreationRequestDTO("Java", Difficulty.MEDIUM, 10, 18L);
        mockMvc.perform(post("/api/quiz").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(input)))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail", not(containsString("malformed"))));
        assertNull(PROVIDER.imageRequest);
        assertEquals(before, quizService.getAll().size());
    }

    @Test
    void apiDocumentationLoads() throws Exception {
        mockMvc.perform(get("/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/quiz'].post", notNullValue()));
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
    }

    @Test
    void generateQuiz_givenEmptyQuizTopic_shouldExpectBadRequestStatus400() throws Exception {

        String json = """
                {
                  "topic": "",
                  "difficulty": "EASY",
                  "numberOfQuestions": 3,
                  "categoryId": 18
                }
                """;

        // Act & Assert
        mockMvc.perform(post("/api/quiz")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());
    }

    @Test
    void  getScoresByQuizId_givenAQuizId_shouldReturnListOfScores() throws Exception {
        mockMvc.perform(get("/api/quiz/%d/score".formatted(TEST_QUIZ_ID))
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThan(0))));
    }

    @Test
    void saveNewScore_givenANewScore_shouldSaveItToListOfScores() throws Exception {
        // Arrange
        String json = """
            {
                "quizId": 16,
                "nickname": "obama",
                "totalCorrect": 9,
                "countryCode": "US"
            }
            """;
        // Act & Assert
        mockMvc.perform(post("/api/quiz/score")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/quiz/%d/score".formatted(TEST_QUIZ_ID))
                .contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].nickname").value(hasItem("obama")));
    }

}
