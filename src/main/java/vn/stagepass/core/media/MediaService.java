package vn.stagepass.core.media;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.user.User;
import vn.stagepass.core.user.UserRepository;
import vn.stagepass.core.wallet.Catalog;

@Service
public class MediaService {
    private static final Logger log = LoggerFactory.getLogger(MediaService.class);

    static final long MAX_PHOTO = 30 * Catalog.MB;
    static final long MAX_VIDEO = 300 * Catalog.MB;
    static final long MAX_THUMB = 3 * Catalog.MB;
    static final long MAX_AVATAR = 5 * Catalog.MB;
    private static final Set<String> ASPECTS = Set.of("portrait", "landscape", "square");

    private final MediaRepository repo;
    private final UserRepository users;
    private final StorageService storage;

    public MediaService(MediaRepository repo, UserRepository users, StorageService storage) {
        this.repo = repo;
        this.users = users;
        this.storage = storage;
    }

    public record MediaDto(UUID id, String kind, String caption, String aspect, String time, String url, String thumbUrl, long size) {
        public static MediaDto of(Media m) {
            String base = "/api/v1/media/" + m.getId();
            return new MediaDto(m.getId(), m.getKind(), m.getCaption(), m.getAspect(), m.getTakenTime(),
                    base + "/file", m.getThumbKey() != null ? base + "/thumb" : base + "/file", m.getSizeBytes() + m.getThumbBytes());
        }
    }

    public record Usage(long bytes, long count, long quota, boolean vip) {}

    public Usage usage(UUID ownerId) {
        User u = users.findById(ownerId).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
        return new Usage(repo.totalBytes(ownerId), repo.countByOwnerId(ownerId), Catalog.quota(u.isVip()), u.isVip());
    }

