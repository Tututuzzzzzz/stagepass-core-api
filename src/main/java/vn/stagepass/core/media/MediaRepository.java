package vn.stagepass.core.media;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MediaRepository extends JpaRepository<Media, UUID> {
    List<Media> findByMomentIdOrderByPositionAsc(UUID momentId);

    List<Media> findByMomentIdInOrderByPositionAsc(Collection<UUID> momentIds);

    List<Media> findByOwnerId(UUID ownerId);

    @Query("select coalesce(sum(m.sizeBytes + m.thumbBytes), 0) from Media m where m.ownerId = ?1")
    long totalBytes(UUID ownerId);

    long countByOwnerId(UUID ownerId);

    /** Tệp tải lên nhưng không được gắn vào kỷ niệm nào (cũng không phải ảnh đại diện) quá hạn. */
    @Query("""
            select m from Media m where m.momentId is null and m.createdAt < ?1
              and m.id not in (select u.avatarMediaId from User u where u.avatarMediaId is not null)""")
    List<Media> findOrphans(Instant before);
}
