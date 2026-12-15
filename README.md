# AnyQuizAI

AnyQuizAI is a full-stack project I developed to practice and showcase my full stack developer skills. This project incorporates novel technologies such as Spring AI and demonstrates the development of LLM-driven applications.

## Project Purpose

**Important:** I created AnyQuizAI as a personal project to hone my full stack development skills and gain hands-on experience with cutting-edge technologies. It serves as a practical example of building a complete web application that integrates various components of modern web such as Angular and Tailwind CSS.

## Features

### 🔍 Discover

Discover allows users to find quizzes to play with advanced search options. The search functionality is powered by Elasticsearch, providing improved filtering and speed.

![Discovering quizzes](screenshots/discover.gif)

### ✨ Create

Create leverages the power of OpenAI through Spring AI to generate quizzes and save them to the database. Users can specify the topic, difficulty, number of questions, and more.

![Creating a quiz](screenshots/create1.gif)

![Creating a quiz](screenshots/create2.gif)

### 🎮 Play

Once you've discovered a quiz, you can play it and compete for a spot on the leaderboard.

![Playing a quiz](screenshots/play1.gif)

![Playing a quiz](screenshots/play2.gif)

![Playing a quiz](screenshots/play3.gif)

## Getting Started

Use a full JDK 21 and Docker with Compose. The backend runs Spring Boot 4.2.0 and Spring AI 2.1.0. Check that `./mvnw -v` reports Java 21.

Set `OPENAI_API_KEY` in your shell or secret manager. Quiz creation makes paid requests for both text and images. The default models are `gpt-5.4-mini` and `gpt-image-2.6-flare`. Override them with `OPENAI_CHAT_MODEL` and `OPENAI_IMAGE_MODEL`. The chat model must support strict JSON schema output and the image model must return base64 PNG data.

For a fresh development environment, run

```sh
export APPLICATION_QUIZPHOTOSPATH="$HOME/.local/share/anyquizai/photos"
mkdir -p "$APPLICATION_QUIZPHOTOSPATH"
docker compose up -d
./mvnw spring-boot:run
```

The default photo directory is `/var/quiz_photos`. Keep existing photos accessible at their stored paths. Swagger UI is available at [localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html).

### Upgrading an existing installation

Back up MariaDB and the quiz photos first. Keep the existing database and start Elasticsearch 9.5.6 with fresh storage. Do not mount an Elasticsearch 7 data directory into the new container. Point the application at the new cluster using `SPRING_ELASTICSEARCH_URIS`.

Run `./mvnw spring-boot:run -Dspring-boot.run.arguments=--application.reindex-quizzes=true` once to populate `quiz_index` from MariaDB. This writes documents by quiz ID and preserves existing database rows. Verify that existing quizzes appear in Discover, then omit the flag on future starts. The Flyway migration history is unchanged.

### Tests

- `./mvnw '-P!dev' test` runs backend unit tests on JDK 21.
- `./mvnw clean verify` builds Angular and runs the Java tests and coverage checks. Docker supplies MariaDB and Elasticsearch. The OpenAI tests use a local HTTP fixture and require no API key.
- `RUN_LIVE_OPENAI_TESTS=true ./mvnw '-P!dev' -Dit.test=AIQuizGeneratorServiceIT verify` adds a paid chat smoke test using `OPENAI_API_KEY`.

### OpenRewrite migration

The Maven plugin pins OpenRewrite 6.43.0 and rewrite-spring 6.34.0. To preview the ordered recipes on the original backend, copy `rewrite.yml` to its root and run

```sh
./mvnw '-P!dev' org.openrewrite.maven:rewrite-maven-plugin:6.43.0:dryRunNoFork \
  -Drewrite.recipeArtifactCoordinates=org.openrewrite.recipe:rewrite-spring:6.34.0 \
  '-Drewrite.exclusions=src/frontend/**,target/**,node_modules/**,.zed/**' \
  -Drewrite.activeRecipes=org.openrewrite.java.spring.boot3.UpgradeSpringBoot_3_5,org.openrewrite.java.spring.boot4.UpgradeSpringBoot_4_0,org.openrewrite.java.testing.junit5.JUnit4to5Migration,dev.chol.UpgradeBootParent
```

Review `target/rewrite/rewrite.patch` before applying it. The final parent recipe targets 4.2.0. The Spring AI client changes, Hibernate 7 mapping, Swagger dependency alignment and Elasticsearch upgrade required additional manual edits.

## License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.
