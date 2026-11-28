package in.ashasaathi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Optional higher-accuracy transcription via Groq's hosted Whisper endpoint.
 *
 * The app's DEFAULT and fully working speech path is the browser's own
 * Web Speech API, which needs no key, no backend call and no network hop
 * through this class -- that is what every screenshot and demo in this
 * project has used so far. This service exists only for the case where the
 * person wants to record audio and send it here for a second opinion; with
 * no GROQ_API_KEY it reports itself as disabled and the endpoint that calls
 * it returns a clear "use the browser recognizer" response instead of a
 * fake transcript.
 *
 * Note on honesty: the browser's own recognizer is not private or offline
 * either -- Chrome sends the audio to Google's speech service to recognise
 * it. Neither path happens entirely on the phone. The UI must say so rather
 * than imply either one is local.
 */
@Service
public class SpeechToTextService {

    private final String apiKey;
    private final String model;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public SpeechToTextService(@Value("${groq.api-key:}") String apiKey,
                                @Value("${groq.stt-model:whisper-large-v3-turbo}") String model) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
    }

    public boolean enabled() {
        return !apiKey.isEmpty();
    }

    public String provider() {
        return enabled() ? "groq-whisper (" + model + ")" : "none -- use the browser's Web Speech API";
    }

    /**
     * Uploads one audio clip and returns the transcript, or null if disabled
     * or the call failed. Never throws: a failed cloud call must fall back to
     * manual text entry or the browser recognizer, never crash the visit.
     */
    public String transcribe(byte[] audioBytes, String filename, String mimeType) {
        if (!enabled() || audioBytes == null || audioBytes.length == 0) return null;
        try {
            String boundary = "----asha-" + UUID.randomUUID();
            byte[] body = buildMultipart(boundary, audioBytes, filename, mimeType);

            HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.groq.com/openai/v1/audio/transcriptions"))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .timeout(Duration.ofSeconds(30))
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();

            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return null;

            JsonNode root = mapper.readTree(res.body());
            String text = root.path("text").asText(null);
            return (text == null || text.isBlank()) ? null : text.trim();
        } catch (Exception e) {
            return null;
        }
    }

    private byte[] buildMultipart(String boundary, byte[] audio, String filename, String mimeType) {
        String dashBoundary = "--" + boundary;
        List<byte[]> parts = new ArrayList<>();

        parts.add((dashBoundary + "\r\n"
                + "Content-Disposition: form-data; name=\"model\"\r\n\r\n"
                + model + "\r\n").getBytes(StandardCharsets.UTF_8));

        parts.add((dashBoundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n"
                + "Content-Type: " + mimeType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        parts.add(audio);
        parts.add("\r\n".getBytes(StandardCharsets.UTF_8));
        parts.add((dashBoundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        int total = 0;
        for (byte[] p : parts) total += p.length;
        byte[] out = new byte[total];
        int pos = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, pos, p.length);
            pos += p.length;
        }
        return out;
    }
}
