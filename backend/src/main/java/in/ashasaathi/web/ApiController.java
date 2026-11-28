package in.ashasaathi.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.ashasaathi.config.SeedData;
import in.ashasaathi.domain.AuditEntry;
import in.ashasaathi.domain.Beneficiary;
import in.ashasaathi.domain.Visit;
import in.ashasaathi.dto.Draft;
import in.ashasaathi.dto.DueItem;
import in.ashasaathi.repo.AuditRepository;
import in.ashasaathi.repo.BeneficiaryRepository;
import in.ashasaathi.repo.VisitRepository;
import in.ashasaathi.service.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api")
public class ApiController {

    private final VoiceParser parser;
    private final ExtractionService extraction;
    private final VisitService visitService;
    private final ScheduleService schedule;
    private final ClaimService claims;
    private final RulesEngine rules;
    private final HistoryService history;
    private final HandoverService handover;
    private final QueryService query;
    private final SpeechToTextService speechToText;
    private final BeneficiaryRepository beneficiaries;
    private final VisitRepository visits;
    private final AuditRepository audit;
    private final SeedData seedData;
    private final ObjectMapper mapper;

    /**
     * mapper is Spring's own managed ObjectMapper bean, not a bare `new
     * ObjectMapper()`. That distinction matters: Draft has a LocalDate field
     * (visitDate), and a plain ObjectMapper has no java.time support
     * registered, so convertValue(..., Draft.class) throws immediately.
     * Spring's bean has JavaTimeModule registered because jackson-datatype-
     * jsr310 ships with spring-boot-starter-json. This was the exact cause of
     * every "Correction apply nahi hui" failure.
     */
    public ApiController(VoiceParser parser, ExtractionService extraction, VisitService visitService,
                         ScheduleService schedule, ClaimService claims, RulesEngine rules,
                         HistoryService history, HandoverService handover, QueryService query,
                         SpeechToTextService speechToText,
                         BeneficiaryRepository beneficiaries, VisitRepository visits,
                         AuditRepository audit, SeedData seedData, ObjectMapper mapper) {
        this.parser = parser;
        this.extraction = extraction;
        this.visitService = visitService;
        this.schedule = schedule;
        this.claims = claims;
        this.rules = rules;
        this.history = history;
        this.handover = handover;
        this.query = query;
        this.speechToText = speechToText;
        this.beneficiaries = beneficiaries;
        this.visits = visits;
        this.audit = audit;
        this.seedData = seedData;
        this.mapper = mapper;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", "up");
        m.put("beneficiaries", beneficiaries.count());
        m.put("visits", visits.count());
        return m;
    }

