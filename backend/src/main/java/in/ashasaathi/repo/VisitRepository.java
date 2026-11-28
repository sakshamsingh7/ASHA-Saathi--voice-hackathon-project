package in.ashasaathi.repo;

import in.ashasaathi.domain.Visit;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface VisitRepository extends JpaRepository<Visit, Long> {
    List<Visit> findByBeneficiaryIdOrderByVisitDateDesc(Long beneficiaryId);
    List<Visit> findByVisitDateBetween(LocalDate from, LocalDate to);
}
