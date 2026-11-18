package vn.stagepass.core.wallet;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

final class WalletRepositories {
    private WalletRepositories() {}
}

interface LedgerRepository extends JpaRepository<LedgerEntry, UUID> {
    @Query("select coalesce(sum(e.amount), 0) from LedgerEntry e where e.userId = ?1")
    int balance(UUID userId);

    List<LedgerEntry> findByUserIdOrderByCreatedAtDesc(UUID userId);

    boolean existsByRef(String ref);
}

interface TopupRepository extends JpaRepository<TopupOrder, String> {
    List<TopupOrder> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable page);

    /** Khóa dòng đơn nạp khi xác nhận thanh toán, để hai webhook đến cùng lúc không cộng Xu hai lần. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from TopupOrder o where o.code = ?1")
    Optional<TopupOrder> findForUpdate(String code);
}
