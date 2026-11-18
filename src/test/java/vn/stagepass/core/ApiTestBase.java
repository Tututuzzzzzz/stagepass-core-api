package vn.stagepass.core;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@org.springframework.context.annotation.Import(ApiTestBase.CleanDb.class)
public abstract class ApiTestBase {

    @TestConfiguration
    static class CleanDb {
        /** Xóa sạch schema test rồi tạo lại từ migration, để mỗi lần chạy bắt đầu từ trạng thái trống. */
        @Bean
        FlywayMigrationStrategy cleanMigrate() {
            return flyway -> {
                flyway.clean();
                flyway.migrate();
            };
        }
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;

    /** PNG 1x1 hợp lệ. */
    protected static final byte[] PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8/x8AAwMB/axh4AAAAABJRU5ErkJggg==");

    protected record Session(String username, Cookie cookie, JsonNode user) {}

    protected Session register() throws Exception {
        return register(null);
    }

    /** email null: tạo email ngẫu nhiên theo tên người dùng. */
    protected Session register(String email) throws Exception {
        String u = "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String body = json.writeValueAsString(java.util.Map.of(
                "email", email != null ? email : u + "@gmail.com", "password", "matkhau123", "username", u, "name", "Hoàng Tú"));
        MvcResult r = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return new Session(u, r.getResponse().getCookie("sp_session"), json.readTree(r.getResponse().getContentAsString()).get("user"));
    }

    protected JsonNode body(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }
}