    /** A lightweight status strip the frontend can poll: backend, Groq LLM, speech-to-text, demo. */
    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("backendUp", true);
        m.put("grokEnabled", extraction.grokAvailable());
        m.put("llmEnabled", extraction.grokAvailable());
        m.put("llmProvider", extraction.grokAvailable() ? "Groq GPT OSS" : "rules-only");
        m.put("cloudSpeechEnabled", speechToText.enabled());
        m.put("speechProvider", speechToText.provider());
        m.put("demoMode", true);
        m.put("serverTime", java.time.LocalDateTime.now().toString());
        return m;
    }

    @GetMapping("/config")
    public Map<String, Object> config() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("rulesVersion", rules.version());
        m.put("disclaimer", rules.disclaimer());
        m.put("grokEnabled", extraction.grokAvailable());
        m.put("llmEnabled", extraction.grokAvailable());
        m.put("llmProvider", extraction.grokAvailable() ? "Groq GPT OSS" : "rules-only");
        m.put("grokStatus", extraction.grokStatus());
        m.put("llmStatus", extraction.grokStatus());
        m.put("cloudSpeechEnabled", speechToText.enabled());
        m.put("speechProvider", speechToText.provider());
        m.put("schedule", schedule.config());
        m.put("languages", List.of("hi-IN", "mr-IN", "en-IN"));
        m.put("useCases", List.of("ANC", "HBNC", "HBYC", "IMMUNIZATION", "TB", "FP", "NCD", "REGISTER"));
        return m;
    }

    /** Step 1: hear the sentence. Rules run first; Groq LLM only fills gaps, and only if asked or confidence is low. */
    @PostMapping("/parse")
    public Draft parse(@RequestBody Map<String, Object> body) {
        String text = (String) body.get("text");
        String language = (String) body.get("language");
        boolean useGrok = Boolean.TRUE.equals(body.get("useGrok"));
        Draft d = parser.parse(text, language, beneficiaries.findAll());
        extraction.enhance(d, useGrok);
        return visitService.preview(d);
    }

    /**
     * A spoken correction to an already-open draft ("nahi, naam Sunita nahi,
     * Suman hai"). Applied to the SAME draft, never starting a second visit.
     */
    @PostMapping("/parse/correct")
    public Draft correct(@RequestBody Map<String, Object> body) {
        Draft existing = mapper.convertValue(body.get("draft"), Draft.class);
        String correctionText = (String) body.get("correctionText");
        Draft corrected = parser.applyCorrection(existing, correctionText, beneficiaries.findAll());
        return visitService.preview(corrected);
    }

    /** Step 2: re-check the draft after the ASHA edits a field. No Grok call here; edits are hers. */
    @PostMapping("/preview")
    public Draft preview(@RequestBody Draft draft) {
        draft.edited = true;
        return visitService.preview(draft);
    }

    /** Step 3: she said yes. Now it is saved. Duplicate saves within 15s return the same record. */
    @PostMapping("/visits")
    public Visit save(@RequestBody Draft draft) {
        return visitService.confirm(draft);
    }

    @GetMapping("/visits")
    public List<Visit> allVisits() {
        return visits.findAll();
    }

    @GetMapping("/beneficiaries")
    public List<Beneficiary> allBeneficiaries() {
        return beneficiaries.findAll();
    }

    @PostMapping("/beneficiaries")
    public Beneficiary addBeneficiary(@RequestBody Beneficiary b) {
        return beneficiaries.save(b);
    }

    /** Household memory: profile, full timeline, and last-known vitals with dates. */
    @GetMapping("/beneficiaries/{id}/history")
    public ResponseEntity<?> beneficiaryHistory(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(history.history(id));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/due")
    public List<DueItem> due(@RequestParam(required = false) String date) {
        LocalDate asOf = date == null ? LocalDate.now() : LocalDate.parse(date);
        return schedule.dueList(asOf);
    }

    /** Marks a due-list task done without a full voice record, with an audit entry. */
    @PostMapping("/due/complete")
    public Visit completeFollowUp(@RequestBody Map<String, Object> body) {
        Long beneficiaryId = Long.valueOf(String.valueOf(body.get("beneficiaryId")));
        String kind = (String) body.get("kind");
        String note = (String) body.get("note");
        return visitService.markFollowUpComplete(beneficiaryId, kind, note);
    }

    @GetMapping("/high-risk")
    public List<Beneficiary> highRisk() {
        return beneficiaries.findByHighRiskTrue();
    }

    /** ANM handover summary for one referred visit: measurements, fired rule, source, what's missing. */
    @GetMapping("/handover/{visitId}")
    public ResponseEntity<?> handoverSummary(@PathVariable Long visitId) {
        try {
            return ResponseEntity.ok(handover.build(visitId));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/claims")
    public Map<String, Object> claims(@RequestParam(required = false) String month) {
        YearMonth ym = month == null ? YearMonth.now() : YearMonth.parse(month);
        return claims.monthlySheet(ym);
    }

    @GetMapping(value = "/claims/export.csv", produces = "text/csv")
    public ResponseEntity<String> exportCsv(@RequestParam(required = false) String month) {
        YearMonth ym = month == null ? YearMonth.now() : YearMonth.parse(month);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=asha-claim-" + ym + ".csv")
                .contentType(MediaType.valueOf("text/csv"))
                .body(claims.csv(ym));
    }

    /** Ask your field data: answered from real repository queries, never invented. */
    @PostMapping("/ask")
    public Map<String, Object> ask(@RequestBody Map<String, String> body) {
        return query.ask(body.get("question"));
    }

    /** The trail. Anyone can see what was saved, when, and from which sentence. */
    @GetMapping("/audit")
    public List<AuditEntry> auditTrail() {
        return audit.findTop50ByOrderByIdDesc();
    }

    /**
     * Optional cloud transcription. Disabled (no GROQ_API_KEY) returns a clear
     * status rather than a fake transcript; the frontend's browser recognizer
     * keeps working regardless.
     */
    @PostMapping("/transcribe")
    public Map<String, Object> transcribe(@RequestParam("audio") MultipartFile audio) throws Exception {
        Map<String, Object> out = new LinkedHashMap<>();
        if (!speechToText.enabled()) {
            out.put("ok", false);
            out.put("provider", speechToText.provider());
            out.put("message", "Cloud speech-to-text off (no GROQ_API_KEY). Use the browser's mic instead.");
            return out;
        }
        String text = speechToText.transcribe(audio.getBytes(), audio.getOriginalFilename(),
                audio.getContentType() == null ? "audio/webm" : audio.getContentType());
        out.put("ok", text != null);
        out.put("provider", speechToText.provider());
        out.put("transcript", text);
        if (text == null) out.put("message", "Transcription failed or timed out. Use the browser's mic instead.");
        return out;
    }

    /** The judge walkthrough: real sentences, read once from disk. */
    @GetMapping("/demo/script")
    public JsonNode demoScript() throws Exception {
        try (InputStream in = new ClassPathResource("demo-script.json").getInputStream()) {
            return mapper.readTree(in);
        }
    }

    /** Wipes to a clean village list so the walkthrough can be replayed for the next judge. */
    @PostMapping("/demo/reset")
    public Map<String, Object> demoReset() {
        seedData.seed();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", "reset");
        m.put("beneficiaries", beneficiaries.count());
        return m;
    }
}
