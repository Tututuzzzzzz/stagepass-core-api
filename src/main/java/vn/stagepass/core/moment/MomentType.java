package vn.stagepass.core.moment;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;

public enum MomentType {
    CONCERT, FESTIVAL, FANMEET, TRIP;

    @JsonValue
    public String json() {
        return name().toLowerCase(Locale.ROOT);
    }

    @JsonCreator
    public static MomentType from(String v) {
        return v == null ? null : MomentType.valueOf(v.toUpperCase(Locale.ROOT));
    }
}
