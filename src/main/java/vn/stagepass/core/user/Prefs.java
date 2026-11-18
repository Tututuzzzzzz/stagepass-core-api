package vn.stagepass.core.user;

import vn.stagepass.core.moment.Visibility;

/** Tùy chọn cá nhân, lưu dạng JSON trong cột users.prefs. */
public record Prefs(Visibility defaultVisibility, Boolean stripGps, Boolean showWrapped, Boolean emailDigest) {
    public static final Prefs DEFAULT = new Prefs(Visibility.PRIVATE, true, true, false);

    /** Gộp các trường được gửi lên (khác null) vào tùy chọn hiện tại. */
    public Prefs merge(Prefs patch) {
        if (patch == null) return this;
        return new Prefs(
                patch.defaultVisibility != null ? patch.defaultVisibility : orDefault().defaultVisibility,
                patch.stripGps != null ? patch.stripGps : orDefault().stripGps,
                patch.showWrapped != null ? patch.showWrapped : orDefault().showWrapped,
                patch.emailDigest != null ? patch.emailDigest : orDefault().emailDigest);
    }

    private Prefs orDefault() {
        return new Prefs(
                defaultVisibility != null ? defaultVisibility : DEFAULT.defaultVisibility,
                stripGps != null ? stripGps : DEFAULT.stripGps,
                showWrapped != null ? showWrapped : DEFAULT.showWrapped,
                emailDigest != null ? emailDigest : DEFAULT.emailDigest);
    }
}
