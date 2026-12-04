# Triển khai lên Render + Vercel (tên miền mặc định)

| Thành phần | Nơi chạy | Địa chỉ (ví dụ) |
| --- | --- | --- |
| Web-app (`stagepass-web-app`) | Vercel | `https://stagepass-web-app.vercel.app` |
| Trang quản trị (`stagepass-admin-web`) | Vercel (project thứ hai) | `https://stagepass-admin-web.vercel.app` |
| API (`stagepass-core-api`) | Render, Web Service (Docker) | `https://stagepass-core-api.onrender.com` |
| PostgreSQL 17 | Render Postgres | (nội bộ Render) |

Tên miền thật do Vercel / Render cấp theo tên project; nếu tên đã có người dùng sẽ có thêm hậu tố. Thay đúng địa chỉ của bạn
vào các bước dưới.

## Cách các phần nói chuyện với nhau

- Trình duyệt chỉ gọi web-app: `/api/*` được Vercel chuyển tiếp sang Render, nên cookie đăng nhập nằm trên tên miền Vercel.
- **Ảnh / video đi thẳng tới Render**, không qua Vercel: backend trả đường dẫn tệp đầy đủ (`https://...onrender.com/api/v1/media/...`)
  và khi tải lên, trình duyệt xin một mã ngắn hạn (10 phút, chỉ dùng để tải tệp) rồi gửi tệp thẳng tới Render.
  Lý do: tránh giới hạn dung lượng request và băng thông của Vercel với video tới 300 MB.
  Trên Render, địa chỉ này tự lấy từ biến `RENDER_EXTERNAL_URL`, không cần đặt tay.

## Gói dịch vụ: hiện dùng gói FREE để chạy thử

`render.yaml` đang để `plan: free` cho cả backend và database. Giới hạn cần biết:

- Backend **ngủ** sau khoảng 15 phút không có truy cập; lần mở đầu chờ khoảng 1 phút (Spring Boot khởi động lại).
- **Không có ổ đĩa**: ảnh / video lưu trong container và **mất mỗi khi backend khởi động lại** (ngủ dậy, deploy). Chỉ dùng để thử.
- Render Free **chặn cổng SMTP** 25 / 465 / 587, nên email đặt lại mật khẩu gửi qua **API HTTPS của Brevo** (gói miễn phí).
- Database Free có thời hạn (xem trang Render) và bị xóa khi hết hạn nếu không nâng cấp.
- **Vercel Hobby chỉ dành cho dự án phi thương mại.** Khi bán Xu / VIP thật cần gói Pro.

Lên bản thật: trong `render.yaml` đổi service sang `starter`, database sang `basic-256mb` và thêm khối `disk`
(có sẵn trong phần chú thích đầu file), push lên, rồi Render tự cập nhật. Muốn bỏ ổ đĩa thì chuyển ảnh / video sang
Cloudflare R2 (chưa làm).

## Bước 1. Tạo 2 project trên Vercel (để biết tên miền)

Vercel → **Add New → Project** → import `stagepass-web-app`. Framework tự nhận Next.js. Environment Variables:

| Biến | Giá trị |
| --- | --- |
| `API_URL` | `https://stagepass-core-api.onrender.com` (địa chỉ Render ở bước 2; nếu chưa có, điền tạm rồi sửa và **Redeploy** sau) |
| `NEXT_PUBLIC_SUPPORT_EMAIL` | email hỗ trợ (tùy chọn) |

Làm tương tự với `stagepass-admin-web`:

| Biến | Giá trị |
| --- | --- |
| `API_URL` | địa chỉ Render như trên |
| `NEXT_PUBLIC_WEB_URL` | địa chỉ web-app, vd. `https://stagepass-web-app.vercel.app` |
| `ADMIN_ALLOWED_IPS` | IP được mở trang quản trị, vd. `203.0.113.10, 198.51.100.0/24`. Để trống: mọi IP (vẫn cần tài khoản admin) |

