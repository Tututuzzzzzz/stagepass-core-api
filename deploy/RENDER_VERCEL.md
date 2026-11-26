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

## Lưu ý về gói dịch vụ (kiểm tra bảng giá hiện tại trước khi chọn)

- **Vercel Hobby chỉ dành cho dự án phi thương mại.** Khi bán Xu / VIP thật cần gói Pro.
- **Render Free không dùng được cho backend này:** ngủ khi không có truy cập (Spring Boot khởi động lại khoảng 1 phút),
  chặn cổng SMTP 25 / 465 / 587 (không gửi được email đặt lại mật khẩu), không gắn được ổ đĩa (ảnh / video mất khi deploy lại).
  `render.yaml` dùng gói `starter` cho backend và `basic-256mb` cho database.
- Có ổ đĩa (`disk`) thì Render chỉ chạy 1 bản backend và mỗi lần deploy có vài giây gián đoạn. Muốn bỏ ổ đĩa thì chuyển ảnh / video
  sang Cloudflare R2 (chưa làm).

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
| `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | SMTP của dịch vụ gửi email bạn chọn (cổng mặc định 587, STARTTLS) |
| `GOOGLE_CLIENT_ID` | tùy chọn, xem bước 4 |
| `BANK_NAME`, `BANK_BIN`, `BANK_ACCOUNT`, `BANK_HOLDER` | để trống nếu chưa mở nạp Xu |

`JWT_SECRET`, `WEBHOOK_SECRET` được Render tự sinh; thông tin database được nối tự động.

Backend chạy profile `prod`: thiếu / sai biến nào thì service **không khởi động** và log ghi rõ từng mục cần sửa
(Render → service → **Logs**). Chạy xong, mở `https://stagepass-core-api.onrender.com/actuator/health` phải thấy `{"status":"UP"}`.

Nếu ở bước 1 bạn điền tạm `API_URL`, giờ sửa lại đúng địa chỉ Render rồi Redeploy cả 2 project Vercel.

## Bước 3. Kiểm tra sau khi chạy

1. Mở web-app → đăng ký bằng email trong `ADMIN_EMAILS` → tạo một kỷ niệm có ảnh **và một video vài chục MB**
   (kiểm tra tải tệp lớn thẳng lên Render).
2. Đăng xuất → **Quên mật khẩu** → kiểm tra có nhận email.
3. Mở trang quản trị → đăng nhập bằng tài khoản trên.
4. Trên Render → service → **Disks**: dung lượng tăng sau khi tải ảnh.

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
