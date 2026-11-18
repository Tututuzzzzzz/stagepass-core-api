package vn.stagepass.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class AdminTest extends ApiTestBase {
    /** Email trong stagepass.admin-emails của profile test (viết khác hoa thường để kiểm tra so khớp). */
    private static Session admin;

    private Session admin() throws Exception {
        if (admin == null) admin = register("boss@stagepass.test");
        return admin;
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder b) throws Exception {
        return b.cookie(admin().cookie());
    }

    private String js(Object o) throws Exception {
        return json.writeValueAsString(o);
    }

    @Test
    void chiAdminMoiVaoDuocApiQuanTri() throws Exception {
        mvc.perform(get("/api/v1/admin/stats")).andExpect(status().isUnauthorized());
        Session u = register();
        mvc.perform(get("/api/v1/admin/stats").cookie(u.cookie())).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/users/" + u.user().get("id").asText() + "/ban").cookie(u.cookie())
                .contentType(MediaType.APPLICATION_JSON).content(js(Map.of("reason", "x")))).andExpect(status().isForbidden());

        assertThat(admin().user().get("role").asText()).isEqualTo("admin");
        mvc.perform(asAdmin(get("/api/v1/admin/stats"))).andExpect(status().isOk()).andExpect(jsonPath("$.users").isNumber());
        mvc.perform(asAdmin(get("/api/v1/admin/users").param("q", u.username())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].balance").value(20));
        // ký tự đại diện của LIKE không được khớp tất cả
        mvc.perform(asAdmin(get("/api/v1/admin/users").param("q", "%"))).andExpect(jsonPath("$.total").value(0));
        mvc.perform(asAdmin(get("/api/v1/admin/topups").param("status", "lung tung"))).andExpect(status().isBadRequest());
    }

    @Test
    void khoaTaiKhoanCoHieuLucNgayVaMoKhoaDuoc() throws Exception {
        Session u = register();
        String id = u.user().get("id").asText();
        mvc.perform(asAdmin(post("/api/v1/admin/users/" + id + "/ban")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(asAdmin(post("/api/v1/admin/users/" + id + "/ban")).contentType(MediaType.APPLICATION_JSON)
                .content(js(Map.of("reason", "Bán vé lừa đảo")))).andExpect(status().isNoContent());

        // cookie cũ vẫn còn hạn nhưng bị coi như chưa đăng nhập; trang công khai thì không còn
        mvc.perform(get("/api/v1/me").cookie(u.cookie())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/" + u.username())).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(js(Map.of("email", u.username() + "@gmail.com", "password", "matkhau123")))).andExpect(status().isForbidden());
        mvc.perform(asAdmin(get("/api/v1/admin/users").param("status", "banned").param("q", u.username())))
                .andExpect(jsonPath("$.items[0].bannedReason").value("Bán vé lừa đảo"));

        // không tự khóa mình
        mvc.perform(asAdmin(post("/api/v1/admin/users/" + admin().user().get("id").asText() + "/ban"))
                .contentType(MediaType.APPLICATION_JSON).content(js(Map.of("reason", "thử")))).andExpect(status().isBadRequest());

        mvc.perform(asAdmin(post("/api/v1/admin/users/" + id + "/unban"))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/me").cookie(u.cookie())).andExpect(status().isOk());

        JsonNode log = body(mvc.perform(asAdmin(get("/api/v1/admin/audit"))).andReturn());
        assertThat(log.findValuesAsText("action")).contains("user.ban", "user.unban");
    }

    @Test
    void baoCaoGoKyNiemRoiMoLai() throws Exception {
        Session owner = register();
        Session reporter = register();
        JsonNode m = body(mvc.perform(post("/api/v1/moments").cookie(owner.cookie()).contentType(MediaType.APPLICATION_JSON)
                .content(moment("public"))).andExpect(status().isCreated()).andReturn());
        String momentId = m.get("id").asText();
        String url = "/api/v1/users/" + owner.username() + "/moments/" + m.get("slug").asText();
        String report = js(Map.of("momentId", momentId, "reason", "spam", "note", "Bán vé giả"));

        mvc.perform(post("/api/v1/reports").contentType(MediaType.APPLICATION_JSON).content(report)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/reports").cookie(owner.cookie()).contentType(MediaType.APPLICATION_JSON).content(report))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/reports").cookie(reporter.cookie()).contentType(MediaType.APPLICATION_JSON)
                .content(js(Map.of("momentId", momentId, "reason", "other")))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/reports").cookie(reporter.cookie()).contentType(MediaType.APPLICATION_JSON).content(report))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/reports").cookie(reporter.cookie()).contentType(MediaType.APPLICATION_JSON).content(report))
                .andExpect(status().isConflict());

        JsonNode pending = body(mvc.perform(asAdmin(get("/api/v1/admin/reports"))).andExpect(status().isOk()).andReturn());
        JsonNode mine = null;
        for (JsonNode r : pending.get("items")) if (r.get("target").get("momentId").asText().equals(momentId)) mine = r;
        assertThat(mine).isNotNull();
        assertThat(mine.get("reporter").asText()).isEqualTo(reporter.username());
        String reportId = mine.get("id").asText();

        mvc.perform(asAdmin(post("/api/v1/admin/reports/" + reportId + "/resolve")).contentType(MediaType.APPLICATION_JSON)
                .content(js(Map.of("action", "remove")))).andExpect(status().isNoContent());
        mvc.perform(asAdmin(post("/api/v1/admin/reports/" + reportId + "/resolve")).contentType(MediaType.APPLICATION_JSON)
                .content(js(Map.of("action", "dismiss")))).andExpect(status().isConflict());

        // người khác không thấy nữa, chủ vẫn thấy kèm lý do
        mvc.perform(get(url).cookie(reporter.cookie())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/users/" + owner.username())).andExpect(jsonPath("$.moments.length()").value(0));
        mvc.perform(get(url).cookie(owner.cookie())).andExpect(status().isOk())
                .andExpect(jsonPath("$.hidden").value(true)).andExpect(jsonPath("$.hiddenReason").value("Vi phạm: Spam / lừa đảo"));

        mvc.perform(asAdmin(post("/api/v1/admin/reports/" + reportId + "/reopen"))).andExpect(status().isNoContent());
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.hidden").doesNotExist());
    }

    @Test
    void lechTienDuocGhiLaiVaAdminXacNhanTay() throws Exception {
        Session u = register();
        String code = body(mvc.perform(post("/api/v1/wallet/topups").cookie(u.cookie()).contentType(MediaType.APPLICATION_JSON)
                .content(js(Map.of("packId", "p100")))).andReturn()).get("code").asText();
        mvc.perform(post("/api/v1/payments/webhook").header("X-Webhook-Secret", "test-webhook-secret")
                .contentType(MediaType.APPLICATION_JSON).content(js(Map.of("code", code, "amount", 10_000))))
                .andExpect(status().isUnprocessableEntity());

        mvc.perform(asAdmin(get("/api/v1/admin/topups").param("status", "mismatch").param("q", code)))
                .andExpect(jsonPath("$.items[0].status").value("mismatch"))
                .andExpect(jsonPath("$.items[0].receivedVnd").value(10_000));
        mvc.perform(asAdmin(post("/api/v1/admin/topups/" + code + "/approve"))).andExpect(status().isNoContent());
        mvc.perform(asAdmin(post("/api/v1/admin/topups/" + code + "/approve"))).andExpect(status().isConflict());
        // webhook đến lại sau khi đã xác nhận: không cộng thêm
        mvc.perform(post("/api/v1/payments/webhook").header("X-Webhook-Secret", "test-webhook-secret")
                .contentType(MediaType.APPLICATION_JSON).content(js(Map.of("code", code, "amount", 100_000)))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/wallet").cookie(u.cookie())).andExpect(jsonPath("$.balance").value(20 + 105));
    }

    @Test
    void dieuChinhXuKhongDuocAmSoDu() throws Exception {
        Session u = register();
        String id = u.user().get("id").asText();
        mvc.perform(asAdmin(post("/api/v1/admin/users/" + id + "/xu")).contentType(MediaType.APPLICATION_JSON)
                .content(js(Map.of("amount", 50, "note", "Bồi hoàn lỗi tải ảnh")))).andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(70));
        mvc.perform(asAdmin(post("/api/v1/admin/users/" + id + "/xu")).contentType(MediaType.APPLICATION_JSON)
                .content(js(Map.of("amount", -1000, "note", "Thu hồi")))).andExpect(status().isBadRequest());
        mvc.perform(asAdmin(post("/api/v1/admin/users/" + id + "/xu")).contentType(MediaType.APPLICATION_JSON)
                .content(js(Map.of("amount", 5)))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/wallet").cookie(u.cookie()))
                .andExpect(jsonPath("$.balance").value(70))
                .andExpect(jsonPath("$.ledger[0].kind").value("adjust"))
                .andExpect(jsonPath("$.ledger[0].note").value("Bồi hoàn lỗi tải ảnh"));
    }

    @Test
    void adminXoaTepViPham() throws Exception {
        Session u = register();
        var file = new MockMultipartFile("file", "a.png", "image/png", PNG);
        String mediaId = body(mvc.perform(multipart("/api/v1/media").file(file).param("aspect", "square").cookie(u.cookie()))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();

        JsonNode list = body(mvc.perform(asAdmin(get("/api/v1/admin/media").param("kind", "photo"))).andReturn());
        assertThat(list.get("items").findValuesAsText("id")).contains(mediaId);

        mvc.perform(asAdmin(delete("/api/v1/admin/media/" + mediaId))).andExpect(status().isBadRequest());
        mvc.perform(asAdmin(delete("/api/v1/admin/media/" + mediaId)).contentType(MediaType.APPLICATION_JSON)
                .content(js(Map.of("reason", "Ảnh nhạy cảm")))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/media/" + mediaId + "/file")).andExpect(status().isNotFound());
    }

    private String moment(String visibility) throws Exception {
        return json.writeValueAsString(Map.of("type", "concert", "artist", "NOVA:ON", "title", "Orbit Hà Nội", "date", "2026-07-19",
                "venue", "Mỹ Đình", "city", "Hà Nội", "palette", Map.of("a", "#ff2d95", "b", "#8b5cf6", "c", "#22d3ee"),
                "visibility", visibility, "media", List.of()));
    }
}