`API_URL` và `NEXT_PUBLIC_*` được gắn lúc build: đổi giá trị thì vào **Deployments → Redeploy**.

## Bước 2. Tạo backend + database trên Render

Render → **New → Blueprint** → chọn repo `stagepass-core-api` (dùng `render.yaml`). Render hỏi các biến còn thiếu:

| Biến | Giá trị |
| --- | --- |
| `WEB_URL` | `https://stagepass-web-app.vercel.app` |
| `ALLOWED_ORIGINS` | `https://stagepass-web-app.vercel.app,https://stagepass-admin-web.vercel.app` |
| `ADMIN_EMAILS` | email tài khoản quản trị (đăng ký trên web-app sau khi chạy) |
| `MAIL_BREVO_API_KEY` | khóa API Brevo (xem bên dưới) |
| `MAIL_FROM` | địa chỉ gửi đã xác minh trong Brevo |
| `GOOGLE_CLIENT_ID` | để trống (tùy chọn, xem bước 4) |

**Lấy khóa Brevo (miễn phí, không cần tên miền riêng):** đăng ký brevo.com → **Senders, Domains & Dedicated IPs** →
**Senders** → thêm và xác minh địa chỉ email bạn muốn dùng làm người gửi (đây là `MAIL_FROM`) → **SMTP & API** →
**API Keys** → **Generate a new API key** (đây là `MAIL_BREVO_API_KEY`). Điền thẳng vào Render, không gửi khóa cho ai.
Email gửi từ địa chỉ Gmail / Yahoo chưa có tên miền riêng có thể bị đưa vào thư mục Spam.

`JWT_SECRET`, `WEBHOOK_SECRET` được Render tự sinh; thông tin database được nối tự động.

Backend chạy profile `prod`: thiếu / sai biến nào thì service **không khởi động** và log ghi rõ từng mục cần sửa
(Render → service → **Logs**). Chạy xong, mở `https://stagepass-core-api.onrender.com/actuator/health` phải thấy `{"status":"UP"}`.

Nếu ở bước 1 bạn điền tạm `API_URL`, giờ sửa lại đúng địa chỉ Render rồi Redeploy cả 2 project Vercel.

## Bước 3. Kiểm tra sau khi chạy

1. Mở web-app → đăng ký bằng email trong `ADMIN_EMAILS` → tạo một kỷ niệm có ảnh **và một video vài chục MB**
   (kiểm tra tải tệp lớn thẳng lên Render).
2. Đăng xuất → **Quên mật khẩu** → kiểm tra có nhận email.
3. Mở trang quản trị → đăng nhập bằng tài khoản trên.
4. (Gói Free) ảnh vừa tải sẽ mất khi backend ngủ dậy hoặc deploy lại: đó là giới hạn của gói, không phải lỗi.

## Bước 4. Đăng nhập bằng Google (tùy chọn)

Google Cloud Console → APIs & Services → Credentials → **Create OAuth client ID** (loại *Web application*) →
Authorized JavaScript origins: `https://stagepass-web-app.vercel.app`. Chép Client ID vào biến `GOOGLE_CLIENT_ID` trên Render.

## Nạp Xu

Webhook xác nhận chuyển khoản: `POST https://stagepass-core-api.onrender.com/api/v1/payments/webhook`
với header `X-Webhook-Secret` = giá trị `WEBHOOK_SECRET` (Render → service → Environment). Cổng thanh toán thật
(SePay / PayOS / Casso) cần một lớp chuyển đổi theo định dạng của họ (chưa làm).

## Sao lưu

- Database: Render Postgres gói trả phí có sao lưu tự động (xem tab **Recovery** của database).
- Ảnh / video trên ổ đĩa Render: Render chụp snapshot ổ đĩa hằng ngày; nên có thêm bản sao ngoài (hoặc chuyển sang R2).
