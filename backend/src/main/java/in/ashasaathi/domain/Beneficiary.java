package in.ashasaathi.domain;

import jakarta.persistence.*;
import java.time.LocalDate;

/** A person on the ASHA's list: a pregnant woman, a newborn, or a young child. */
@Entity
public class Beneficiary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public String name;
    /** PREGNANT | NEWBORN | CHILD */
    public String type;
    public Integer age;
    public String village;
    public String mobile;
    public String rchId;

    /** Last menstrual period, used to work out ANC due dates. */
    public LocalDate lmp;
    public LocalDate edd;
    public LocalDate deliveryDate;
    /** HOME | FACILITY */
    public String deliveryPlace;
    public LocalDate birthDate;

    public boolean highRisk;
    @Column(length = 500)
    public String highRiskReason;
    /** Household-level context an ASHA might note once and not repeat every visit. */
    @Column(length = 500)
    public String householdNotes;

    public LocalDate createdOn = LocalDate.now();

    public Beneficiary() { }

    public Beneficiary(String name, String type, String village) {
        this.name = name;
        this.type = type;
        this.village = village;
    }
}
