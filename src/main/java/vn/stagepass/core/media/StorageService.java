package vn.stagepass.core.media;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import vn.stagepass.core.config.AppProperties;

/**
 * Lưu tệp vào một thư mục trên máy. Khi chuyển sang Cloudflare R2 chỉ cần thay lớp này
 * (put/open/delete theo key), phần còn lại giữ nguyên.
 */
@Service
public class StorageService {
    private final Path root;

    public StorageService(AppProperties props) throws IOException {
        this.root = Path.of(props.storageDir()).toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    public void put(String key, InputStream in) {
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Resource open(String key) {
        return new FileSystemResource(resolve(key));
    }

    public boolean exists(String key) {
        return Files.isRegularFile(resolve(key));
    }

    public void delete(String key) {
        if (key == null) return;
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Chặn key kiểu "../" thoát ra ngoài thư mục gốc. */
    private Path resolve(String key) {
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("Khóa lưu trữ không hợp lệ");
        return p;
    }
}
