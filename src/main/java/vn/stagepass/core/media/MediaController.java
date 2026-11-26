package vn.stagepass.core.media;

import java.time.Duration;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.media.MediaService.MediaDto;
import vn.stagepass.core.security.CurrentUser;

@RestController
@RequestMapping("/api/v1/media")
public class MediaController {
    private final MediaService media;
    private final vn.stagepass.core.security.TokenService tokens;

    public MediaController(MediaService media, vn.stagepass.core.security.TokenService tokens) {
        this.media = media;
        this.tokens = tokens;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MediaDto upload(@RequestPart("file") MultipartFile file,
                           @RequestPart(value = "thumb", required = false) MultipartFile thumb,
                           @RequestParam(required = false) String aspect,
                           @RequestParam(required = false) String time) {
        return media.upload(CurrentUser.require(), file, thumb, aspect, time);
    }

    public record UploadToken(String token, String uploadUrl, java.time.Instant expiresAt) {}

    /**
     * Mã ngắn hạn để tải tệp thẳng lên API. uploadUrl null nghĩa là cứ tải qua web-app như bình thường
     * (MEDIA_BASE_URL chưa đặt, vd. khi chạy trên máy).
     */
    @PostMapping("/upload-token")
    public UploadToken uploadToken() {
        java.util.UUID me = CurrentUser.require();
        return new UploadToken(tokens.issueUpload(me), MediaLinks.uploadUrl(),
                java.time.Instant.now().plus(vn.stagepass.core.security.TokenService.UPLOAD_TTL));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        media.delete(CurrentUser.require(), id);
    }

    /**
     * Phục vụ tệp theo id ngẫu nhiên (không đoán được), giống cách link công khai của R2 hoạt động.
     * Hỗ trợ tải từng đoạn (Range) để tua video.
     */
    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> file(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean download) {
        Media m = media.get(id);
        return serve(m, m.getStorageKey(), m.getContentType(), download);
    }

    @GetMapping("/{id}/thumb")
    public ResponseEntity<Resource> thumb(@PathVariable UUID id) {
        Media m = media.get(id);
        if (m.getThumbKey() == null) return serve(m, m.getStorageKey(), m.getContentType(), false);
        return serve(m, m.getThumbKey(), "image/webp", false);
    }

    private ResponseEntity<Resource> serve(Media m, String key, String type, boolean download) {
        if (!media.storage().exists(key)) throw ApiException.notFound("Tệp không còn tồn tại");
        String ext = switch (type) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/gif" -> "gif";
            case "image/webp" -> "webp";
            case "video/quicktime" -> "mov";
            case "video/webm" -> "webm";
            default -> "mp4";
        };
        ContentDisposition cd = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename("stagepass-" + m.getId() + "." + ext).build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(type))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(media.storage().open(key));
    }
}
