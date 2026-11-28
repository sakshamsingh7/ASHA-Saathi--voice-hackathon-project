package in.ashasaathi.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the parser heard. Nothing here is saved until the ASHA confirms it.
 * Public fields keep the JSON contract and the Java object identical.
 */
public class Draft {

    public String rawText;
    /** What the server actually read after romanising. Shown so gaps are visible. */
    public String heard;
    public String language = "hi-IN";

    /** ANC | HBNC | HBYC | REGISTER | QUERY | UNKNOWN */
    public String intent = "UNKNOWN";
    public Long beneficiaryId;
    public String beneficiaryName;
    public String matchedBy;

    public LocalDate visitDate = LocalDate.now();
    public Integer pregnancyMonth;
    public Integer scheduleDay;

    public Integer bpSys;
    public Integer bpDia;
    public Double weightKg;
    public Double tempF;
    public Double hb;
    /** Random blood sugar, mg/dL, for NCD/CBAC screening. */
    public Double sugar;

    public List<String> symptoms = new ArrayList<>();
    public List<String> actions = new ArrayList<>();

    /** Things the app must ask before it can save. It never fills a blank itself. */
    public List<String> questions = new ArrayList<>();
    /** Plain-language echo of every assumption made, shown on the confirm screen. */
    public List<String> notes = new ArrayList<>();
    public List<Flag> flags = new ArrayList<>();

    public double confidence;
    public String readBack;
    public boolean edited;
    /** True once Groq LLM filled in a gap the rules left blank. Shown on screen, never hidden. */
    public boolean grokUsed;

    /**
     * Where each field came from: "rules", "grok" or "correction". The confirm
     * screen uses this to badge a value as extracted vs AI-filled vs just
     * corrected, instead of leaving the person to guess which is which.
     */
    public Map<String, String> fieldSource = new LinkedHashMap<>();

    /**
     * Things said about a PAST visit ("pichhli baar wajan 2.4 kilo tha"),
     * kept visible for context but never written into a current vital and
     * never fed to the rules engine. Mixing a remembered number into today's
     * measurement is exactly the mistake this field exists to prevent.
     */
    public List<String> historicalNotes = new ArrayList<>();

    public boolean hasAnyVital() {
        return bpSys != null || bpDia != null || weightKg != null || tempF != null || hb != null;
    }

    public void mark(String field) {
        fieldSource.put(field, "rules");
    }
}
