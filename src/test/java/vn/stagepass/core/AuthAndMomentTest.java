package vn.stagepass.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

class AuthAndMomentTest extends ApiTestBase {

    @Test
    void dangKyNhanXuChaoMungVaCookieHttpOnly() throws Exception {
        Session s = register();
        assertThat(s.user().get("balance").asInt()).isEqualTo(20);
        assertThat(s.cookie().isHttpOnly()).isTrue();
        mvc.perform(get("/api/v1/me").cookie(s.cookie())).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(s.username()));
    }

    @Test
    void dangNhapSaiKhongLoEmailNaoDaDangKy() throws Exception {
        Session s = register();
        String wrongPw = json.writeValueAsString(Map.of("email", s.username() + "@gmail.com", "password", "sai12345"));
        String noUser = json.writeValueAsString(Map.of("email", "khongco@gmail.com", "password", "sai12345"));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrongPw))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Email hoặc mật khẩu không đúng"));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(noUser))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Email hoặc mật khẩu không đúng"));
    }

    @Test
    void cookieHongVanXemDuocTrangCongKhai() throws Exception {
        Session s = register();
        mvc.perform(get("/api/v1/users/" + s.username()).cookie(new Cookie("sp_session", "rac.rac.rac")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.owner").value(false));
    }

    @Test
    void tepHtmlDoiLotAnhBiTuChoi() throws Exception {
        Session s = register();
        var evil = new MockMultipartFile("file", "a.png", "image/png", "<html><script>alert(1)</script></html>".getBytes());
        mvc.perform(multipart("/api/v1/media").file(evil).cookie(s.cookie())).andExpect(status().isBadRequest());
    }

    @Test
    void quyenXemKyNiemVaAnhTheoThuTu() throws Exception {
        Session s = register();
        String m1 = upload(s);
        String m2 = upload(s);

        String priv = moment("Orbit Hà Nội", "private", List.of(Map.of("id", m2, "caption", "Encore"), Map.of("id", m1)));
        var r = mvc.perform(post("/api/v1/moments").cookie(s.cookie()).contentType(MediaType.APPLICATION_JSON).content(priv))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("nova-on-ha-noi-2026"))
                .andExpect(jsonPath("$.media[0].id").value(m2))
                .andExpect(jsonPath("$.media[0].caption").value("Encore"))
                .andExpect(jsonPath("$.media[1].id").value(m1))
                .andReturn();
        String id = body(r).get("id").asText();
        mvc.perform(post("/api/v1/moments").cookie(s.cookie()).contentType(MediaType.APPLICATION_JSON)
                        .content(moment("Orbit Seoul", "public", List.of())))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.slug").value("nova-on-ha-noi-2026-2"));

        // khách: chỉ thấy kỷ niệm công khai; link riêng tư → 404
        mvc.perform(get("/api/v1/users/" + s.username())).andExpect(jsonPath("$.moments.length()").value(1));
        mvc.perform(get("/api/v1/users/" + s.username() + "/moments/nova-on-ha-noi-2026")).andExpect(status().isNotFound());
        // chủ: thấy cả hai
        mvc.perform(get("/api/v1/users/" + s.username()).cookie(s.cookie())).andExpect(jsonPath("$.moments.length()").value(2));

        // bỏ một ảnh khỏi kỷ niệm → ảnh đó bị xóa hẳn
        mvc.perform(put("/api/v1/moments/" + id).cookie(s.cookie()).contentType(MediaType.APPLICATION_JSON)
                        .content(moment("Orbit Hà Nội", "private", List.of(Map.of("id", m1)))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.media.length()").value(1));
        mvc.perform(get("/api/v1/media/" + m2 + "/file")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/media/" + m1 + "/file")).andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void khongDungDuocAnhCuaNguoiKhac() throws Exception {
        Session a = register();
        Session b = register();
        String m = upload(a);
        mvc.perform(post("/api/v1/moments").cookie(b.cookie()).contentType(MediaType.APPLICATION_JSON)
                        .content(moment("Trộm ảnh", "public", List.of(Map.of("id", m)))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void linkNhacLaBiTuChoi() throws Exception {
        Session s = register();
        String body = json.writeValueAsString(Map.of("type", "concert", "artist", "A", "title", "B", "date", "2026-01-01",
                "venue", "V", "city", "Hà Nội", "palette", Map.of("a", "#ff2d95", "b", "#8b5cf6", "c", "#22d3ee"),
                "setlist", List.of(Map.of("title", "X", "link", "https://evil.com/x"))));
        mvc.perform(post("/api/v1/moments").cookie(s.cookie()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("bad_link"));
    }

    private String upload(Session s) throws Exception {
        var file = new MockMultipartFile("file", "a.png", "image/png", PNG);
        return body(mvc.perform(multipart("/api/v1/media").file(file).param("aspect", "portrait").cookie(s.cookie()))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
    }

    private String moment(String title, String visibility, List<Map<String, String>> media) throws Exception {
        return json.writeValueAsString(Map.of("type", "concert", "artist", "NOVA:ON", "title", title, "date", "2026-07-19",
                "venue", "Mỹ Đình", "city", "Hà Nội", "palette", Map.of("a", "#ff2d95", "b", "#8b5cf6", "c", "#22d3ee"),
                "visibility", visibility, "media", media));
    }
}
