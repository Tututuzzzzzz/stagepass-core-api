package vn.stagepass.core.moment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "moments")
public class Moment {
    /** Lightstick: ba màu hex + hình dáng đầu đèn (orb, heart, star, crown, ring, bar). */
    public record Palette(String a, String b, String c, String shape) {}

    /** Một bài trong setlist. link: YouTube / Spotify để phát lại. */
    public record Song(String title, String note, Boolean encore, String link) {}

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(nullable = false)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MomentType type;

    @Column(nullable = false) private String artist;
    @Column(nullable = false) private String title;

    @Column(name = "event_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false) private String venue;
    @Column(nullable = false) private String city;
    @Column(nullable = false) private String country = "";
    private Double lat;
    private Double lng;
    private String zone;
    private String seat;
    private String gate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Palette palette;

    @Column(nullable = false) private String lightstick = "";
    @Column(nullable = false) private String mood = "";
    @Column(nullable = false) private String diary = "";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private List<Song> setlist = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private List<String> keepsakes = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Visibility visibility = Visibility.PRIVATE;

    /** Admin ẩn do vi phạm: chỉ chủ còn thấy. */
    @Column(name = "hidden_at")
    private Instant hiddenAt;

    @Column(name = "hidden_reason")
    private String hiddenReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected Moment() {}

    public Moment(UUID ownerId, String slug) {
        this.id = UUID.randomUUID();
        this.ownerId = ownerId;
        this.slug = slug;
    }

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Instant getHiddenAt() { return hiddenAt; }
    public String getHiddenReason() { return hiddenReason; }
    public void hide(String reason) { this.hiddenAt = Instant.now(); this.hiddenReason = reason; }
    public void unhide() { this.hiddenAt = null; this.hiddenReason = null; }
    public UUID getOwnerId() { return ownerId; }
    public String getSlug() { return slug; }
    public MomentType getType() { return type; }
    public void setType(MomentType type) { this.type = type; }
    public String getArtist() { return artist; }
    public void setArtist(String artist) { this.artist = artist; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public String getVenue() { return venue; }
    public void setVenue(String venue) { this.venue = venue; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }
    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }
    public Double getLng() { return lng; }
    public void setLng(Double lng) { this.lng = lng; }
    public String getZone() { return zone; }
    public void setZone(String zone) { this.zone = zone; }
    public String getSeat() { return seat; }
    public void setSeat(String seat) { this.seat = seat; }
    public String getGate() { return gate; }
    public void setGate(String gate) { this.gate = gate; }
    public Palette getPalette() { return palette; }
    public void setPalette(Palette palette) { this.palette = palette; }
    public String getLightstick() { return lightstick; }
    public void setLightstick(String lightstick) { this.lightstick = lightstick; }
    public String getMood() { return mood; }
    public void setMood(String mood) { this.mood = mood; }
    public String getDiary() { return diary; }
    public void setDiary(String diary) { this.diary = diary; }
    public List<Song> getSetlist() { return setlist; }
    public void setSetlist(List<Song> setlist) { this.setlist = setlist; }
    public List<String> getKeepsakes() { return keepsakes; }
    public void setKeepsakes(List<String> keepsakes) { this.keepsakes = keepsakes; }
    public Visibility getVisibility() { return visibility; }
    public void setVisibility(Visibility visibility) { this.visibility = visibility; }
}
