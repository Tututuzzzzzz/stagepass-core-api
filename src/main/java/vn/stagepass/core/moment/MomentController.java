package vn.stagepass.core.moment;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.stagepass.core.moment.MomentDtos.MomentDto;
import vn.stagepass.core.moment.MomentDtos.MomentRequest;
import vn.stagepass.core.moment.MomentDtos.ProfileDto;
import vn.stagepass.core.security.CurrentUser;

@RestController
public class MomentController {
    private final MomentService moments;

    public MomentController(MomentService moments) {
        this.moments = moments;
    }

    /** Hồ sơ + danh sách kỷ niệm người xem được phép thấy. */
    @GetMapping("/api/v1/users/{username}")
    public ProfileDto profile(@PathVariable String username) {
        return moments.profile(username.toLowerCase(), CurrentUser.id().orElse(null));
    }

    @GetMapping("/api/v1/users/{username}/moments/{slug}")
    public MomentDto moment(@PathVariable String username, @PathVariable String slug) {
        return moments.get(username.toLowerCase(), slug, CurrentUser.id().orElse(null));
    }

    @PostMapping("/api/v1/moments")
    @ResponseStatus(HttpStatus.CREATED)
    public MomentDto create(@RequestBody @Valid MomentRequest req) {
        return moments.create(CurrentUser.require(), req);
    }

    @PutMapping("/api/v1/moments/{id}")
    public MomentDto update(@PathVariable UUID id, @RequestBody @Valid MomentRequest req) {
        return moments.update(CurrentUser.require(), id, req);
    }

    @DeleteMapping("/api/v1/moments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        moments.delete(CurrentUser.require(), id);
    }
}
