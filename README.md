# stagepass-core-api

Backend của Stagepass: tài khoản, hồ sơ, kỷ niệm, ảnh/video, ví Xu và gói VIP.
Spring Boot 3.5 · Java 17 · PostgreSQL · Flyway · JWT (cookie httpOnly).

## Chạy trên máy

Cần Java 17, Maven 3.9 và PostgreSQL đang chạy ở `localhost:5432`.

1. Tạo database và user riêng (một lần, bằng pgAdmin hoặc psql với tài khoản `postgres`):

   ```sql
   CREATE ROLE stagepass LOGIN PASSWORD 'stagepass_dev';
   CREATE DATABASE stagepass OWNER stagepass;
   ```

2. Chạy:

   ```bash
   mvn spring-boot:run
   ```

   API chạy ở http://localhost:8090 (cổng 8080 thường bị Jenkins chiếm). Bảng được Flyway tự tạo.
   Kiểm tra: http://localhost:8090/actuator/health

3. Test (dùng schema riêng `stagepass_test`, không đụng dữ liệu đang dùng):

   ```bash
   mvn test
   ```

## Triển khai

- `Dockerfile`: image chạy profile `prod`, ảnh / video lưu ở volume `/data/media`.
- **Render + Vercel**: `render.yaml` (backend + PostgreSQL 17 + ổ đĩa), hướng dẫn từng bước ở [deploy/RENDER_VERCEL.md](deploy/RENDER_VERCEL.md).
- `deploy/`: docker-compose cho cả hệ thống trên một VPS (Caddy HTTPS, web-app, trang quản trị, API, PostgreSQL 17, sao lưu hằng ngày). Xem [deploy/README.md](deploy/README.md).
- Profile `prod` (`SPRING_PROFILES_ACTIVE=prod`) bật `ProductionGuard`: backend **không khởi động** nếu còn khóa / mật khẩu mặc định
  (`JWT_SECRET`, `WEBHOOK_SECRET`, `DB_PASSWORD`), `COOKIE_SECURE` tắt, `WEB_URL` / `ALLOWED_ORIGINS` không phải HTTPS hoặc chưa có `MAIL_HOST`.
- CI (GitHub Actions): chạy test với PostgreSQL 17 và build image mỗi lần push.

## Biến môi trường

| Biến | Mặc định | Ghi chú |
| --- | --- | --- |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/stagepass` / `stagepass` / `stagepass_dev` | |
| `PORT` | `8090` | |
| `JWT_SECRET` | khóa dev | **Bắt buộc đổi khi chạy thật**, ≥ 32 ký tự |
| `TOKEN_TTL` | `7d` | Thời hạn phiên đăng nhập |
| `COOKIE_SECURE` | `false` | `true` khi chạy HTTPS |
| `STORAGE_DIR` | `./data/media` | Nơi lưu ảnh/video (sẽ thay bằng Cloudflare R2) |
| `WEBHOOK_SECRET` | khóa dev | Khóa cổng thanh toán gửi kèm header `X-Webhook-Secret` |
| `BANK_NAME` / `BANK_BIN` / `BANK_ACCOUNT` / `BANK_HOLDER` | (trống) | Tài khoản nhận tiền nạp Xu, vd. `MB Bank` / `970422` / số tài khoản / tên chủ tài khoản (viết hoa không dấu). `BANK_BIN` là mã ngân hàng 6 số theo NAPAS, dùng để tạo mã VietQR. Chưa đặt đủ 4 biến thì nạp Xu tạm đóng |
| `ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:3001,http://localhost:3100` | Địa chỉ web-app và trang quản trị (stagepass-admin-web). Khi chạy thật phải gồm cả hai tên miền |
| `ADMIN_EMAILS` | (trống) | Email được cấp quyền quản trị, phân cách bằng dấu phẩy. Áp dụng khi khởi động, đăng ký và đăng nhập |
| `WEB_URL` | `http://localhost:3000` | Địa chỉ web-app, dùng để tạo link đặt lại mật khẩu trong email |
| `MEDIA_BASE_URL` | (trống; trên Render = `RENDER_EXTERNAL_URL`) | Địa chỉ công khai của API. Đặt khi web-app và API khác tên miền: đường dẫn ảnh / video và việc tải tệp lên đi thẳng tới API (`POST /media/upload-token` cấp mã 10 phút chỉ dùng để tải tệp) |
| `DB_HOST` / `DB_PORT` / `DB_NAME` | `localhost` / `5432` / `stagepass` | Dùng khi không đặt `DB_URL` (Render cấp theo từng phần) |
| `GOOGLE_CLIENT_ID` | (trống) | OAuth Client ID loại "Web application" trên Google Cloud Console (Authorized JavaScript origins: địa chỉ web-app). Để trống thì tắt đăng nhập bằng Google |
| `MAIL_BREVO_API_KEY` | (trống) | Khóa API Brevo: gửi email qua HTTPS thay cho SMTP (dùng khi nhà cung cấp chặn cổng SMTP, vd. Render Free). `MAIL_FROM` phải là địa chỉ đã xác minh trong Brevo |
| `MAIL_HOST` / `MAIL_PORT` / `MAIL_USERNAME` / `MAIL_PASSWORD` / `MAIL_FROM` | (trống) / `587` | SMTP gửi email đặt lại mật khẩu (STARTTLS). **Bắt buộc khi chạy thật**: chưa đặt `MAIL_HOST` thì nội dung email chỉ được ghi vào log |

## API (tiền tố `/api/v1`)

