package dev.chol.anyquizai;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.chol.anyquizai.dto.AnswerDTO;
import dev.chol.anyquizai.dto.QuestionDTO;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public class OpenAiFixture implements AutoCloseable {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpServer server;
    public volatile String content = quiz(10);
    public volatile JsonNode chatRequest;
    public volatile JsonNode imageRequest;

    public OpenAiFixture() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", this::respond);
        server.start();
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    public static String quiz(int count) {
        var answers = List.of(new AnswerDTO("A", "int"), new AnswerDTO("B", "String"),
                new AnswerDTO("C", "Object"), new AnswerDTO("D", "List"));
        var questions = IntStream.rangeClosed(1, count)
                .mapToObj(i -> new QuestionDTO("Java question " + i, "A", answers)).toList();
        return JSON.writeValueAsString(Map.of("title", "Java Programming", "questions", questions,
                "thumbnailGenerationPrompt", "Draw a coffee cup"));
    }

    private void respond(HttpExchange exchange) throws IOException {
        try (exchange) {
            JsonNode request = JSON.readTree(exchange.getRequestBody());
            String response;
            switch (exchange.getRequestURI().getPath()) {
                case "/v1/chat/completions" -> {
                    chatRequest = request;
                    var message = JSON.createObjectNode().put("role", "assistant");
                    if (content == null) {
                        message.putNull("content").put("refusal", "Request refused");
                    } else {
                        message.put("content", content);
                    }
                    response = """
                            {"id":"chatcmpl-test","object":"chat.completion","created":1736000000,
                             "model":"gpt-5.4-mini","choices":[{"index":0,"message":%s,"finish_reason":"stop"}]}
                            """.formatted(message);
                }
                case "/v1/images/generations" -> {
                    imageRequest = request;
                    response = """
                            {"created":1736000000,"data":[{"b64_json":"iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="}]}
                            """;
                }
                default -> {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
