package vn.stagepass.core.moment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MomentRepository extends JpaRepository<Moment, UUID> {
    List<Moment> findByOwnerIdOrderByDateDesc(UUID ownerId);

    List<Moment> findByOwnerIdAndVisibilityAndHiddenAtIsNullOrderByDateDesc(UUID ownerId, Visibility visibility);

    Optional<Moment> findByOwnerIdAndSlug(UUID ownerId, String slug);

    /** Kỷ niệm công khai, chưa bị ẩn, của tài khoản đang hoạt động; mới tạo trước. */
    @Query("""
            select m from Moment m, vn.stagepass.core.user.User u
            where u.id = m.ownerId and m.visibility = vn.stagepass.core.moment.Visibility.PUBLIC
              and m.hiddenAt is null and u.status = vn.stagepass.core.user.User.Status.ACTIVE
            order by m.createdAt desc""")
    List<Moment> latestPublic(Pageable page);

    @Query(value = """
            select count(*) as moments,
                   count(distinct m.owner_id) as users,
                   count(distinct lower(m.artist)) as artists,
                   count(distinct lower(m.city)) as cities,
                   coalesce(sum(jsonb_array_length(m.setlist)), 0) as songs
            from moments m join users u on u.id = m.owner_id
            where u.status = 'ACTIVE' and m.hidden_at is null""", nativeQuery = true)
    List<Object[]> communityStats();

    @Query("select m.slug from Moment m where m.ownerId = ?1")
    List<String> slugsOf(UUID ownerId);
}