    /** Tải lên một ảnh/video (kèm ảnh thu nhỏ tùy chọn). Tệp chưa gắn vào kỷ niệm nào cho tới khi lưu kỷ niệm. */
    @Transactional
    public MediaDto upload(UUID ownerId, MultipartFile file, MultipartFile thumb, String aspect, String time) {
        User owner = users.findById(ownerId).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
        if (file == null || file.isEmpty()) throw ApiException.badRequest("empty_file", "Chưa chọn tệp");

        String type = sniff(file);
        if (type == null || type.equals("image/heic")) {
            throw ApiException.badRequest("unsupported_type",
                    type == null ? "Chỉ thêm được ảnh hoặc video" : "Ảnh chụp từ iPhone cần chuyển sang JPG trước khi tải lên");
        }
        String kind = type.startsWith("video/") ? "video" : "photo";
        long limit = kind.equals("video") ? MAX_VIDEO : MAX_PHOTO;
        if (file.getSize() > limit) {
            throw ApiException.badRequest("too_large", kind.equals("video") ? "Video quá lớn, tối đa 300 MB" : "Ảnh quá lớn, tối đa 30 MB");
        }
        long thumbSize = thumb != null && !thumb.isEmpty() ? thumb.getSize() : 0;
        if (thumbSize > 0) {
            String tt = sniff(thumb);
            if (tt == null || !tt.startsWith("image/") || tt.equals("image/heic") || thumbSize > MAX_THUMB) {
                throw ApiException.badRequest("bad_thumb", "Ảnh thu nhỏ không hợp lệ");
            }
        }

        long quota = Catalog.quota(owner.isVip());
        if (repo.totalBytes(ownerId) + file.getSize() + thumbSize > quota) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "quota_exceeded", owner.isVip()
                    ? "Đã dùng hết 50 GB của gói VIP"
                    : "Đã dùng hết 500 MB của gói Free. Nâng cấp VIP để có thêm dung lượng");
        }

        UUID id = UUID.randomUUID();
        String key = ownerId + "/" + id;
        Media m = new Media(id, ownerId, kind, type, file.getSize(), key);
        m.setAspect(aspect != null && ASPECTS.contains(aspect) ? aspect : "square");
        if (time != null && time.matches("^\\d{2}:\\d{2}$")) m.setTakenTime(time);
        write(key, file);
        if (thumbSize > 0) {
            write(key + ".thumb", thumb);
            m.setThumb(key + ".thumb", thumbSize);
        }
        return MediaDto.of(repo.save(m));
    }

    /** Ảnh đại diện: chỉ nhận ảnh, tối đa 5 MB. Thay ảnh cũ và xóa tệp cũ. */
    @Transactional
    public MediaDto setAvatar(UUID ownerId, MultipartFile file) {
        User u = users.findById(ownerId).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
        if (file == null || file.isEmpty()) throw ApiException.badRequest("empty_file", "Chưa chọn ảnh");
        String type = sniff(file);
        if (type == null || !type.startsWith("image/") || type.equals("image/heic")) {
            throw ApiException.badRequest("unsupported_type", "Hãy chọn ảnh JPG, PNG hoặc WebP");
        }
        if (file.getSize() > MAX_AVATAR) throw ApiException.badRequest("too_large", "Ảnh đại diện tối đa 5 MB");

        UUID id = UUID.randomUUID();
        String key = ownerId + "/avatar-" + id;
        write(key, file);
        Media m = repo.save(new Media(id, ownerId, "photo", type, file.getSize(), key));
        UUID old = u.getAvatarMediaId();
        u.setAvatarMediaId(id);
        if (old != null) repo.findById(old).ifPresent(this::deleteNow);
        return MediaDto.of(m);
    }

    @Transactional
    public void removeAvatar(UUID ownerId) {
        User u = users.findById(ownerId).orElseThrow(() -> ApiException.notFound("Không tìm thấy tài khoản"));
        UUID old = u.getAvatarMediaId();
        u.setAvatarMediaId(null);
        if (old != null) repo.findById(old).ifPresent(this::deleteNow);
    }

    @Transactional
    public void delete(UUID ownerId, UUID mediaId) {
        Media m = repo.findById(mediaId).filter(x -> x.getOwnerId().equals(ownerId))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy tệp"));
        deleteNow(m);
    }

    public Media get(UUID id) {
        return repo.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy tệp"));
    }

    public StorageService storage() {
        return storage;
    }

    /** Xóa bản ghi; tệp thật bị xóa sau khi giao dịch ghi thành công. */
    @Transactional
    public void deleteNow(Media m) {
        repo.delete(m);
        deleteFiles(List.of(m));
    }

    /**
     * Xóa tệp thật của danh sách media (bản ghi đã/sẽ bị xóa). Nếu đang trong giao dịch thì chờ tới khi
     * giao dịch ghi xong mới xóa, để lỡ giao dịch bị hủy thì tệp vẫn còn nguyên.
     */
    public void deleteFiles(List<Media> list) {
        Runnable task = () -> {
            for (Media m : list) {
                try {
                    storage.delete(m.getStorageKey());
                    storage.delete(m.getThumbKey());
                } catch (RuntimeException e) {
                    log.warn("Không xóa được tệp {}", m.getStorageKey(), e);
                }
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    /** Mỗi giờ dọn các tệp tải lên mà không được lưu vào kỷ niệm nào sau 24 giờ. */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    @Transactional
    public void cleanupOrphans() {
        List<Media> orphans = repo.findOrphans(Instant.now().minus(24, ChronoUnit.HOURS));
        orphans.forEach(this::deleteNow);
        if (!orphans.isEmpty()) log.info("Đã dọn {} tệp không được dùng", orphans.size());
    }

    private static String sniff(MultipartFile f) {
        try (InputStream in = new BufferedInputStream(f.getInputStream())) {
            return FileSniffer.sniff(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void write(String key, MultipartFile f) {
        try (InputStream in = f.getInputStream()) {
            storage.put(key, in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
