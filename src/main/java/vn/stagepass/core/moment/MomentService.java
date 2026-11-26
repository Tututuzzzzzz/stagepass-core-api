package vn.stagepass.core.moment;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.media.Media;
import vn.stagepass.core.media.MediaRepository;
import vn.stagepass.core.media.MediaService;
import vn.stagepass.core.media.MediaService.MediaDto;
import vn.stagepass.core.moment.Moment.Palette;
import vn.stagepass.core.moment.Moment.Song;
import vn.stagepass.core.moment.MomentDtos.CommunityStats;
import vn.stagepass.core.moment.MomentDtos.ExploreDto;
import vn.stagepass.core.moment.MomentDtos.ExploreItem;
import vn.stagepass.core.moment.MomentDtos.MediaRef;
import vn.stagepass.core.moment.MomentDtos.MomentDto;
import vn.stagepass.core.moment.MomentDtos.MomentRequest;
import vn.stagepass.core.moment.MomentDtos.OwnerDto;
import vn.stagepass.core.moment.MomentDtos.ProfileDto;
import vn.stagepass.core.user.User;
import vn.stagepass.core.user.UserRepository;

@Service
public class MomentService {
    private static final Set<String> MUSIC_HOSTS = Set.of("youtube.com", "youtu.be", "open.spotify.com");

    private final MomentRepository moments;
    private final MediaRepository mediaRepo;
    private final MediaService media;
    private final UserRepository users;

    public MomentService(MomentRepository moments, MediaRepository mediaRepo, MediaService media, UserRepository users) {
        this.moments = moments;
        this.mediaRepo = mediaRepo;
        this.media = media;
        this.users = users;
    }

    // ---------- xem ----------

    /** Hồ sơ công khai. Chủ hồ sơ thấy mọi kỷ niệm; người khác chỉ thấy kỷ niệm công khai. */
    @Transactional(readOnly = true)
    public ProfileDto profile(String username, UUID viewerId) {
        User u = visibleUser(username, viewerId);
        boolean owner = u.getId().equals(viewerId);
        List<Moment> list = owner
                ? moments.findByOwnerIdOrderByDateDesc(u.getId())
                : moments.findByOwnerIdAndVisibilityAndHiddenAtIsNullOrderByDateDesc(u.getId(), Visibility.PUBLIC);
        return new ProfileDto(u.getUsername(), u.getDisplayName(), u.getBio(), avatarUrl(u), owner, withMedia(list));
    }

    /**
     * Một kỷ niệm theo đường link. Riêng tư hoặc bị admin ẩn: chỉ chủ xem được. Ai có link / công khai: ai cũng xem được.
     * Không có quyền thì trả 404 (không để lộ là kỷ niệm có tồn tại).
     */
    @Transactional(readOnly = true)
    public MomentDto get(String username, String slug, UUID viewerId) {
        User u = visibleUser(username, viewerId);
        Moment m = moments.findByOwnerIdAndSlug(u.getId(), slug)
                .filter(x -> u.getId().equals(viewerId) || (x.getVisibility() != Visibility.PRIVATE && x.getHiddenAt() == null))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy kỷ niệm"));
        return withMedia(List.of(m)).get(0);
    }

    /** Trang chủ: kỷ niệm công khai mới nhất kèm chủ, và số liệu chung. */
    @Transactional(readOnly = true)
    public ExploreDto explore(int limit) {
        List<Moment> list = moments.latestPublic(org.springframework.data.domain.PageRequest.of(0, limit));
        Map<UUID, User> owners = users.findAllById(list.stream().map(Moment::getOwnerId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(User::getId, x -> x));
        List<MomentDto> dtos = withMedia(list);
        List<ExploreItem> items = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            User o = owners.get(list.get(i).getOwnerId());
            items.add(new ExploreItem(new OwnerDto(o.getUsername(), o.getDisplayName(), avatarUrl(o)), dtos.get(i)));
        }
        Object[] r = moments.communityStats().get(0);
        CommunityStats stats = new CommunityStats(n(r[0]), n(r[1]), n(r[2]), n(r[3]), n(r[4]));
        return new ExploreDto(items, stats);
    }

    private static long n(Object o) {
        return o == null ? 0 : ((Number) o).longValue();
    }

    // ---------- ghi ----------

    @Transactional
    public MomentDto create(UUID ownerId, MomentRequest req) {
        String slug = Slugs.unique(req.artist() + " " + req.city() + " " + req.date().getYear(), moments.slugsOf(ownerId));
        Moment m = new Moment(ownerId, slug);
        apply(m, req, ownerId);
        moments.save(m);
        attachMedia(m, req.media(), ownerId);
        return withMedia(List.of(m)).get(0);
    }

    @Transactional
    public MomentDto update(UUID ownerId, UUID id, MomentRequest req) {
        Moment m = owned(ownerId, id);
        apply(m, req, ownerId);
        attachMedia(m, req.media(), ownerId);
        return withMedia(List.of(m)).get(0);
    }

    @Transactional
    public void delete(UUID ownerId, UUID id) {
        Moment m = owned(ownerId, id);
        List<Media> files = mediaRepo.findByMomentIdOrderByPositionAsc(m.getId());
        moments.delete(m); // bản ghi media bị xóa theo khóa ngoại ON DELETE CASCADE
        media.deleteFiles(files);
    }

