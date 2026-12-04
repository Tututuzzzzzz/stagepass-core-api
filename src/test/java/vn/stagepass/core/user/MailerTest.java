package vn.stagepass.core.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import vn.stagepass.core.config.AppProperties;

/** Gửi email qua API Brevo: đúng địa chỉ, khóa API, người gửi / nhận, nội dung UTF-8; lỗi từ Brevo được báo ra ngoài. */
class MailerTest {
    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) server.stop(0);
    }

    private String start(int status, AtomicReference<String> key, AtomicReference<String> body) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v3/smtp/email", ex -> {
            key.set(ex.getRequestHeaders().getFirst("api-key"));
            body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = "{\"messageId\":\"x\"}".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v3/smtp/email";
    }

    private static AppProperties props(String brevoKey) {
        return new AppProperties("k".repeat(64), Duration.ofDays(7), false, "/tmp", "w", null, List.of(), List.of(),
                "http://localhost:3000", null,
                new AppProperties.Mail(null, null, null, null, "no-reply@stagepass.test", brevoKey), "");
    }

    @Test
    void guiQuaBrevo() throws Exception {
        var key = new AtomicReference<String>();
        var body = new AtomicReference<String>();
        Mailer m = new Mailer(props("brevo-key-123"), start(201, key, body));

        m.send("ban@gmail.com", "Đặt lại mật khẩu Stagepass", "Chào bạn, mở link này nhé");

        assertThat(key.get()).isEqualTo("brevo-key-123");
        JsonNode j = new ObjectMapper().readTree(body.get());
        assertThat(j.at("/sender/email").asText()).isEqualTo("no-reply@stagepass.test");
        assertThat(j.at("/to/0/email").asText()).isEqualTo("ban@gmail.com");
        assertThat(j.at("/subject").asText()).isEqualTo("Đặt lại mật khẩu Stagepass");
        assertThat(j.at("/textContent").asText()).contains("mở link");
    }

    @Test
    void brevoBaoLoiThiNemLoi() throws Exception {
        Mailer m = new Mailer(props("sai-khoa"), start(401, new AtomicReference<>(), new AtomicReference<>()));
        assertThatThrownBy(() -> m.send("ban@gmail.com", "x", "y")).hasMessageContaining("401");
    }
}
