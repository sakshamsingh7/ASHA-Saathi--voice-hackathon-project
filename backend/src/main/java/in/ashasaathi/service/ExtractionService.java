package in.ashasaathi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import in.ashasaathi.dto.Draft;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The gatekeeper between {@link GrokAssist} and a {@link Draft}.
 *
 * Three rules, enforced here rather than trusted to the prompt:
 *   1. Grok only fills a field that is still null. It never overwrites
 *      anything the deterministic parser already read from the sentence.
 *   2. Every symptom or action code coming back is checked against the
 *      parser's own vocabulary. An unrecognised code is dropped silently
 *      rather than stored, so it can never reach the rules engine.
 *   3. Grok is only consulted when the rule-based confidence is low, or
 *      when the person explicitly asks for AI help. It is always visible
 *      on screen afterwards ({@code d.grokUsed}), never silent.
 */
@Service
public class ExtractionService {

    private static final double LOW_CONFIDENCE = 0.55;
    private static final Set<String> ALLOWED_INTENTS = Set.of(
            "ANC", "HBNC", "HBYC", "TB", "FP", "NCD", "IMMUNIZATION", "REGISTER");

    private final GrokAssist grok;

    public ExtractionService(GrokAssist grok) {
        this.grok = grok;
    }

    public boolean grokAvailable() {
        return grok.enabled();
    }

    public String grokStatus() {
        return grok.status();
    }

    /** Fills gaps in place. Safe to call even when Grok is off: it is then a no-op. */
    public void enhance(Draft d, boolean forceGrok) {
        if (!grok.enabled()) return;
        if (!forceGrok && d.confidence >= LOW_CONFIDENCE) return;

        Optional<ObjectNode> result = grok.extract(d.rawText, d.language);
        if (result.isEmpty()) {
            d.notes.add("Grok se jawab nahi mila, sirf on-device rules ka result dikha rahe hain.");
            return;
        }

        ObjectNode j = result.get();
        boolean filledAnything = false;

        if (d.beneficiaryName == null && j.hasNonNull("beneficiaryName")) {
            d.beneficiaryName = j.get("beneficiaryName").asText();
            d.matchedBy = "grok";
            d.fieldSource.put("beneficiaryName", "grok");
            filledAnything = true;
        }
        if ("UNKNOWN".equals(d.intent) && j.hasNonNull("intent")) {
            String intent = j.get("intent").asText();
            if (ALLOWED_INTENTS.contains(intent)) {
                d.intent = intent;
                filledAnything = true;
            }
        }
        filledAnything |= fillInt(d, j, "pregnancyMonth");
        filledAnything |= fillInt(d, j, "scheduleDay");
        filledAnything |= fillInt(d, j, "bpSys");
        filledAnything |= fillInt(d, j, "bpDia");
        filledAnything |= fillDouble(d, j, "tempF");
        filledAnything |= fillDouble(d, j, "weightKg");
        filledAnything |= fillDouble(d, j, "hb");
        filledAnything |= fillDouble(d, j, "sugar");

        filledAnything |= mergeCodes(d.symptoms, j.path("symptoms"), VoiceParser.knownSymptomCodes());
        filledAnything |= mergeCodes(d.actions, j.path("actions"), VoiceParser.knownActionCodes());

        if (filledAnything) {
            d.grokUsed = true;
            d.confidence = Math.min(0.9, d.confidence + 0.15);
            d.notes.add("Kuch khali jagah Grok AI ne bhari hai (neeche underline). Save karne se pehle jaanch lijiye.");
            d.questions.removeIf(q -> q.startsWith("Kiska record") && d.beneficiaryName != null);
        }
    }

    private boolean fillInt(Draft d, ObjectNode j, String field) {
        if (!j.hasNonNull(field)) return false;
        try {
            int value = j.get(field).asInt();
            switch (field) {
                case "pregnancyMonth" -> { if (d.pregnancyMonth == null) { d.pregnancyMonth = value; d.fieldSource.put(field, "grok"); return true; } }
                case "scheduleDay" -> { if (d.scheduleDay == null) { d.scheduleDay = value; d.fieldSource.put(field, "grok"); return true; } }
                case "bpSys" -> { if (d.bpSys == null) { d.bpSys = value; d.fieldSource.put(field, "grok"); return true; } }
                case "bpDia" -> { if (d.bpDia == null) { d.bpDia = value; d.fieldSource.put(field, "grok"); return true; } }
                default -> { }
            }
        } catch (Exception ignored) { }
        return false;
    }

    private boolean fillDouble(Draft d, ObjectNode j, String field) {
        if (!j.hasNonNull(field)) return false;
        try {
            double value = j.get(field).asDouble();
            switch (field) {
                case "tempF" -> { if (d.tempF == null) { d.tempF = value; d.fieldSource.put(field, "grok"); return true; } }
                case "weightKg" -> { if (d.weightKg == null) { d.weightKg = value; d.fieldSource.put(field, "grok"); return true; } }
                case "hb" -> { if (d.hb == null) { d.hb = value; d.fieldSource.put(field, "grok"); return true; } }
                case "sugar" -> { if (d.sugar == null) { d.sugar = value; d.fieldSource.put(field, "grok"); return true; } }
                default -> { }
            }
        } catch (Exception ignored) { }
        return false;
    }

    /** Adds only codes already in the parser's own vocabulary; anything else is dropped. */
    private boolean mergeCodes(List<String> target, JsonNode array, Set<String> allowed) {
        if (!array.isArray()) return false;
        boolean added = false;
        for (JsonNode code : array) {
            String c = code.asText();
            if (allowed.contains(c) && !target.contains(c)) {
                target.add(c);
                added = true;
            }
        }
        return added;
    }
}
