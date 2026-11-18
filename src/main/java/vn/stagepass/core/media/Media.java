package vn.stagepass.core.media;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "media")
public class Media {
    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "moment_id")
    private UUID momentId;

    @Column(nullable = false)
    private String kind; // photo | video

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "storage_key", nullable = false)
    private String storageKey;

    @Column(name = "thumb_key")
    private String thumbKey;

    @Column(name = "thumb_bytes", nullable = false)
    private long thumbBytes;

    @Column(nullable = false)
    private String aspect = "square";

    @Column(nullable = false)
    private String caption = "";

    @Column(name = "taken_time")
    private String takenTime;

    @Column(nullable = false)
    private int position;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Media() {}

    public Media(UUID id, UUID ownerId, String kind, String contentType, long sizeBytes, String storageKey) {
        this.id = id;
        this.ownerId = ownerId;
        this.kind = kind;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.storageKey = storageKey;
    }

    public UUID getId() { return id; }
    public UUID getOwnerId() { return ownerId; }
    public UUID getMomentId() { return momentId; }
    public void setMomentId(UUID momentId) { this.momentId = momentId; }
    public String getKind() { return kind; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public String getStorageKey() { return storageKey; }
    public String getThumbKey() { return thumbKey; }
    public void setThumb(String key, long bytes) { this.thumbKey = key; this.thumbBytes = bytes; }
    public long getThumbBytes() { return thumbBytes; }
    public String getAspect() { return aspect; }
    public void setAspect(String aspect) { this.aspect = aspect; }
    public String getCaption() { return caption; }
    public void setCaption(String caption) { this.caption = caption; }
    public String getTakenTime() { return takenTime; }
    public void setTakenTime(String takenTime) { this.takenTime = takenTime; }
    public int getPosition() { return position; }
    public void setPosition(int position) { this.position = position; }
    public Instant getCreatedAt() { return createdAt; }
}
