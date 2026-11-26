package vn.stagepass.core.media;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.stagepass.core.config.AppProperties;

/**
 * Đường dẫn tới tệp ảnh / video. Mặc định là đường dẫn tương đối "/api/v1/media/..." (trình duyệt đi qua web-app).
 * Khi đặt MEDIA_BASE_URL (vd. web-app trên Vercel, API trên Render), đường dẫn trỏ thẳng tới API để ảnh / video lớn
 * không phải đi vòng qua máy chủ web-app.
 */
public final class MediaLinks {
    private static volatile String base = "";

    private MediaLinks() {}

    /** Gốc chung của một tệp: thêm "/file" hoặc "/thumb". */
    public static String of(UUID mediaId) {
        return base + "/api/v1/media/" + mediaId;
    }

    public static String file(UUID mediaId) {
        return of(mediaId) + "/file";
    }

    /** Địa chỉ tải tệp lên thẳng API, hoặc null nếu tải qua web-app (đường dẫn tương đối). */
    public static String uploadUrl() {
        return base.isEmpty() ? null : base + "/api/v1/media";
    }

    @Component
    static class Init {
        Init(AppProperties props) {
            base = props.mediaBaseUrl();
        }
    }
}
