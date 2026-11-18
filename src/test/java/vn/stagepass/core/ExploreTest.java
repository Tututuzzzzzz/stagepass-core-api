package vn.stagepass.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Trang chủ chỉ hiện kỷ niệm công khai của tài khoản đang hoạt động. */
class ExploreTest extends ApiTestBase {

    @Test
    void chiHienKyNiemCongKhai() throws Exception {
        Session s = register();
        String pub = create(s, "public", "Đêm công khai " + s.username());
        create(s, "private", "Đêm riêng tư " + s.username());
        create(s, "unlisted", "Đêm có link " + s.username());

        JsonNode r = body(mvc.perform(get("/api/v1/explore?limit=24")).andExpect(status().isOk()).andReturn());
        List<String> titles = new ArrayList<>();
        r.get("moments").forEach(x -> titles.add(x.get("moment").get("title").asText()));
        assertThat(titles).contains(pub).noneMatch(t -> t.startsWith("Đêm riêng tư") || t.startsWith("Đêm có link"));

        JsonNode mine = null;
        for (JsonNode x : r.get("moments")) if (x.get("moment").get("title").asText().equals(pub)) mine = x;
        assertThat(mine.get("owner").get("username").asText()).isEqualTo(s.username());
        // số liệu đếm cả kỷ niệm riêng tư
        assertThat(r.get("stats").get("moments").asLong()).isGreaterThanOrEqualTo(3);
        assertThat(r.get("stats").get("songs").asLong()).isGreaterThanOrEqualTo(3);
    }

    private String create(Session s, String visibility, String title) throws Exception {
        String req = json.writeValueAsString(Map.of("type", "concert", "artist", "NOVA:ON", "title", title, "date", "2026-07-19",
                "venue", "Mỹ Đình", "city", "Hà Nội", "palette", Map.of("a", "#ff2d95", "b", "#8b5cf6", "c", "#22d3ee"),
                "setlist", List.of(Map.of("title", "Orbit")), "visibility", visibility, "media", List.of()));
        mvc.perform(post("/api/v1/moments").cookie(s.cookie()).contentType(MediaType.APPLICATION_JSON).content(req))
                .andExpect(status().isCreated());
        return title;
    }
}
