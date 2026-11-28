package in.ashasaathi.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.ashasaathi.domain.AuditEntry;
import in.ashasaathi.domain.Beneficiary;
import in.ashasaathi.domain.Visit;
import in.ashasaathi.dto.Draft;
import in.ashasaathi.dto.Flag;
import in.ashasaathi.repo.AuditRepository;
import in.ashasaathi.repo.BeneficiaryRepository;
import in.ashasaathi.repo.VisitRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Turns a confirmed draft into a saved record, with flags and claim codes. */
@Service
public class VisitService {

    private final BeneficiaryRepository beneficiaries;
    private final VisitRepository visits;
    private final AuditRepository audit;
    private final RulesEngine rules;
    private final ObjectMapper mapper = new ObjectMapper();

    public VisitService(BeneficiaryRepository beneficiaries, VisitRepository visits,
                        AuditRepository audit, RulesEngine rules) {
        this.beneficiaries = beneficiaries;
        this.visits = visits;
        this.audit = audit;
        this.rules = rules;
    }

    /** Re-runs the rules on the draft the ASHA actually approved, not the one parsed. */
    public Draft preview(Draft d) {
        if (d.intent != null && d.intent.startsWith("CONFIRM")) {
            return d;   // a yes or no, not a record to check
        }
        d.flags = rules.evaluate(d);
        d.readBack = readBack(d);
        return d;
    }

    public Visit confirm(Draft d) {
        Visit duplicate = findRecentDuplicate(d);
        if (duplicate != null) return duplicate;

        List<Flag> flags = rules.evaluate(d);

        Beneficiary b = null;
        if (d.beneficiaryId != null) {
            b = beneficiaries.findById(d.beneficiaryId).orElse(null);
        }
        if (b == null && d.beneficiaryName != null && !d.beneficiaryName.isBlank()) {
            b = new Beneficiary(d.beneficiaryName, typeFromIntent(d.intent), null);
            if ("HBNC".equals(d.intent) && d.scheduleDay != null) {
                b.birthDate = d.visitDate.minusDays(d.scheduleDay);
            }
            b = beneficiaries.save(b);
            audit.save(new AuditEntry("BENEFICIARY_CREATED", null, b.name + " added from a voice note"));
        }

        Visit v = new Visit();
        v.beneficiaryId = b == null ? null : b.id;
        v.beneficiaryName = b == null ? d.beneficiaryName : b.name;
        v.kind = d.intent;
        v.visitDate = d.visitDate == null ? LocalDate.now() : d.visitDate;
        v.scheduleDay = d.scheduleDay;
        v.pregnancyMonth = d.pregnancyMonth;
        v.bpSys = d.bpSys;
        v.bpDia = d.bpDia;
        v.weightKg = d.weightKg;
        v.tempF = d.tempF;
        v.hb = d.hb;
        v.sugar = d.sugar;
        v.symptoms = String.join(",", d.symptoms);
        v.actions = String.join(",", d.actions);
        v.rawText = d.rawText;
        v.language = d.language;
        v.edited = d.edited;
        v.severity = rules.worstSeverity(flags);
        v.referred = "RED".equals(v.severity) || d.actions.contains("referred");
        v.incentiveCodes = String.join(",", claimCodes(d, v));
        try {
            v.flagsJson = mapper.writeValueAsString(flags);
        } catch (Exception e) {
            v.flagsJson = "[]";
        }

        Visit saved = visits.save(v);

        // A red flag marks the mother as high risk so she stays on the ANM list.
        if (b != null && "RED".equals(v.severity) && !b.highRisk) {
            b.highRisk = true;
            b.highRiskReason = flags.isEmpty() ? "Danger sign recorded" : flags.get(0).en;
            beneficiaries.save(b);
            audit.save(new AuditEntry("MARKED_HIGH_RISK", saved.id, b.name + ": " + b.highRiskReason));
        }

        audit.save(new AuditEntry(d.edited ? "VISIT_SAVED_AFTER_EDIT" : "VISIT_SAVED",
                saved.id, v.beneficiaryName + " | " + v.kind + " | heard: " + v.rawText));
        return saved;
    }

