package vn.stagepass.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MvcResult;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.user.GoogleVerifier;
import vn.stagepass.core.user.GoogleVerifier.GoogleUser;
import vn.stagepass.core.user.Mailer;

class PasswordAndGoogleTest extends ApiTestBase {
    @MockitoBean Mailer mailer;
    @MockitoBean GoogleVerifier google;

    private String js(Object o) throws Exception {
        return json.writeValueAsString(o);
    }

    private MvcResult postJson(String path, Object body, Cookie... cookies) throws Exception {
        var req = post(path).contentType(MediaType.APPLICATION_JSON).content(js(body));
        if (cookies.length > 0) req.cookie(cookies);
        return mvc.perform(req).andReturn();
    }

    @Test
    void quenMatKhauDatLaiVaDangXuatPhienCu() throws Exception {
        Session s = register();
        String email = s.user().get("email").asText();

        // email không tồn tại: vẫn 204, không gửi gì
        assertThat(postJson("/api/v1/auth/forgot-password", Map.of("email", "khongco" + UUID.randomUUID() + "@gmail.com"))
                .getResponse().getStatus()).isEqualTo(204);
        verify(mailer, never()).send(anyString(), anyString(), anyString());

        assertThat(postJson("/api/v1/auth/forgot-password", Map.of("email", email.toUpperCase())).getResponse().getStatus()).isEqualTo(204);
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(eq(email), anyString(), text.capture());
        Matcher m = Pattern.compile("reset-password\\?token=([A-Za-z0-9_-]+)").matcher(text.getValue());
        assertThat(m.find()).isTrue();
        String token = m.group(1);

        // mật khẩu yếu bị từ chối, link vẫn còn dùng được
        assertThat(postJson("/api/v1/auth/reset-password", Map.of("token", token, "password", "123")).getResponse().getStatus()).isEqualTo(400);
        MvcResult ok = postJson("/api/v1/auth/reset-password", Map.of("token", token, "password", "matkhaumoi456"));
        assertThat(ok.getResponse().getStatus()).isEqualTo(200);
        Cookie fresh = ok.getResponse().getCookie("sp_session");

        // link chỉ dùng một lần
        assertThat(postJson("/api/v1/auth/reset-password", Map.of("token", token, "password", "matkhaumoi789")).getResponse().getStatus()).isEqualTo(400);
        // phiên cũ bị đăng xuất, phiên mới dùng được
        mvc.perform(get("/api/v1/me").cookie(s.cookie())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me").cookie(fresh)).andExpect(status().isOk());
        // đăng nhập bằng mật khẩu mới
        assertThat(postJson("/api/v1/auth/login", Map.of("email", email, "password", "matkhau123")).getResponse().getStatus()).isEqualTo(401);
        assertThat(postJson("/api/v1/auth/login", Map.of("email", email, "password", "matkhaumoi456")).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void guiQuaNhieuLanBiGioiHan() throws Exception {
        Session s = register();
        String email = s.user().get("email").asText();
        clearInvocations(mailer);
        for (int i = 0; i < 5; i++) postJson("/api/v1/auth/forgot-password", Map.of("email", email));
        verify(mailer, times(3)).send(eq(email), anyString(), anyString());
    }

    @Test
    void doiMatKhauCapPhienMoi() throws Exception {
        Session s = register();
        MvcResult r = postJson("/api/v1/me/password", Map.of("oldPassword", "matkhau123", "newPassword", "matkhau999"), s.cookie());
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        mvc.perform(get("/api/v1/me").cookie(r.getResponse().getCookie("sp_session"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/me").cookie(s.cookie())).andExpect(status().isUnauthorized());
    }

    @Test
    void dangNhapGoogleTaoTaiKhoanRoiDangNhapLai() throws Exception {
        String sub = "g-" + UUID.randomUUID();
        String email = "minh.anh." + sub.substring(2, 8) + "@gmail.com";
        when(google.verify("tok-1")).thenReturn(new GoogleUser(sub, email, "Minh Anh"));

        MvcResult first = postJson("/api/v1/auth/google", Map.of("credential", "tok-1"));
        assertThat(first.getResponse().getStatus()).isEqualTo(200);
        var user = json.readTree(first.getResponse().getContentAsString()).get("user");
        assertThat(user.get("email").asText()).isEqualTo(email);
        assertThat(user.get("hasPassword").asBoolean()).isFalse();
        assertThat(user.get("google").asBoolean()).isTrue();
        assertThat(user.get("balance").asInt()).isPositive(); // quà chào mừng
        String username = user.get("username").asText();
        assertThat(username).startsWith("minh.anh");

        // lần sau: cùng tài khoản
        MvcResult again = postJson("/api/v1/auth/google", Map.of("credential", "tok-1"));
        assertThat(json.readTree(again.getResponse().getContentAsString()).get("user").get("username").asText()).isEqualTo(username);

        // chưa có mật khẩu: đăng nhập bằng mật khẩu thất bại, đặt mật khẩu lần đầu không cần mật khẩu cũ
        assertThat(postJson("/api/v1/auth/login", Map.of("email", email, "password", "")).getResponse().getStatus()).isEqualTo(401);
        Cookie c = again.getResponse().getCookie("sp_session");
        assertThat(postJson("/api/v1/me/password", Map.of("newPassword", "matkhau123"), c).getResponse().getStatus()).isEqualTo(200);
        assertThat(postJson("/api/v1/auth/login", Map.of("email", email, "password", "matkhau123")).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void googleGanVaoTaiKhoanCungEmail() throws Exception {
        Session s = register();
        String email = s.user().get("email").asText();
        when(google.verify("tok-2")).thenReturn(new GoogleUser("g-" + UUID.randomUUID(), email, "Tên Khác"));
        MvcResult r = postJson("/api/v1/auth/google", Map.of("credential", "tok-2"));
        assertThat(json.readTree(r.getResponse().getContentAsString()).get("user").get("username").asText()).isEqualTo(s.username());
    }

    @Test
    void googleTokenSaiBiTuChoi() throws Exception {
        when(google.verify("hong")).thenThrow(ApiException.badRequest("google_invalid", "Không xác minh được tài khoản Google"));
        mvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON).content(js(Map.of("credential", "hong"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("google_invalid"));
    }
}
