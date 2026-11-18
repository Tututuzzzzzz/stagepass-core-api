package vn.stagepass.core.wallet;

import jakarta.validation.constraints.NotBlank;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.stagepass.core.common.ApiException;
import vn.stagepass.core.config.AppProperties;
import vn.stagepass.core.security.CurrentUser;
import vn.stagepass.core.wallet.WalletService.OrderDto;
import vn.stagepass.core.wallet.WalletService.WalletDto;

@RestController
public class WalletController {
    /** Thông tin nhận chuyển khoản hiển thị cùng mã VietQR (mô phỏng). */
    public static final Map<String, String> BANK = Map.of("name", "MB Bank", "account", "0000 1234 5678", "holder", "CONG TY STAGEPASS (DEMO)");

    private final WalletService wallet;
    private final AppProperties props;

    public WalletController(WalletService wallet, AppProperties props) {
        this.wallet = wallet;
        this.props = props;
    }

    public record TopupRequest(@NotBlank String packId) {}

    public record VipRequest(@NotBlank String planId) {}

    public record WebhookRequest(String code, Integer amount, String transactionId) {}

    @GetMapping("/api/v1/catalog")
    public Map<String, Object> catalog() {
        return Map.of(
                "packs", Catalog.PACKS,
                "plans", Catalog.PLANS,
                "freeQuota", Catalog.FREE_QUOTA,
                "vipQuota", Catalog.VIP_QUOTA,
                "topupTtlMinutes", Catalog.TOPUP_TTL_MIN,
                "bank", BANK,
                "simulatePayments", props.simulatePayments());
    }

    @GetMapping("/api/v1/wallet")
    public WalletDto get() {
        return wallet.wallet(CurrentUser.require());
    }

    @PostMapping("/api/v1/wallet/topups")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDto topup(@RequestBody @jakarta.validation.Valid TopupRequest req) {
        return wallet.createTopup(CurrentUser.require(), req.packId());
    }

    @PostMapping("/api/v1/wallet/topups/{code}/cancel")
    public OrderDto cancel(@PathVariable String code) {
        return wallet.cancelTopup(CurrentUser.require(), code);
    }

    /** Chỉ bật khi phát triển (stagepass.simulate-payments=true): giả lập ngân hàng báo đã nhận tiền. */
    @PostMapping("/api/v1/wallet/topups/{code}/simulate-paid")
    public OrderDto simulate(@PathVariable String code) {
        if (!props.simulatePayments()) throw ApiException.notFound("Không tìm thấy");
        return wallet.simulatePaid(CurrentUser.require(), code);
    }

    @PostMapping("/api/v1/vip/purchase")
    public WalletDto buyVip(@RequestBody @jakarta.validation.Valid VipRequest req) {
        return wallet.buyVip(CurrentUser.require(), req.planId());
    }

    /**
     * Webhook từ cổng thanh toán (SePay / PayOS / Casso khi nối thật). Xác thực bằng khóa bí mật chung
     * trong header X-Webhook-Secret; so sánh thời gian cố định để không lộ khóa qua đo thời gian phản hồi.
     */
    @PostMapping("/api/v1/payments/webhook")
    public OrderDto webhook(@RequestHeader(value = "X-Webhook-Secret", required = false) String secret,
                            @RequestBody WebhookRequest req) {
        byte[] expected = props.webhookSecret().getBytes(StandardCharsets.UTF_8);
        byte[] given = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, given)) throw ApiException.unauthorized("Sai khóa webhook");
        if (req.code() == null || req.amount() == null) throw ApiException.badRequest("invalid", "Thiếu mã nạp hoặc số tiền");
        return wallet.confirmPayment(req.code().trim().toUpperCase(), req.amount());
    }
}
