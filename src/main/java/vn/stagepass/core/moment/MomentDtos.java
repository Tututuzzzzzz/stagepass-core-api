package vn.stagepass.core.moment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.stagepass.core.media.MediaService.MediaDto;
import vn.stagepass.core.moment.Moment.Palette;
import vn.stagepass.core.moment.Moment.Song;

/** Kiểu dữ liệu gửi / nhận — cùng tên trường với kiểu Moment của web-app. */
public final class MomentDtos {
    private MomentDtos() {}

    public record MomentDto(
            UUID id, String slug, MomentType type, String artist, String title, LocalDate date,
            String venue, String city, String country, Double lat, Double lng,
            String zone, String seat, String gate, Palette palette, String lightstick,
            String mood, String diary, List<Song> setlist, List<MediaDto> media, List<String> keepsakes,
            Visibility visibility, Boolean hidden, String hiddenReason) {

        /** hidden / hiddenReason chỉ có mặt khi admin đã ẩn kỷ niệm (người xem lúc đó luôn là chủ). */
        public static MomentDto of(Moment m, List<MediaDto> media) {
            boolean hidden = m.getHiddenAt() != null;
            return new MomentDto(m.getId(), m.getSlug(), m.getType(), m.getArtist(), m.getTitle(), m.getDate(),
                    m.getVenue(), m.getCity(), m.getCountry(), m.getLat(), m.getLng(),
                    m.getZone(), m.getSeat(), m.getGate(), m.getPalette(), m.getLightstick(),
                    m.getMood(), m.getDiary(), m.getSetlist(), media, m.getKeepsakes(), m.getVisibility(),
                    hidden ? Boolean.TRUE : null, hidden ? m.getHiddenReason() : null);
        }
    }

    public record PaletteIn(
            @NotNull @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Màu không hợp lệ") String a,
            @NotNull @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Màu không hợp lệ") String b,
            @NotNull @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Màu không hợp lệ") String c,
            @Pattern(regexp = "^(orb|heart|star|crown|ring|bar)$", message = "Hình lightstick không hợp lệ") String shape) {}

    public record SongIn(
            @NotBlank(message = "Tên bài không được trống") @Size(max = 120) String title,
            @Size(max = 80) String note,
            Boolean encore,
            @Size(max = 300) String link) {}

    /** Ảnh trong kỷ niệm, theo đúng thứ tự hiển thị. id là tệp đã tải lên qua /api/v1/media. */
    public record MediaRef(@NotNull UUID id, @Size(max = 80) String caption) {}

    public record MomentRequest(
            @NotNull(message = "Hãy chọn loại sự kiện") MomentType type,
            @NotBlank(message = "Hãy nhập tên nghệ sĩ hoặc sự kiện") @Size(max = 40, message = "Tối đa 40 ký tự") String artist,
            @NotBlank(message = "Hãy nhập tên đêm diễn") @Size(max = 80, message = "Tối đa 80 ký tự") String title,
            @NotNull(message = "Hãy chọn ngày") LocalDate date,
            @NotBlank(message = "Hãy nhập nơi diễn ra") @Size(max = 120) String venue,
            @NotBlank(message = "Hãy nhập thành phố") @Size(max = 80) String city,
            @Size(max = 80) String country,
            @DecimalMin("-90") @DecimalMax("90") Double lat,
            @DecimalMin("-180") @DecimalMax("180") Double lng,
            @Size(max = 16) String zone,
            @Size(max = 24) String seat,
            @Size(max = 10) String gate,
            @NotNull @Valid PaletteIn palette,
            @Size(max = 24) String lightstick,
            @Size(max = 60) String mood,
            @Size(max = 4000, message = "Nhật ký tối đa 4000 ký tự") String diary,
            @Size(max = 100, message = "Setlist tối đa 100 bài") List<@Valid SongIn> setlist,
            @Size(max = 200, message = "Tối đa 200 ảnh và video") List<@Valid MediaRef> media,
            @Size(max = 30) List<@NotBlank @Size(max = 30) String> keepsakes,
            Visibility visibility) {}

    public record ProfileDto(
            String username, String name, String bio, String avatarUrl, boolean owner, List<MomentDto> moments) {}

    /** Chủ của một kỷ niệm trên trang khám phá. */
    public record OwnerDto(String username, String name, String avatarUrl) {}

    public record ExploreItem(OwnerDto owner, MomentDto moment) {}

    /** Số liệu tổng của cả cộng đồng (đếm cả kỷ niệm riêng tư, chỉ trả về con số). */
    public record CommunityStats(long moments, long users, long artists, long cities, long songs) {}

    public record ExploreDto(List<ExploreItem> moments, CommunityStats stats) {}
}
