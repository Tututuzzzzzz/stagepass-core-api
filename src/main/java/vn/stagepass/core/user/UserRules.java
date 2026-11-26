package vn.stagepass.core.user;

import java.util.Set;
import java.util.regex.Pattern;

/** Quy tắc tên người dùng / mật khẩu — giống hệt kiểm tra ở web-app để thông báo lỗi nhất quán. */
public final class UserRules {
    private UserRules() {}

    public static final Pattern USERNAME = Pattern.compile("^[a-z0-9](?:[a-z0-9._]{1,22}[a-z0-9])$");
    private static final Set<String> RESERVED = Set.of(
            "admin", "settings", "wallet", "pricing", "login", "signup", "new", "me", "api", "u", "stagepass", "demo",
            "terms", "privacy", "explore", "help", "support");

    /** null nếu hợp lệ, ngược lại là câu báo lỗi. */
    public static String usernameError(String u) {
        if (u == null || u.isBlank()) return "Hãy chọn tên người dùng";
        if (u.length() < 3) return "Ít nhất 3 ký tự";
        if (!USERNAME.matcher(u).matches()) return "Chỉ dùng chữ thường, số, dấu chấm hoặc gạch dưới";
        if (RESERVED.contains(u)) return "Tên này đã có người dùng, hãy chọn tên khác";
        return null;
    }

    public static String passwordError(String p) {
        if (p == null || p.length() < 8) return "Mật khẩu cần ít nhất 8 ký tự";
        if (!p.matches(".*[a-zA-Z].*") || !p.matches(".*\\d.*")) return "Mật khẩu cần có cả chữ và số";
        if (p.length() > 72) return "Mật khẩu tối đa 72 ký tự";
        return null;
    }
}