    // ---------- nội bộ ----------

    private User visibleUser(String username, UUID viewerId) {
        return users.findByUsername(username)
                .filter(u -> u.getStatus() == User.Status.ACTIVE || u.getId().equals(viewerId))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy người dùng"));
    }

    private Moment owned(UUID ownerId, UUID id) {
        return moments.findById(id).filter(m -> m.getOwnerId().equals(ownerId))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy kỷ niệm"));
    }

    private void apply(Moment m, MomentRequest r, UUID ownerId) {
        m.setType(r.type());
        m.setArtist(r.artist().trim());
        m.setTitle(r.title().trim());
        m.setDate(r.date());
        m.setVenue(r.venue().trim());
        m.setCity(r.city().trim());
        m.setCountry(trim(r.country()));
        boolean coords = r.lat() != null && r.lng() != null;
        m.setLat(coords ? r.lat() : null);
        m.setLng(coords ? r.lng() : null);
        m.setZone(blankToNull(r.zone()));
        m.setSeat(blankToNull(r.seat()));
        m.setGate(blankToNull(r.gate()));
        m.setPalette(new Palette(r.palette().a(), r.palette().b(), r.palette().c(), r.palette().shape()));
        m.setLightstick(trim(r.lightstick()));
        m.setMood(trim(r.mood()));
        m.setDiary(trim(r.diary()));
        List<Song> songs = new ArrayList<>();
        if (r.setlist() != null) {
            for (var s : r.setlist()) {
                String link = blankToNull(s.link());
                if (link != null && !isMusicLink(link)) {
                    throw ApiException.badRequest("bad_link", "Link “" + s.title() + "” chưa phát được, hãy dùng link YouTube hoặc Spotify");
                }
                songs.add(new Song(s.title().trim(), blankToNull(s.note()), Boolean.TRUE.equals(s.encore()) ? true : null, link));
            }
        }
        m.setSetlist(songs);
        m.setKeepsakes(r.keepsakes() == null ? new ArrayList<>()
                : r.keepsakes().stream().map(String::trim).distinct().collect(Collectors.toCollection(ArrayList::new)));
        if (r.visibility() != null) {
            m.setVisibility(r.visibility());
        } else if (m.getVisibility() == null) {
            m.setVisibility(users.findById(ownerId).map(u -> u.getPrefs().defaultVisibility()).filter(Objects::nonNull).orElse(Visibility.PRIVATE));
        }
    }

    /**
     * Gắn danh sách ảnh (theo thứ tự) vào kỷ niệm. Mỗi ảnh phải là của chính người dùng và chưa thuộc
     * kỷ niệm khác. Ảnh trước đây thuộc kỷ niệm này mà không còn trong danh sách sẽ bị xóa.
     */
    private void attachMedia(Moment m, List<MediaRef> refs, UUID ownerId) {
        List<MediaRef> list = refs == null ? List.of() : refs;
        Set<UUID> wanted = new HashSet<>();
        Map<UUID, Media> found = new LinkedHashMap<>();
        mediaRepo.findAllById(list.stream().map(MediaRef::id).toList()).forEach(x -> found.put(x.getId(), x));
        int pos = 0;
        for (MediaRef ref : list) {
            Media x = found.get(ref.id());
            if (x == null || !x.getOwnerId().equals(ownerId) || (x.getMomentId() != null && !x.getMomentId().equals(m.getId()))) {
                throw ApiException.badRequest("bad_media", "Có ảnh không hợp lệ, hãy tải lại ảnh đó");
            }
            if (!wanted.add(x.getId())) continue;
            x.setMomentId(m.getId());
            x.setPosition(pos++);
            x.setCaption(trim(ref.caption()));
        }
        List<Media> removed = mediaRepo.findByMomentIdOrderByPositionAsc(m.getId()).stream()
                .filter(x -> !wanted.contains(x.getId())).toList();
        mediaRepo.deleteAll(removed);
        media.deleteFiles(removed);
    }

    private List<MomentDto> withMedia(List<Moment> list) {
        if (list.isEmpty()) return List.of();
        Map<UUID, List<MediaDto>> byMoment = mediaRepo
                .findByMomentIdInOrderByPositionAsc(list.stream().map(Moment::getId).toList()).stream()
                .collect(Collectors.groupingBy(Media::getMomentId, LinkedHashMap::new,
                        Collectors.mapping(MediaDto::of, Collectors.toList())));
        return list.stream().map(m -> MomentDto.of(m, byMoment.getOrDefault(m.getId(), List.of()))).toList();
    }

    private static String avatarUrl(User u) {
        return u.getAvatarMediaId() == null ? null : vn.stagepass.core.media.MediaLinks.file(u.getAvatarMediaId());
    }

    static boolean isMusicLink(String link) {
        try {
            URI u = URI.create(link.trim());
            if (!"https".equalsIgnoreCase(u.getScheme()) || u.getHost() == null) return false;
            String host = u.getHost().toLowerCase().replaceFirst("^(www|m|music)\\.", "");
            return MUSIC_HOSTS.contains(host);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