| | Đường dẫn | Ghi chú |
| --- | --- | --- |
| POST | `/auth/register`, `/auth/login`, `/auth/logout` | Đặt / xóa cookie `sp_session` |
| GET | `/auth/config` | `googleClientId` (null nếu chưa bật Google) |
| POST | `/auth/google` | `credential`: ID token từ Google Identity Services. Gắn vào tài khoản cùng email, hoặc tạo tài khoản mới chưa có mật khẩu |
| POST | `/auth/forgot-password` | `email`. Luôn trả 204; gửi link hiệu lực 30 phút, tối đa 3 lần / giờ / tài khoản |
| POST | `/auth/reset-password` | `token`, `password`. Đăng xuất mọi phiên cũ rồi đăng nhập luôn |
| GET / PATCH / DELETE | `/me` | Tài khoản của tôi; xóa cần `confirmUsername` |
| POST | `/me/password` | `oldPassword` (bỏ trống nếu tài khoản Google chưa có mật khẩu), `newPassword`. Đăng xuất các thiết bị khác, trả phiên mới |
| POST / DELETE | `/me/avatar` | multipart `file` |
| GET | `/me/usage` | Dung lượng đã dùng / hạn mức |
| GET | `/usernames/{u}/available` | |
| GET | `/users/{username}` | Hồ sơ; khách chỉ thấy kỷ niệm công khai |
| GET | `/users/{username}/moments/{slug}` | Riêng tư → 404 với người khác |
| POST / PUT / DELETE | `/moments`, `/moments/{id}` | Ảnh gắn theo `media: [{id, caption}]` đúng thứ tự |
| POST | `/media` | multipart `file`, `thumb` (tùy chọn), `aspect`, `time` |
| GET | `/media/{id}/file`, `/media/{id}/thumb` | Hỗ trợ tải từng đoạn (Range) cho video |
| GET | `/explore?limit=6` | Trang chủ: kỷ niệm công khai mới nhất (kèm chủ) và số liệu cộng đồng; không cần đăng nhập |
| GET | `/catalog` | Gói nạp, gói VIP, hạn mức, tài khoản nhận tiền (`bank`, chỉ có khi đã cấu hình) |
| GET | `/wallet` | Số dư, sổ Xu, lệnh nạp |
| POST | `/wallet/topups`, `/wallet/topups/{code}/cancel` | 503 `payments_unavailable` khi chưa cấu hình `BANK_*` |
| POST | `/vip/purchase` | `planId`: `vip30` / `vip90` / `vip365` |
| POST | `/payments/webhook` | `{code, amount}` + header `X-Webhook-Secret`. Sai số tiền → 422, số tiền thực nhận được lưu lại để admin đối soát |
| POST | `/reports` | `{momentId, reason, note}`; `reason`: `copyright` / `nsfw` / `spam` / `privacy` / `other` |

### Quản trị (`/api/v1/admin`, chỉ tài khoản quản trị)

Vai trò và trạng thái khóa được đọc từ cơ sở dữ liệu ở mỗi request, nên khóa tài khoản hay thu hồi quyền có hiệu lực ngay. Mọi thao tác ghi vào bảng `admin_audit`.

| | Đường dẫn | Ghi chú |
| --- | --- | --- |
| GET | `/stats` | Số người dùng, VIP, doanh thu, báo cáo chờ, nạp lệch tiền… |
| GET | `/users?q=&status=active\|banned&page=` | Kèm dung lượng, số kỷ niệm, số dư Xu |
| POST | `/users/{id}/ban` `{reason}`, `/users/{id}/unban` | Không khóa được chính mình hay admin khác |
| POST | `/users/{id}/xu` `{amount, note}` | Cộng / trừ Xu (dòng `adjust` trong sổ), không làm âm số dư |
| GET | `/reports?status=pending\|done` | |
| POST | `/reports/{id}/resolve` `{action: remove\|dismiss}`, `/reports/{id}/reopen` | `remove` ẩn kỷ niệm (chỉ chủ còn thấy) |
| GET | `/topups?status=all\|mismatch\|pending\|paid&q=` | |
| POST | `/topups/{code}/approve` | Xác nhận tay sau khi kiểm tra sao kê; không cộng trùng |
| GET / DELETE | `/media?kind=`, `/media/{id}` `{reason}` | Xem và xóa tệp vi phạm |
| GET | `/audit?limit=` | Nhật ký thao tác |

Lỗi luôn có dạng `{ "error": "mã", "message": "câu tiếng Việt", "fields": {...} }`.

## Thiết kế đáng chú ý

- **Ví Xu dạng sổ cái**: mỗi giao dịch là một dòng không sửa được, số dư = tổng. Mã tham chiếu duy nhất
  + khóa dòng khi xác nhận thanh toán, nên webhook gọi lại nhiều lần vẫn chỉ cộng Xu một lần.
- **Mua VIP khóa dòng người dùng**, bấm nhiều lần cùng lúc cũng không tiêu quá số dư.
- **Kiểm tra loại tệp bằng nội dung** (không tin đuôi tệp); trả tệp kèm `X-Content-Type-Options: nosniff`.
- **Ảnh phục vụ theo id ngẫu nhiên**, ai có link là xem được (giống link công khai của R2). Ảnh của kỷ niệm
  riêng tư vì vậy không phải bí mật tuyệt đối nếu link bị lộ.
- Tệp tải lên mà không được lưu vào kỷ niệm nào sẽ tự bị dọn sau 24 giờ.
- Đăng nhập sai 10 lần với cùng email → khóa 10 phút (lưu trong bộ nhớ, đủ cho một máy chủ).
