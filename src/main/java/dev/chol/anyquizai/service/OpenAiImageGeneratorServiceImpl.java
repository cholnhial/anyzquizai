package dev.chol.anyquizai.service;

import dev.chol.anyquizai.exception.QuizGenerationException;
import java.util.Base64;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.openai.OpenAiImageOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class OpenAiImageGeneratorServiceImpl implements AIImageGeneratorService {
    private final ImageModel imageModel;
    private final String modelName;

    public OpenAiImageGeneratorServiceImpl(ImageModel imageModel,
            @Value("${spring.ai.openai.image.options.model}") String modelName) {
        this.imageModel = imageModel;
        this.modelName = modelName;
    }

    @Override
    public byte[] generateImage(String prompt, int width, int height) {
        // The per-request builder supplies its own default model, overriding the configured one.
        var options = OpenAiImageOptions.builder().model(modelName).n(1).size(width + "x" + height).build();
        try {
            var response = imageModel.call(new ImagePrompt(prompt, options));
            String data = response.getResult().getOutput().getB64Json();
            if (data == null || data.isBlank()) {
                throw new IllegalArgumentException("Missing thumbnail");
            }
            return Base64.getDecoder().decode(data);
        } catch (RuntimeException e) {
            throw new QuizGenerationException(e);
        }
    }
}
