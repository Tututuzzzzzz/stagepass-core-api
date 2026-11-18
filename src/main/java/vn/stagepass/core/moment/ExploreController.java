package vn.stagepass.core.moment;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.stagepass.core.moment.MomentDtos.ExploreDto;

/** Dữ liệu cho trang chủ: kỷ niệm công khai mới nhất và số liệu chung của cộng đồng. Không cần đăng nhập. */
@RestController
public class ExploreController {
    private final MomentService moments;

    public ExploreController(MomentService moments) {
        this.moments = moments;
    }

    @GetMapping("/api/v1/explore")
    public ExploreDto explore(@RequestParam(defaultValue = "6") int limit) {
        return moments.explore(Math.max(1, Math.min(limit, 24)));
    }
}
