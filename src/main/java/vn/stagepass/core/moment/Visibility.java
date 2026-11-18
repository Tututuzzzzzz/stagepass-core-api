package vn.stagepass.core.moment;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

/** Ai được xem: riêng tư (chỉ chủ), ai có link (không hiện trên hồ sơ), công khai. */
public enum Visibility {
    PRIVATE, UNLISTED, PUBLIC;

    @JsonValue
    public String json() {
        return name().toLowerCase(Locale.ROOT);
    }

    @JsonCreator
    public static Visibility from(String v) {
        return v == null ? null : Visibility.valueOf(v.toUpperCase(Locale.ROOT));
    }
}
