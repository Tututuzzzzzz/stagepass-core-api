package vn.stagepass.core.moment;

import java.text.Normalizer;
import java.util.Collection;
import java.util.Locale;

/** Tạo slug giống web-app: bỏ dấu tiếng Việt, chữ thường, nối bằng gạch ngang. */
public final class Slugs {
    private Slugs() {}

    public static String slugify(String text) {
        String s = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return s.length() > 60 ? s.substring(0, 60).replaceAll("-+$", "") : s;
    }

    public static String unique(String base, Collection<String> taken) {
        String root = slugify(base);
        if (root.isEmpty()) root = "ky-niem";
        String slug = root;
        for (int i = 2; taken.contains(slug); i++) slug = root + "-" + i;
        return slug;
    }
}
