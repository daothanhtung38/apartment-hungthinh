# Hưng Thịnh Residence — Frontend

Giao diện tiếng Việt theo thiết kế Figma Hưng Thịnh: nền sáng, sidebar xanh ngọc đậm, font Inter, responsive cho desktop và điện thoại. Đây là ứng dụng gọi API Spring Boot thực tế, không có dữ liệu giả hay chế độ đăng nhập chọn vai trò trong mã sản phẩm.

## Chạy phát triển

Yêu cầu Node.js 22.12+ và backend của thư mục cha đã được cấu hình PostgreSQL, JWT, Redis theo tài liệu backend.

Khởi động backend trước theo [hướng dẫn local](../docs/local-development.md). Nếu IntelliJ báo thiếu `JWT_SECRET`, xem phần cấu hình JWT trong tài liệu này.

```powershell
cd D:\java\webapp-hungthinh\hungthinh\frontend
npm ci
Copy-Item .env.example .env.local
npm run dev
```

Mở **http://127.0.0.1:8081**. Vite chuyển tiếp `/api` đến `http://127.0.0.1:8080` mặc định. Cổng 8081 phù hợp danh sách CORS hiện tại của Spring Security. Đăng nhập bằng tài khoản đã tồn tại trong backend; frontend không tự tạo tài khoản ADMIN.

| Biến                | Mặc định                | Ý nghĩa                                                                   |
| ------------------- | ----------------------- | ------------------------------------------------------------------------- |
| `VITE_API_BASE_URL` | `/api`                  | URL công khai của API; đưa vào bundle khi build, không đặt bí mật tại đây |
| `API_PROXY_TARGET`  | `http://127.0.0.1:8080` | Máy chủ Spring Boot mà Vite proxy đến khi phát triển                      |

Nếu npm trên Windows không ghi được cache mặc định, thêm `--cache .npm-cache` vào lệnh `npm ci`.

## Các màn hình và API

| Màn hình                        | Chức năng                                                                                          | API chính (tiền tố `/api`)                                                                                         |
| ------------------------------- | -------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------ |
| Đăng nhập / đăng ký / khôi phục | Xác thực, mã reset một lần do ADMIN cấp                                                            | `/auth/login`, `/auth/register`, `/auth/reset-password`                                                            |
| Tổng quan                       | Số liệu thật theo quyền và căn hộ liên kết                                                         | Tổng hợp từ apartments, invoices, feedbacks, maintenances, notifications, events, votes                            |
| Căn hộ                          | Phân trang, tìm/lọc/sắp xếp, CRUD, thành viên, đổi chủ                                             | `/apartments`, `/apartments/{id}/residents`, `/apartments/{id}/owner`                                              |
| Cư dân                          | Hồ sơ, CRUD, liên kết/bỏ liên kết tài khoản                                                        | `/residents`, `/apartments/{id}/residents`, `/residents/{id}/account`                                              |
| Tài khoản                       | Tìm theo vai trò, CRUD của ADMIN, cấp mã reset một lần                                             | `/users`, `/auth/users/{id}/password-reset-token`                                                                  |
| Hóa đơn & thu phí               | Tìm/lọc/phân trang/sắp xếp, tạo đơn lẻ/hàng loạt, sửa/hủy, chi tiết và khoản thu cộng dồn          | `/invoices`, `/admin-accountant/invoices`, `/admin-accountant/invoices/bulk`, `/invoices/{invoiceNumber}/payments` |
| Thanh toán SePay                | QR chuyển khoản, trả nhiều đợt, tự theo dõi xác nhận từ máy chủ mỗi 5 giây                          | `/invoices/{invoiceNumber}/sepay/qr`, `/invoices/{id}`                                                              |
| Tài chính                       | Báo cáo tháng, năm, biểu đồ, công nợ theo block                                                    | `/admin-accountant/financial/{monthly,yearly,outstanding}`                                                         |
| Thiết bị                        | CRUD, lọc loại/vị trí/trạng thái, cảnh báo bảo hành/bảo trì                                        | `/devices`, `/devices/alerts`                                                                                      |
| Bảo trì                         | Lập lịch, phân công, bắt đầu/hoàn thành/hủy, cập nhật chi phí                                      | `/maintenances`, `/maintenances/technicians`, `/{id}/{assignment,status,cost}`                                     |
| Phản ánh                        | Cư dân gửi, BQL phân công, nhân sự trả lời/cập nhật trạng thái, cư dân đóng phản ánh đã giải quyết | `/feedbacks`, `/feedbacks/assignees`, `/{id}/{assignment,response,status}`                                         |
| Thông báo                       | Gửi theo phạm vi, ADMIN sửa/xóa có xác nhận, bảng tin cư dân tự làm mới                          | `/notifications`, `/notifications/{id}` (GET/PUT/DELETE), `/notifications/targets`, `/notifications/me`            |
| Sự kiện                         | Lịch tháng, danh sách, khoảng ngày, loại, công khai/nội bộ, CRUD                                   | `/events`                                                                                                          |
| Biểu quyết                      | Tạo/sửa/xóa nháp, mở/kết thúc/hủy, 3 loại phiếu, xác nhận trước khi gửi, thống kê                  | `/votes`, `/votes/my-apartments`, `/{id}/{status,ballots,my-vote,results}`                                         |
| Tài khoản cá nhân               | Thông tin, căn hộ liên kết, đổi mật khẩu và đăng xuất                                              | `/auth/me`, `/auth/change-password`, `/auth/logout`                                                                |

Frontend điều chỉnh menu và thao tác theo 5 vai trò. Backend vẫn là nơi quyết định quyền truy cập/IDOR. MANAGER không có quyền báo cáo tài chính; ACCOUNTANT không gọi danh sách căn hộ bị giới hạn quyền. TECHNICIAN xem công việc do API trả về trong phạm vi được phân công.

