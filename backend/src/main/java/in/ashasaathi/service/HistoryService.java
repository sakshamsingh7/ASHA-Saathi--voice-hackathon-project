package in.ashasaathi.service;

import in.ashasaathi.domain.Beneficiary;
import in.ashasaathi.domain.Visit;
import in.ashasaathi.repo.BeneficiaryRepository;
import in.ashasaathi.repo.VisitRepository;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * The household-memory endpoint: "Pichhli baar Sunita ka BP kitna tha?"
 * answered from saved records, with the date it was recorded, never guessed.
 */
@Service
public class HistoryService {

    private final BeneficiaryRepository beneficiaries;
    private final VisitRepository visits;

    public HistoryService(BeneficiaryRepository beneficiaries, VisitRepository visits) {
        this.beneficiaries = beneficiaries;
        this.visits = visits;
    }

    public Map<String, Object> history(Long beneficiaryId) {
        Beneficiary b = beneficiaries.findById(beneficiaryId)
                .orElseThrow(() -> new NoSuchElementException("No beneficiary with id " + beneficiaryId));
        List<Visit> timeline = visits.findByBeneficiaryIdOrderByVisitDateDesc(beneficiaryId);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("beneficiary", b);
        out.put("timeline", timeline);
        out.put("lastKnown", lastKnownVitals(timeline));
        out.put("pendingReferral", timeline.stream().anyMatch(v -> v.referred)
                && timeline.stream().findFirst().map(v -> v.referred).orElse(false));
        out.put("visitCount", timeline.size());
        return out;
    }

    /**
     * The most recent non-null value of each vital, each with the date it was
     * taken. If nothing was ever recorded, that is stated rather than left
     * looking like a zero.
     */
    private Map<String, Object> lastKnownVitals(List<Visit> timeline) {
        Map<String, Object> last = new LinkedHashMap<>();
        for (Visit v : timeline) {
            if (v.bpSys != null && v.bpDia != null && !last.containsKey("bp")) {
                last.put("bp", Map.of("value", v.bpSys + "/" + v.bpDia, "date", v.visitDate));
            }
            if (v.weightKg != null && !last.containsKey("weightKg")) {
                last.put("weightKg", Map.of("value", v.weightKg, "date", v.visitDate));
            }
            if (v.tempF != null && !last.containsKey("tempF")) {
                last.put("tempF", Map.of("value", v.tempF, "date", v.visitDate));
            }
            if (v.hb != null && !last.containsKey("hb")) {
                last.put("hb", Map.of("value", v.hb, "date", v.visitDate));
            }
            if (v.sugar != null && !last.containsKey("sugar")) {
                last.put("sugar", Map.of("value", v.sugar, "date", v.visitDate));
            }
        }
        return last;
    }
}
