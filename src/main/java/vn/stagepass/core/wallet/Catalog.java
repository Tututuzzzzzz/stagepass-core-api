package vn.stagepass.core.wallet;

import java.util.List;
import java.util.Optional;

/**
 * Bảng giá: gói nạp Xu, gói VIP, hạn mức dung lượng. Giữ đúng các con số web-app đang hiển thị.
 * Xu chỉ là điểm dùng nội bộ: không đổi ra tiền, không chuyển giữa người dùng.
 */
public final class Catalog {
    private Catalog() {}

    public record XuPack(String id, int vnd, int xu, int bonus, String tag) {}

    public record VipPlan(String id, int days, int xu, String label, String tag) {}

    public static final List<XuPack> PACKS = List.of(
            new XuPack("p50", 50_000, 50, 0, null),
            new XuPack("p100", 100_000, 100, 5, null),
            new XuPack("p200", 200_000, 200, 20, "Phổ biến"),
            new XuPack("p500", 500_000, 500, 75, "Lời nhất"));

    public static final List<VipPlan> PLANS = List.of(
            new VipPlan("vip30", 30, 99, "1 tháng", null),
            new VipPlan("vip90", 90, 269, "3 tháng", "Tiết kiệm 9%"),
            new VipPlan("vip365", 365, 990, "1 năm", "Tiết kiệm 17%"));

    public static final long MB = 1024L * 1024;
    public static final long FREE_QUOTA = 500 * MB;
    public static final long VIP_QUOTA = 50 * 1024 * MB;
    public static final int TOPUP_TTL_MIN = 15;
    public static final int WELCOME_BONUS = 20;

    public static long quota(boolean vip) {
        return vip ? VIP_QUOTA : FREE_QUOTA;
    }

    public static Optional<XuPack> pack(String id) {
        return PACKS.stream().filter(p -> p.id().equals(id)).findFirst();
    }

    public static Optional<VipPlan> plan(String id) {
        return PLANS.stream().filter(p -> p.id().equals(id)).findFirst();
    }
}
