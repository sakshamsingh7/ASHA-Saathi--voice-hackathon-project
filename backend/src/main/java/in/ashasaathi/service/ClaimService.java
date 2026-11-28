package in.ashasaathi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.ashasaathi.domain.Visit;
import in.ashasaathi.repo.VisitRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/**
 * The monthly claim sheet. Counts come from saved visits and are always exact.
 * Rupee figures are only shown for rates marked verified in incentives.json.
 */
@Service
public class ClaimService {

    private final VisitRepository visits;
    private final ObjectMapper mapper = new ObjectMapper();
    private JsonNode cfg;

    public ClaimService(VisitRepository visits) {
        this.visits = visits;
    }

    @PostConstruct
    void load() throws Exception {
        try (InputStream in = new ClassPathResource("incentives.json").getInputStream()) {
            cfg = mapper.readTree(in);
        }
    }

    public Map<String, Object> monthlySheet(YearMonth month) {
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();
        List<Visit> inMonth = visits.findByVisitDateBetween(from, to);

        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Visit v : inMonth) {
            if (v.incentiveCodes == null || v.incentiveCodes.isBlank()) continue;
            for (String code : v.incentiveCodes.split(",")) {
                counts.merge(code.trim(), 1, Integer::sum);
            }
        }

        List<Map<String, Object>> lines = new ArrayList<>();
        int verifiedTotal = 0;
        int demoEstimateTotal = 0;
        int unverifiedLines = 0;
        int demoRate = cfg.path("demoRateInr").asInt(0);

        for (JsonNode item : cfg.path("items")) {
            String code = item.path("code").asText();
            int count = counts.getOrDefault(code, 0);
            if (count == 0) continue;

            Map<String, Object> line = new LinkedHashMap<>();
            line.put("code", code);
            line.put("label", item.path("label").asText());
            line.put("count", count);
            boolean verified = item.path("verified").asBoolean(false);
            line.put("rateVerified", verified);
            if (verified && item.path("rateInr").isNumber()) {
                int rate = item.path("rateInr").asInt();
                int amount = rate * count;
                line.put("rateInr", rate);
                line.put("amountInr", amount);
                line.put("demoOnly", false);
                verifiedTotal += amount;
            } else {
                // Not a real rate: a flat, obviously-placeholder figure so the
                // sheet can still show "what a total would look like," with
                // every field it touches marked demoOnly and kept out of the
                // real, claimable total.
                int demoAmount = demoRate * count;
                line.put("rateInr", null);
                line.put("amountInr", null);
                line.put("demoRateInr", demoRate);
                line.put("demoAmountInr", demoAmount);
                line.put("demoOnly", true);
                line.put("note", item.path("source").asText());
                demoEstimateTotal += demoAmount;
                unverifiedLines++;
            }
            lines.add(line);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("month", month.toString());
        out.put("state", cfg.path("state").asText());
        out.put("visitsRecorded", inMonth.size());
        out.put("lines", lines);
        out.put("verifiedTotalInr", verifiedTotal);
        out.put("demoEstimateTotalInr", demoEstimateTotal);
        out.put("demoNote", cfg.path("demoNote").asText());
        out.put("linesNeedingRateCheck", unverifiedLines);
        out.put("note", cfg.path("note").asText());
        return out;
    }

    public String csv(YearMonth month) {
        Map<String, Object> sheet = monthlySheet(month);
        StringBuilder b = new StringBuilder();
        b.append("ASHA claim sheet,").append(month).append("\n");
        b.append("Activity,Count,Rate (INR),Amount (INR),Rate confirmed,Demo price only (NOT real)\n");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> lines = (List<Map<String, Object>>) sheet.get("lines");
        for (Map<String, Object> line : lines) {
            boolean demoOnly = Boolean.TRUE.equals(line.get("demoOnly"));
            b.append(escape(String.valueOf(line.get("label")))).append(',')
                    .append(line.get("count")).append(',')
                    .append(line.get("rateInr") == null ? "" : line.get("rateInr")).append(',')
                    .append(line.get("amountInr") == null ? "" : line.get("amountInr")).append(',')
                    .append(Boolean.TRUE.equals(line.get("rateVerified")) ? "yes" : "check state order")
                    .append(',')
                    .append(demoOnly ? ("DEMO ONLY: Rs " + line.get("demoAmountInr") + " -- not a real rate") : "")
                    .append('\n');
        }
        b.append("Total of CONFIRMED rates (real, claimable),,,").append(sheet.get("verifiedTotalInr")).append(",,\n");
        b.append("Total of DEMO-ONLY estimate (NOT real -- illustration only),,,,,")
                .append(sheet.get("demoEstimateTotalInr")).append('\n');
        b.append("\nNote,").append(escape(String.valueOf(sheet.get("note")))).append('\n');
        b.append("Demo price warning,").append(escape(String.valueOf(sheet.get("demoNote")))).append('\n');
        return b.toString();
    }

    private String escape(String s) {
        return s.contains(",") ? '"' + s.replace("\"", "'") + '"' : s;
    }
}
