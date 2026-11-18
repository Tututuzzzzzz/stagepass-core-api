package vn.stagepass.core;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Lỗi do phía gọi (sai phương thức, sai tham số...) phải trả 4xx, không được thành 500. */
class ErrorMappingTest extends ApiTestBase {

    @Test
    void wrongMethodIs405() throws Exception {
        Session s = register();
        mvc.perform(get("/api/v1/moments").cookie(s.cookie()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("method_not_allowed"));
    }

    @Test
    void badUuidIs400() throws Exception {
        Session s = register();
        mvc.perform(delete("/api/v1/moments/khong-phai-uuid").cookie(s.cookie()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid"));
    }

    @Test
    void wrongContentTypeIs415() throws Exception {
        Session s = register();
        mvc.perform(patch("/api/v1/me").cookie(s.cookie()).contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
    }
}
