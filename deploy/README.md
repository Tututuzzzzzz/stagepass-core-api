# Triển khai Stagepass bằng Docker Compose

Chạy cả hệ thống trên một máy chủ Linux (VPS) có Docker:

| Dịch vụ | Việc làm |
| --- | --- |
| `caddy` | Nhận HTTPS ở cổng 80/443, tự xin chứng chỉ Let's Encrypt. `/api/*` đi thẳng tới `api`, còn lại tới `web` hoặc `admin` |
| `web` | stagepass-web-app (Next.js) |
| `admin` | stagepass-admin-web, chỉ mở cho các IP trong `ADMIN_ALLOWED_IPS` |
| `api` | stagepass-core-api (Spring Boot, profile `prod`) |
| `db` | PostgreSQL 17 |
| `backup` | `pg_dump` mỗi ngày vào volume `backups`, giữ 14 ngày |

## Chuẩn bị

1. Máy chủ: tối thiểu 2 vCPU, 4 GB RAM (build Next.js tốn bộ nhớ), ổ đĩa đủ cho ảnh / video người dùng tải lên.
2. Hai tên miền, ví dụ `stagepass.vn` và `admin.stagepass.vn`, có bản ghi DNS trỏ về IP máy chủ. Mở cổng 80 và 443.
3. Một tài khoản SMTP để gửi email (vd. dịch vụ email giao dịch của nhà cung cấp bạn chọn).
4. Clone ba repo cạnh nhau:

   ```bash
   git clone https://github.com/Stagepass-vn/stagepass-core-api.git
   git clone https://github.com/Stagepass-vn/stagepass-web-app.git
   git clone https://github.com/Stagepass-vn/stagepass-admin-web.git
   ```

## Chạy

```bash
cd stagepass-core-api/deploy
cp .env.example .env
# điền .env: tên miền, JWT_SECRET, WEBHOOK_SECRET, DB_PASSWORD, MAIL_*, ADMIN_EMAILS...
docker compose up -d --build
docker compose logs -f api      # chờ dòng "Started StagepassApplication"
```

Thiếu biến bắt buộc thì `docker compose` dừng ngay và báo tên biến. Backend chạy profile `prod` có thêm `ProductionGuard`:
còn khóa / mật khẩu mặc định, cookie không bật `Secure`, tên miền không phải HTTPS hoặc chưa có SMTP thì backend không khởi động
và liệt kê từng mục cần sửa trong log.

Sau khi chạy: đăng ký tài khoản quản trị trên web-app bằng email đã ghi trong `ADMIN_EMAILS`, rồi mở `https://ADMIN_DOMAIN`.

## Cập nhật phiên bản mới

```bash
cd stagepass-core-api && git pull && cd ../stagepass-web-app && git pull && cd ../stagepass-admin-web && git pull
cd ../stagepass-core-api/deploy && docker compose up -d --build
```

Migration database (Flyway) tự chạy khi `api` khởi động.

## Sao lưu và khôi phục

- **Database**: file `stagepass-YYYY-MM-DD_HHMM.dump` trong volume `backups`. Nên chép định kỳ ra ngoài máy chủ:

  ```bash
  docker compose cp backup:/backups ./backups-$(date +%F)
  ```

  Khôi phục (ghi đè dữ liệu hiện có):

  ```bash
  docker compose exec -T db pg_restore -U stagepass -d stagepass --clean --if-exists < stagepass-....dump
  ```

- **Ảnh / video** nằm trong volume `media`, không có trong file dump. Sao lưu riêng, ví dụ:

  ```bash
  docker run --rm -v stagepass_media:/data:ro -v "$PWD":/out alpine tar czf /out/media-$(date +%F).tgz -C /data .
  ```

## Lưu ý

- `API_URL`, `NEXT_PUBLIC_*` của web-app / trang quản trị được gắn lúc build: đổi tên miền thì chạy lại `docker compose up -d --build`.
- Nạp Xu chỉ mở khi đặt đủ `BANK_NAME`, `BANK_BIN`, `BANK_ACCOUNT`, `BANK_HOLDER`. Webhook xác nhận thanh toán là
  `POST https://WEB_DOMAIN/api/v1/payments/webhook` với header `X-Webhook-Secret: WEBHOOK_SECRET`; cổng thanh toán thật
  (SePay / PayOS / Casso) cần một lớp chuyển đổi theo định dạng của họ (chưa làm).
- Giới hạn đăng nhập sai lưu trong bộ nhớ của `api`: chỉ chạy **một** bản `api`.
