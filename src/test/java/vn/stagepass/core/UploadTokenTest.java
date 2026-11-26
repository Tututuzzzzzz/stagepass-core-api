package vn.stagepass.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/** Mã tải lên ngắn hạn: chỉ dùng được để tải tệp lên, không thay được phiên đăng nhập. */
class UploadTokenTest extends ApiTestBase {

    @Test
    void maTaiLenChiDungDeTaiTep() throws Exception {
        Session s = register();
        var r = body(mvc.perform(post("/api/v1/media/upload-token").cookie(s.cookie())).andExpect(status().isOk()).andReturn());
        String token = r.get("token").asText();
        assertThat(r.get("uploadUrl")).isNull(); // MEDIA_BASE_URL chưa đặt: tải qua web-app như cũ
        String bearer = "Bearer " + token;

        // tải tệp lên được
        var file = new MockMultipartFile("file", "a.png", "image/png", PNG);
        mvc.perform(multipart("/api/v1/media").file(file).param("aspect", "square").header("Authorization", bearer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("photo"));

        // nhưng không dùng được cho việc khác
        mvc.perform(get("/api/v1/me").header("Authorization", bearer)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/media/upload-token").header("Authorization", bearer)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/wallet").header("Authorization", bearer)).andExpect(status().isUnauthorized());
    }

    @Test
    void chuaDangNhapKhongLayDuocMa() throws Exception {
        mvc.perform(post("/api/v1/media/upload-token")).andExpect(status().isUnauthorized());
    }
}
