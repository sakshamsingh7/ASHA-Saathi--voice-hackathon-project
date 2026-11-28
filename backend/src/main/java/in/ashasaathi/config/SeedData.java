package in.ashasaathi.config;

import in.ashasaathi.domain.AuditEntry;
import in.ashasaathi.domain.Beneficiary;
import in.ashasaathi.repo.AuditRepository;
import in.ashasaathi.repo.BeneficiaryRepository;
import in.ashasaathi.repo.VisitRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDate;

/**
 * A believable village list so the app is never empty on first run, and the
 * same seeding logic the demo-reset endpoint calls to start a clean walkthrough.
 * All names and numbers are invented. No real health data is used.
 */
@Configuration
public class SeedData implements CommandLineRunner {

    private final BeneficiaryRepository beneficiaries;
    private final VisitRepository visits;
    private final AuditRepository audit;

    public SeedData(BeneficiaryRepository beneficiaries, VisitRepository visits, AuditRepository audit) {
        this.beneficiaries = beneficiaries;
        this.visits = visits;
        this.audit = audit;
    }

    @Override
    public void run(String... args) {
        if (beneficiaries.count() == 0) seed();
    }

    /** Wipes everything and plants a fresh village list. Used at boot and by /api/demo/reset. */
    public void seed() {
        visits.deleteAll();
        audit.deleteAll();
        beneficiaries.deleteAll();

        LocalDate today = LocalDate.now();

        beneficiaries.save(pregnant("Sunita Pawar", 24, "Wadgaon", today.minusMonths(7).minusDays(4), false, null));
        beneficiaries.save(pregnant("Rekha Jadhav", 29, "Wadgaon", today.minusMonths(8).minusDays(10), true,
                "BP 150/96 recorded at last visit"));
        beneficiaries.save(pregnant("Mangal Shinde", 21, "Kolewadi", today.minusMonths(4).minusDays(2), false, null));
        beneficiaries.save(pregnant("Asha Devi", 31, "Kolewadi", today.minusMonths(9).minusDays(1), true,
                "Hb 6.8, severe anaemia"));
        beneficiaries.save(pregnant("Kavita More", 26, "Wadgaon", today.minusMonths(1).minusDays(6), false, null));

        beneficiaries.save(newborn("Baby of Shobha Kale", "Wadgaon", today.minusDays(6), "FACILITY"));
        beneficiaries.save(newborn("Baby of Pooja Gaikwad", "Kolewadi", today.minusDays(21), "HOME"));
        beneficiaries.save(newborn("Baby of Nanda Patil", "Wadgaon", today.minusDays(2), "FACILITY"));

        beneficiaries.save(child("Aarav Bhosale", "Wadgaon", today.minusMonths(6).minusDays(3)));
        beneficiaries.save(child("Sai Chavan", "Kolewadi", today.minusMonths(9).minusDays(8)));
        beneficiaries.save(child("Vihaan Jagtap", "Wadgaon", today.minusDays(45)));

        beneficiaries.save(adult("Vithal Kamble", 52, "Kolewadi"));
        beneficiaries.save(adult("Shahu Gaikwad", 47, "Wadgaon"));
        beneficiaries.save(adult("Manisha Thorat", 33, "Kolewadi"));

        audit.save(new AuditEntry("SEEDED", null, "Demo village list loaded: Wadgaon and Kolewadi"));
    }

    private Beneficiary pregnant(String name, int age, String village, LocalDate lmp,
                                 boolean highRisk, String reason) {
        Beneficiary b = new Beneficiary(name, "PREGNANT", village);
        b.age = age;
        b.lmp = lmp;
        b.edd = lmp.plusDays(280);
        b.highRisk = highRisk;
        b.highRiskReason = reason;
        b.rchId = "RCH" + (100000 + Math.abs(name.hashCode() % 89999));
        return b;
    }

    private Beneficiary newborn(String name, String village, LocalDate birth, String place) {
        Beneficiary b = new Beneficiary(name, "NEWBORN", village);
        b.birthDate = birth;
        b.deliveryDate = birth;
        b.deliveryPlace = place;
        return b;
    }

    private Beneficiary child(String name, String village, LocalDate birth) {
        Beneficiary b = new Beneficiary(name, "CHILD", village);
        b.birthDate = birth;
        return b;
    }

    /** Adults are the pool for TB screening, family planning and CBAC/NCD screening. */
    private Beneficiary adult(String name, int age, String village) {
        Beneficiary b = new Beneficiary(name, "ADULT", village);
        b.age = age;
        return b;
    }
}
