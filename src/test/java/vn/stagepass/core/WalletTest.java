package vn.stagepass.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class WalletTest extends ApiTestBase {

    @Test
    void webhookGoiNhieuLanCungLucChiCongXuMotLan() throws Exception {
        Session s = register();
        String code = topup(s, "p200");
        String hook = json.writeValueAsString(Map.of("code", code, "amount", 200_000));

        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            calls.add(() -> mvc.perform(post("/api/v1/payments/webhook").header("X-Webhook-Secret", "test-webhook-secret")
                    .contentType(MediaType.APPLICATION_JSON).content(hook)).andReturn().getResponse().getStatus());
        }
        var pool = Executors.newFixedThreadPool(5);
        try {
            for (Future<Integer> f : pool.invokeAll(calls)) assertThat(f.get()).isEqualTo(200);
        } finally {
            pool.shutdown();
        }
        // 20 chào mừng + 200 + 20 thưởng
        mvc.perform(get("/api/v1/wallet").cookie(s.cookie())).andExpect(jsonPath("$.balance").value(240))
                .andExpect(jsonPath("$.orders[0].status").value("paid"));
    }

    @Test
    void webhookSaiKhoaHoacLechTienBiTuChoi() throws Exception {
        Session s = register();
        String code = topup(s, "p100");
        mvc.perform(post("/api/v1/payments/webhook").header("X-Webhook-Secret", "sai").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("code", code, "amount", 100_000)))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/payments/webhook").header("X-Webhook-Secret", "test-webhook-secret").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("code", code, "amount", 10_000)))).andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/wallet").cookie(s.cookie())).andExpect(jsonPath("$.balance").value(20));
    }

    @Test
    void muaVipCungLucKhongTieuQuaSoDu() throws Exception {
        Session s = register();
        // 20 + (200+20) + (100+5) = 345 Xu: đủ một lần VIP 3 tháng (269), không đủ hai lần
        for (var p : List.of(new String[] {"p200", "200000"}, new String[] {"p100", "100000"})) {
            String code = topup(s, p[0]);
            mvc.perform(post("/api/v1/payments/webhook").header("X-Webhook-Secret", "test-webhook-secret").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("code", code, "amount", Integer.parseInt(p[1]))))).andExpect(status().isOk());
        }
        String req = json.writeValueAsString(Map.of("planId", "vip90"));
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            calls.add(() -> mvc.perform(post("/api/v1/vip/purchase").cookie(s.cookie()).contentType(MediaType.APPLICATION_JSON).content(req))
                    .andReturn().getResponse().getStatus());
        }
        int ok = 0;
        var pool = Executors.newFixedThreadPool(4);
        try {
            for (Future<Integer> f : pool.invokeAll(calls)) if (f.get() == 200) ok++;
        } finally {
            pool.shutdown();
        }
        assertThat(ok).isEqualTo(1);
        mvc.perform(get("/api/v1/wallet").cookie(s.cookie()))
                .andExpect(jsonPath("$.balance").value(76)).andExpect(jsonPath("$.vip").value(true));
    }

    private String topup(Session s, String pack) throws Exception {
        return body(mvc.perform(post("/api/v1/wallet/topups").cookie(s.cookie()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("packId", pack))))
                .andExpect(status().isCreated()).andReturn()).get("code").asText();
    }
}
