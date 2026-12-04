package vn.stagepass.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProductionGuardTest {

    private static AppProperties props(String jwt, String webhook, boolean secure, String webUrl, List<String> origins, String mailHost) {
        return new AppProperties(jwt, Duration.ofDays(7), secure, "/data/media", webhook, new AppProperties.Bank(null, null, null, null),
                origins, List.of(), webUrl, null, new AppProperties.Mail(mailHost, 587, "u", "p", "no-reply@example.com", null), "");
    }

    @Test
    void cauHinhDevBiTuChoi() {
        var p = props("dev-only-secret-change-me-0123456789abcdef", "dev-webhook-secret", false, "http://localhost:3000",
                List.of("http://localhost:3000"), null);
        List<String> problems = ProductionGuard.problems(p, "stagepass_dev");
        assertThat(problems).hasSize(7);
    }

    @Test
    void cauHinhThatHopLe() {
        var p = props("k".repeat(64), "w".repeat(32), true, "https://stagepass.example",
                List.of("https://stagepass.example", "https://admin.stagepass.example"), "smtp.example.com");
        assertThat(ProductionGuard.problems(p, "mat-khau-db-rieng")).isEmpty();
    }
}
