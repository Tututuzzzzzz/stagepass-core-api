package vn.stagepass.core.moment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MomentRepository extends JpaRepository<Moment, UUID> {
    List<Moment> findByOwnerIdOrderByDateDesc(UUID ownerId);

    List<Moment> findByOwnerIdAndVisibilityAndHiddenAtIsNullOrderByDateDesc(UUID ownerId, Visibility visibility);

    Optional<Moment> findByOwnerIdAndSlug(UUID ownerId, String slug);

    @Query("select m.slug from Moment m where m.ownerId = ?1")
    List<String> slugsOf(UUID ownerId);
}
