package in.ashasaathi.service;

import in.ashasaathi.domain.Beneficiary;
import in.ashasaathi.domain.Visit;
import in.ashasaathi.dto.DueItem;
import in.ashasaathi.repo.BeneficiaryRepository;
import in.ashasaathi.repo.VisitRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "Ask your field data": every answer here comes from a repository query
 * against what was actually saved, never from a model's memory or guess. The
 * supporting records are returned alongside the answer so the person can
 * check it, and an absence of data is reported as such, not papered over.
 */
@Service
public class QueryService {

    private final BeneficiaryRepository beneficiaries;
    private final VisitRepository visits;
    private final ScheduleService schedule;

    public QueryService(BeneficiaryRepository beneficiaries, VisitRepository visits, ScheduleService schedule) {
        this.beneficiaries = beneficiaries;
        this.visits = visits;
        this.schedule = schedule;
    }

    public Map<String, Object> ask(String rawQuestion) {
        String q = rawQuestion == null ? "" : rawQuestion.toLowerCase(Locale.ROOT).trim();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("question", rawQuestion);
        out.put("records", List.of());

        // "Sunita ki last visit kab hui thi?" / named-beneficiary lookups come first,
        // since a name in the question is the most specific thing to check.
        Beneficiary named = findNamedBeneficiary(q);
        if (named != null) {
            return answerAboutPerson(named, q, out);
        }

        if (q.contains("pending") && (q.contains("visit") || q.contains("ghar"))) {
            List<DueItem> due = schedule.dueList(LocalDate.now());
            out.put("answer", due.size() + " visit pending hain aaj ke liye.");
            out.put("records", due);
            out.put("useTab", "due");
            return out;
        }

        if (q.contains("referral") && q.contains("pending")) {
            List<Visit> referred = visits.findAll().stream().filter(v -> v.referred).toList();
            out.put("answer", referred.size() + " visits mein referral ki zaroorat darj hui hai. "
                    + "(Yeh un sabhi ka jod hai jinhe RED flag ke saath record kiya gaya, kisi follow-up status ke bina.)");
            out.put("records", referred);
            out.put("useTab", "risk");
            return out;
        }

        if (q.contains("hafte") && (q.contains("newborn") || q.contains("hbnc"))) {
            LocalDate weekAgo = LocalDate.now().minusDays(7);
            List<Visit> recent = visits.findByVisitDateBetween(weekAgo, LocalDate.now()).stream()
                    .filter(v -> "HBNC".equals(v.kind)).toList();
            out.put("answer", "Is hafte " + recent.size() + " newborn follow-up visits hui hain.");
            out.put("records", recent);
            return out;
        }

        if (q.contains("mahine") && q.contains("hbnc")) {
            YearMonth ym = YearMonth.now();
            List<Visit> monthVisits = visits.findByVisitDateBetween(ym.atDay(1), ym.atEndOfMonth()).stream()
                    .filter(v -> "HBNC".equals(v.kind)).toList();
            out.put("answer", "Is mahine " + monthVisits.size() + " HBNC visits complete hui hain.");
            out.put("records", monthVisits);
            return out;
        }

        if (q.contains("immunization") || q.contains("teeka") || q.contains("lasikaran")) {
            List<DueItem> due = schedule.dueList(LocalDate.now()).stream()
                    .filter(d -> d.task != null && d.task.toLowerCase(Locale.ROOT).contains("teeka")).toList();
            out.put("answer", due.isEmpty()
                    ? "Abhi kisi bachche ka teeka due nahi dikh raha."
                    : due.size() + " bachchon ka teeka due hai.");
            out.put("records", due);
            out.put("useTab", "due");
            return out;
        }

        if (q.contains("high risk") || q.contains("khatre") || q.contains("risk")) {
            List<Beneficiary> hr = beneficiaries.findByHighRiskTrue();
            out.put("answer", hr.size() + " mahilayein ya mamle high-risk list mein hain.");
            out.put("records", hr);
            out.put("useTab", "risk");
            return out;
        }

        out.put("answer", "Yeh sawaal darj records se nahi nikal paaya. ANM se poochhiye ya sawaal alag tarike se poochhiye.");
        return out;
    }

    /** First beneficiary whose first name literally appears in the question. */
    private Beneficiary findNamedBeneficiary(String q) {
        for (Beneficiary b : beneficiaries.findAll()) {
            if (b.name == null) continue;
            String firstName = b.name.toLowerCase(Locale.ROOT).split(" ")[0];
            if (firstName.length() >= 3 && q.contains(firstName)) return b;
        }
        return null;
    }

    private Map<String, Object> answerAboutPerson(Beneficiary b, String q, Map<String, Object> out) {
        List<Visit> timeline = visits.findByBeneficiaryIdOrderByVisitDateDesc(b.id);

        if (q.contains("bp") || q.contains("blood pressure")) {
            Visit withBp = timeline.stream().filter(v -> v.bpSys != null).findFirst().orElse(null);
            out.put("answer", withBp == null
                    ? b.name + " ka koi BP darj nahi hai."
                    : b.name + " ka pichhla BP " + withBp.bpSys + "/" + withBp.bpDia + " tha, " + withBp.visitDate + " ko.");
            out.put("records", withBp == null ? List.of() : List.of(withBp));
            return out;
        }

        if (q.contains("last visit") || q.contains("kab hui") || q.contains("kab gayi")) {
            out.put("answer", timeline.isEmpty()
                    ? b.name + " ki koi visit abhi darj nahi hai."
                    : b.name + " ki last visit " + timeline.get(0).visitDate + " ko hui thi (" + timeline.get(0).kind + ").");
            out.put("records", timeline.isEmpty() ? List.of() : List.of(timeline.get(0)));
            return out;
        }

        out.put("answer", b.name + " ke liye " + timeline.size() + " visit darj hain. Specific sawaal poochhiye, jaise \"BP kitna tha\".");
        out.put("records", timeline);
        return out;
    }
}
