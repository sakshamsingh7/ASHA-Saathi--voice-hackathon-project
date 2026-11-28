package in.ashasaathi.domain;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** One recorded home visit. Saved only after the ASHA confirms the read-back. */
@Entity
public class Visit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public Long beneficiaryId;
    public String beneficiaryName;

    /** ANC | HBNC | HBYC | REGISTER | OTHER */
    public String kind;
    public LocalDate visitDate;
    public Integer scheduleDay;
    public Integer pregnancyMonth;

    public Integer bpSys;
    public Integer bpDia;
    public Double weightKg;
    public Double tempF;
    public Double hb;
    /** Random blood sugar, mg/dL, for NCD/CBAC screening. */
    public Double sugar;

    @Column(length = 1000)
    public String symptoms;
    @Column(length = 1000)
    public String actions;
    @Column(length = 4000)
    public String flagsJson;
    @Column(length = 2000)
    public String rawText;

    public String language;
    public boolean referred;
    public String severity;
    public String incentiveCodes;

    public LocalDateTime createdAt = LocalDateTime.now();
    /** Set when the ASHA corrected a field on the confirm screen. */
    public boolean edited;
}