API danh sách User/Apartment/Resident/Invoice dùng phân trang và sắp xếp ở server. Các module hiện trả mảng dùng phân trang/tìm kiếm ở trình duyệt sau khi API đã lọc và giới hạn quyền. Bộ lọc nằm trong URL để tải lại vẫn giữ lựa chọn.

## Quy tắc tích hợp

- Axios hiểu cả lỗi HTTP lẫn `ApiResult.status = false` ở HTTP 200; chỉ hiển thị `userMessage`, không hiển thị `internalMessage`.
- Access token ở bộ nhớ; refresh token ở `sessionStorage` của tab. Khi nhận 401, các request đồng thời dùng chung một lượt refresh và retry tối đa một lần. 403/429/503 có thông báo riêng.
- Logout hoặc thay phiên hủy query và xóa cache. Response của phiên cũ không được ghi trở lại phiên mới. Mật khẩu, mã reset không đưa vào query cache.
- Tiền đã thu/dư nợ lấy từ API chi tiết hóa đơn. QR SePay chỉ được xác nhận sau webhook tiền vào được backend xác thực; giao diện không tự ghi thu. Thu thủ công qua ngân hàng/QR/ví vẫn cần mã giao dịch.
- Cư dân chỉ lấy danh sách căn hộ được API xác nhận; API vẫn kiểm tra quyền khi đọc/gửi dữ liệu. Mỗi phiếu gửi đúng payload theo SINGLE_CHOICE / MULTIPLE_CHOICE / YES_NO. Không gọi API kết quả cho cư dân khi biểu quyết chưa hoàn thành.
- Báo cáo giữ đúng nghĩa tổng phí theo kỳ hóa đơn. Chi phí/lợi nhuận `null` khi lọc block hiển thị “Chưa xác định”. Không biến thành 0 hoặc gọi đó là tiền thực thu.
- Số liệu dashboard đều được tổng hợp từ các API được cấp quyền, không có tỷ lệ tăng trưởng hay thông báo chưa đọc giả.
- SePay cần ngân hàng đã liên kết và webhook HTTPS tại backend; không đặt khóa trong frontend. Xem [hướng dẫn cấu hình](../docs/sepay-payment.md). Chưa cấu hình sẽ hiển thị lỗi từ API và cho thử lại.

## Cấu trúc

```text
src/
  app.tsx                # Routes, lazy loading, role guards, error boundary
  components/            # Shell, bảng, dialog có focus trap, form, trạng thái tải/lỗi/rỗng
  lib/                   # DTO TypeScript, Axios/refresh, QueryClient, Zustand, phân quyền
  pages/                 # Màn hình nghiệp vụ
  test/                  # Thiết lập kiểm thử
e2e/                     # Kiểm thử trình duyệt và API thật
public/icons/            # SVG từ bộ icon của thiết kế gốc
```

React 19, TypeScript strict, Vite 7, Tailwind CSS 4, TanStack Query 5, Zustand 5, Axios, React Router, React Hook Form + Zod, Radix Dialog, Recharts, Sonner. Font được phục vụ tại chỗ, không phụ thuộc Google Fonts.

Tham chiếu thiết kế: [Figma](https://www.figma.com/design/hjVQsh2UEm944ZyJzI1thl?node-id=3-244), nguồn scene và token trong `../design/figma`. Icon là SVG thành phần; không dùng ảnh toàn màn hình thay giao diện HTML.

## Kiểm tra

```powershell
npm run typecheck
npm run lint
npm test
npm run build
npm run test:e2e
```

Playwright mặc định dùng Google Chrome đã cài. `contracts.spec.ts` dùng phản hồi API kiểm thử để tái hiện lỗi 429/503 và HTTP 200 thất bại; những mock này chỉ nằm trong test. Các test live được bỏ qua nếu chưa đặt biến bên dưới.

Để chạy `live.spec.ts`, trỏ đến **backend kiểm thử riêng, dữ liệu dùng một lần**, bootstrap ADMIN `frontend_admin` / `FrontendVerify2026!`:

```powershell
$env:E2E_LIVE_API='http://127.0.0.1:8080/api'
npm run test:e2e
Remove-Item Env:E2E_LIVE_API
```

Không trỏ live suite vào dữ liệu vận hành: suite tạo tài khoản cho 5 vai trò, căn hộ, hóa đơn, thiết bị, lịch bảo trì, thông báo, sự kiện, biểu quyết và phản ánh; thực hiện khoản thu **kiểm thử** và xóa thiết bị **kiểm thử**. Mỗi lần chạy có hậu tố riêng. Frontend Vite cũng phải proxy đến cùng backend được chỉ định. Không dùng mật khẩu fixture cho môi trường thật.

Trong phiên triển khai này, live suite được chạy với Spring Boot hiện có, Redis tắt riêng cho tiến trình kiểm thử và H2 trong bộ nhớ, không sửa cấu hình hoặc dữ liệu PostgreSQL của dự án. Kết quả H2 không thay thế kiểm thử PostgreSQL/Redis ở môi trường triển khai.

## Build và triển khai

```powershell
npm run build
npm run preview
```

Sản phẩm tĩnh ở `dist/`. Máy chủ triển khai cần SPA fallback về `index.html` và reverse proxy `/api` đến Spring Boot; `.env.local`/Vite proxy không phải cấu hình reverse proxy của máy chủ sản phẩm. Mẫu Nginx nằm trong `deploy/nginx.conf`; thay upstream bằng địa chỉ backend thực tế và cấu hình HTTPS tại hạ tầng triển khai.
