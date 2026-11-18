package vn.stagepass.core.report;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<Report, UUID> {
    boolean existsByMomentIdAndReporterIdAndStatus(UUID momentId, UUID reporterId, Report.Status status);

    List<Report> findByMomentIdAndStatus(UUID momentId, Report.Status status);
}
