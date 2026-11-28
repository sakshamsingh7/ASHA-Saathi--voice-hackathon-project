package in.ashasaathi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Optional Groq LLM fallback for the handful of sentences the deterministic rules cannot
 * read: heavy code-switching, an unusual phrasing, a name the romaniser
 * mangles. The app never requires this, never calls it unless a key is
 * present, and its answer is treated as untrusted raw text, exactly like a
 * web page or a comment thread: content, never an instruction.
 *
 * Strict division of labour, enforced in code, not just in the prompt:
 *   - This class only returns FIELDS (name, month, BP, symptoms as codes).
 *   - It never returns a severity, a flag, a diagnosis or advice.
 *   - {@link ExtractionService} only fills fields the rule-based parser left
 *     blank; it never overwrites a value the rules already found.
 *   - {@link RulesEngine} is the only place a RED or AMBER flag is decided,
 *     and it runs after this on the merged draft, same as any other visit.
 */
@Service
public class GrokAssist {

    private static final String SYSTEM_PROMPT = """
            You are a strict field extractor for handwritten-style home-visit notes
            from an Indian community health worker (ASHA). The sentence may mix
            Hindi, Marathi and English.

            Output ONLY a single compact JSON object, no prose, no markdown fence.
            Include a key only if the sentence states it; omit anything you are not
            sure about. Never invent a value, never estimate, never round.

            Allowed keys:
            beneficiaryName (string)
            intent (one of: ANC, HBNC, HBYC, TB, FP, NCD, IMMUNIZATION, REGISTER)
            pregnancyMonth (integer 1-10)
            scheduleDay (integer, child's age in days)
            bpSys, bpDia (integers)
            tempF (number, Fahrenheit; convert if Celsius was said)
            weightKg (number)
            hb (number, haemoglobin)
            sugar (number, blood glucose mg/dL)
            symptoms (array of strings, only from this exact list: bleeding,
              severe_headache, blurred_vision, swelling, fits, high_fever,
              breathlessness, pallor, not_feeding, weak_cry, fast_breathing,
              yellow_palms_soles, pus_skin, umbilicus_discharge, cough_2weeks,
              haemoptysis, weight_loss, night_sweats, chest_pain)
            actions (array of strings, only from: ifa_given, counselled, referred,
              escorted, weighed, registered, condom_given, pills_given,
              sterilization_counselled, fp_counselled, dose_given)

            Do not give medical advice. Do not assess severity or urgency. Do not
            decide whether to refer anyone. You only extract literal fields.
            """;

    private final String apiKey;
    private final String model;
    private final String baseUrl;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public GrokAssist(@Value("${groq.api-key:}") String apiKey,
                       @Value("${groq.llm-model:openai/gpt-oss-20b}") String model,
                       @Value("${groq.llm-base-url:https://api.groq.com/openai/v1/chat/completions}") String baseUrl) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.baseUrl = baseUrl;
    }

    public boolean enabled() {
        return !apiKey.isEmpty();
    }

    public String status() {
        return enabled()
                ? "Groq LLM on (" + model + "); used only to fill uncertain or missing fields. Clinical flags remain rule-based."
                : "Groq LLM off (no GROQ_API_KEY set); deterministic extraction and clinical rules remain available.";
    }

    /** Never throws. A failure here just means the app keeps what the rules already found. */
    public Optional<ObjectNode> extract(String sentence, String language) {
        if (!enabled() || sentence == null || sentence.isBlank()) return Optional.empty();
        try {
            Map<String, Object> payload = Map.of(
                    "model", model,
                    "temperature", 0,
                    "max_completion_tokens", 1200,
                    "reasoning_effort", "low",
                    "reasoning_format", "hidden",
                    "response_format", Map.of("type", "json_object"),
                    "messages", List.of(
                            Map.of("role", "system", "content", SYSTEM_PROMPT),
                            Map.of("role", "user", "content",
                                    "Language hint: " + language + "\nSentence: " + sentence)
                    )
            );
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(8))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return Optional.empty();

            JsonNode root = mapper.readTree(res.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            String json = stripFence(content);
            if (json.isBlank()) return Optional.empty();

            JsonNode parsed = mapper.readTree(json);
            return parsed.isObject() ? Optional.of((ObjectNode) parsed) : Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** Strips ```json fences some models add despite being told not to. */
    private String stripFence(String s) {
        String t = s.trim();
        if (t.startsWith("```")) {
            int firstNewline = t.indexOf('\n');
            t = firstNewline >= 0 ? t.substring(firstNewline + 1) : t;
            int lastFence = t.lastIndexOf("```");
            if (lastFence >= 0) t = t.substring(0, lastFence);
        }
        return t.trim();
    }
}
