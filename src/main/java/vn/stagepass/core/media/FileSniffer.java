package vn.stagepass.core.media;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/**
 * Nhận diện loại tệp bằng vài byte đầu (không tin vào đuôi tệp hay Content-Type trình duyệt gửi),
 * để không bao giờ phục vụ một tệp HTML/script dưới danh nghĩa "ảnh".
 */
final class FileSniffer {
    private FileSniffer() {}

    /** Trả về content type đã xác minh, hoặc null nếu không phải ảnh/video được hỗ trợ. */
    static String sniff(InputStream in) throws IOException {
        byte[] h = in.readNBytes(16);
        if (h.length < 12) return null;
        if (h[0] == (byte) 0xFF && h[1] == (byte) 0xD8 && h[2] == (byte) 0xFF) return "image/jpeg";
        if (startsWith(h, 0, new byte[] {(byte) 0x89, 'P', 'N', 'G'})) return "image/png";
        if (startsWith(h, 0, "GIF8".getBytes())) return "image/gif";
        if (startsWith(h, 0, "RIFF".getBytes()) && startsWith(h, 8, "WEBP".getBytes())) return "image/webp";
        if (startsWith(h, 0, new byte[] {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3})) return "video/webm";
        if (startsWith(h, 4, "ftyp".getBytes())) {
            String brand = new String(Arrays.copyOfRange(h, 8, 12));
            if (brand.startsWith("qt")) return "video/quicktime";
            if (brand.startsWith("heic") || brand.startsWith("heix") || brand.startsWith("mif1")) return "image/heic";
            return "video/mp4";
        }
        return null;
    }

    private static boolean startsWith(byte[] data, int offset, byte[] prefix) {
        if (data.length < offset + prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) if (data[offset + i] != prefix[i]) return false;
        return true;
    }
}
