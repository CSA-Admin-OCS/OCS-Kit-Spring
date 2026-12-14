package com.open.spring.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import com.open.spring.mvc.geminiChatbotTest.GeminiChatTestController;
import com.open.spring.mvc.geminiFRQgrading.GeminiController;

/** AI keys travel only in a request header, and a missing key answers 503 instead of crashing. */
class GeminiKeyHandlingTest {

    @Test
    void noSourceFilePutsAKeyInAUrl() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            List<Path> offenders = files
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> {
                        try {
                            return Files.readString(p).contains("?key=");
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    })
                    .toList();
            assertTrue(offenders.isEmpty(), "API key in a URL query string: " + offenders);
        }
    }

    @Test
    void chatbotWithoutKeyAnswers503() {
        GeminiChatTestController controller = new GeminiChatTestController();
        ReflectionTestUtils.setField(controller, "geminiApiKey", "");
        ResponseEntity<?> response = controller.chat(new GeminiChatTestController.ChatRequest("u1", "hi"));
        assertEquals(503, response.getStatusCode().value());
    }

    @Test
    void frqGradingWithoutKeyAnswers503() {
        GeminiController controller = new GeminiController();
        ReflectionTestUtils.setField(controller, "geminiApiKey", "");
        ResponseEntity<?> response = controller.grade(new GeminiController.GradeRequest());
        assertEquals(503, response.getStatusCode().value());
    }
}