    /**
     * Guards against the same visit being saved twice from a double tap or a
     * retried network call: the exact same sentence, for the same person and
     * visit kind, saved in the last 15 seconds, returns the existing record
     * instead of creating a second one.
     */
    private Visit findRecentDuplicate(Draft d) {
        if (d.beneficiaryId == null || d.rawText == null) return null;
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(15);
        for (Visit v : visits.findByBeneficiaryIdOrderByVisitDateDesc(d.beneficiaryId)) {
            if (v.createdAt != null && v.createdAt.isAfter(cutoff)
                    && d.rawText.equals(v.rawText)
                    && (d.intent == null ? v.kind == null : d.intent.equals(v.kind))) {
                return v;
            }
        }
        return null;
    }

    /**
     * Marks a due-list item done without a full voice record -- for a visit
     * that genuinely needs no new measurement, or was completed by someone
     * else. Creates a lightweight, no-vitals Visit (so the due list correctly
     * stops showing it) and an explicit audit entry; never silent.
     */
    public Visit markFollowUpComplete(Long beneficiaryId, String kind, String note) {
        Beneficiary b = beneficiaries.findById(beneficiaryId).orElse(null);
        Visit v = new Visit();
        v.beneficiaryId = beneficiaryId;
        v.beneficiaryName = b == null ? null : b.name;
        v.kind = kind;
        v.visitDate = LocalDate.now();
        v.rawText = "[follow-up marked complete] " + (note == null ? "" : note);
        v.severity = "NONE";
        Visit saved = visits.save(v);
        audit.save(new AuditEntry("FOLLOWUP_MARKED_COMPLETE", saved.id,
                (b == null ? "Unknown" : b.name) + " | " + kind + " | " + (note == null ? "no note" : note)));
        return saved;
    }

    private List<String> claimCodes(Draft d, Visit v) {
        List<String> codes = new ArrayList<>();
        switch (d.intent) {
            case "HBNC" -> codes.add("HBNC_SET");
            case "HBYC" -> codes.add("HBYC_VISIT");
            case "ANC" -> codes.add("ANC_VISIT");
            case "REGISTER" -> codes.add("REGISTRATION");
            case "IMMUNIZATION" -> codes.add("IMMUNIZATION_DOSE");
            case "FP" -> codes.add("FP_COUNSELLING");
            case "NCD" -> codes.add("NCD_SCREENING");
            case "TB" -> { if (v.referred) codes.add("TB_PRESUMPTIVE_REFERRAL"); }
            default -> { }
        }
        if (v.referred) codes.add("REFERRAL");
        if ("RED".equals(v.severity) && "ANC".equals(d.intent)) codes.add("HRP_FOLLOWUP");
        if (d.actions.contains("escorted")) codes.add("REFERRAL");
        return codes.stream().distinct().toList();
    }

    private String typeFromIntent(String intent) {
        return switch (intent) {
            case "HBNC" -> "NEWBORN";
            case "HBYC", "IMMUNIZATION" -> "CHILD";
            case "TB", "FP", "NCD" -> "ADULT";
            default -> "PREGNANT";
        };
    }

    /**
     * The sentence the phone speaks back before anything is saved.
     * Every captured value appears here, so a wrong value is heard, not buried.
     */
    public String readBack(Draft d) {
        StringBuilder s = new StringBuilder();
        s.append(d.beneficiaryName == null ? "Naam nahi mila" : d.beneficiaryName);
        s.append(", ").append(switch (d.intent) {
            case "ANC" -> "garbhvati ka checkup";
            case "HBNC" -> "navjat shishu ki visit";
            case "HBYC" -> "chhote bachche ki visit";
            case "REGISTER" -> "nayi registration";
            case "TB" -> "TB lakshan ki jaanch";
            case "FP" -> "parivar niyojan";
            case "NCD" -> "sugar/BP screening";
            case "IMMUNIZATION" -> "teeka";
            default -> "visit";
        });
        if (d.pregnancyMonth != null) s.append(", ").append(d.pregnancyMonth).append(" mahine ka garbh");
        if (d.scheduleDay != null) s.append(", ").append(d.scheduleDay).append(" din");
        if (d.bpSys != null) s.append(", BP ").append(d.bpSys).append(" bataa ").append(d.bpDia);
        if (d.tempF != null) s.append(", temperature ").append(d.tempF);
        if (d.weightKg != null) s.append(", vajan ").append(d.weightKg).append(" kilo");
        if (d.hb != null) s.append(", Hb ").append(d.hb);
        if (d.sugar != null) s.append(", sugar ").append(d.sugar);
        if (!d.symptoms.isEmpty()) s.append(", lakshan: ").append(String.join(", ", d.symptoms));
        if (d.grokUsed) s.append(", kuch jagah Groq AI ne bhari hai");
        s.append(". Sahi hai?");
        return s.toString();
    }
}
