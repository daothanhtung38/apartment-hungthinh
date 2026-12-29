# Hưng Thịnh Residence

Webapp quản lý chung cư cho ban quản lý, kế toán, kỹ thuật viên và cư dân. Backend Java 21/Spring Boot, PostgreSQL, Redis; frontend React/TypeScript, Tailwind CSS, TanStack Query, Zustand và Axios.

Ứng dụng hỗ trợ quản lý căn hộ/cư dân, phân quyền dữ liệu, hóa đơn và thanh toán nhiều đợt, QR/webhook SePay, báo cáo tài chính, thiết bị/bảo trì, phản ánh, thông báo, sự kiện và biểu quyết.

Các module mở rộng gồm lịch sử phản ánh có ảnh riêng tư/SLA; chỉ số điện nước, đơn giá theo thời gian và xuất Excel; đặt tiện ích có giữ chỗ hết hạn; tòa nhà/block và phân bổ chi phí bảo trì. Có màn hình đối soát, audit và cập nhật SSE.

![Màn hình chỉ số và đơn giá trên dữ liệu demo](docs/images/demo-operations.png)

## Chạy bản demo bằng Docker

Cần Docker Compose v2, kết nối mạng để tải image/dependency. Chạy từ thư mục chứa `pom.xml`:

```powershell
./scripts/New-DemoEnvironment.ps1
docker compose -p hungthinh-demo -f compose.app.yml -f compose.demo.yml --env-file .local/demo.env up -d --build
```

Mở [trang đăng nhập](http://127.0.0.1:18081/login). Tài khoản `demo_admin` dùng `BOOTSTRAP_ADMIN_PASSWORD` trong `.local/demo.env`. Các tài khoản `demo_resident`, `demo_other`, `demo_manager`, `demo_accountant`, `demo_technician` dùng `DEMO_PASSWORD` trong cùng file. Script tạo mật khẩu ngẫu nhiên và không ghi vào Git.

Bản demo tạo 10.001 thiết bị, căn hộ, phản ánh, đơn giá/chỉ số và một giao dịch REVIEW giả lập. SePay bị tắt trong `compose.demo.yml`. Lần khởi động sau giữ dữ liệu; seeder không tạo lại khi đã có `demo_resident`.

```powershell
docker compose -p hungthinh-demo -f compose.app.yml -f compose.demo.yml --env-file .local/demo.env ps
docker compose -p hungthinh-demo -f compose.app.yml -f compose.demo.yml --env-file .local/demo.env down
```

`down` giữ volume. Dùng tên project và cơ sở dữ liệu riêng cho demo. Với triển khai thật, dùng `compose.app.yml`, tự cấu hình `.env` từ `.env.example`, không bật profile `demo` và xem [hướng dẫn triển khai/migration](docs/deployment-and-migrations.md). Hướng dẫn chạy bằng IDE nằm ở [local-development.md](docs/local-development.md).

Dự án đã có DB cũ cần thực hiện quy trình migration trên bản sao và kiểm tra trước khi dùng các chức năng mới trên DB đó. Không dùng cơ chế tạo DB demo để thay thế dữ liệu hiện có.

## Các màn hình mới

| Đường dẫn | Quyền |
|---|---|
| `/operations/booking` | ADMIN, MANAGER, RESIDENT; cư dân đặt chỗ của mình |
| `/operations/billing` | ADMIN, ACCOUNTANT |
| `/operations/directory` | ADMIN, MANAGER, ACCOUNTANT; quản lý ghi, kế toán xem |
| `/operations/sepay` | ADMIN, ACCOUNTANT |
| `/operations/audit` | ADMIN |
| `/feedback/{id}` | Người gửi, BQL hoặc nhân sự được phân công |

Backend kiểm tra quyền và quyền sở hữu độc lập với menu frontend. ADMIN quản trị tài khoản; MANAGER điều hành; ACCOUNTANT quản lý tài chính; TECHNICIAN xử lý công việc được giao; RESIDENT chỉ truy cập dữ liệu được phép của mình.

## Kiến trúc

```mermaid
flowchart LR
  Browser[React / TypeScript] --> Gateway[Caddy HTTPS + Nginx]
  Gateway --> API[Spring Boot modular monolith]
  API --> PG[(PostgreSQL / Flyway)]
  API --> Redis[(Redis: cache, token, rate limit, pub/sub)]
  API --> Storage[(Private S3 object storage)]
  Bank[SePay webhook] --> Gateway
  API -->|SSE invalidation, JWT| Browser
```

Các nghiệp vụ dùng transaction tại service. Khóa ghi và unique constraint bảo vệ khoản thu, biểu quyết và khung đặt chỗ. Audit ghi cùng transaction; cache/SSE được phát sau commit. Ảnh chỉ tải qua API có kiểm tra quyền, không phát URL public. Compose dùng SeaweedFS S3; lớp lưu trữ cũng nhận endpoint MinIO/S3 tương thích.

```mermaid
erDiagram
  USER ||--o{ APARTMENT : owns
  APARTMENT ||--o{ RESIDENT : houses
  APARTMENT ||--o{ INVOICE : billed
  INVOICE ||--o{ PAYMENT : receives
  BUILDING ||--o{ BLOCK : contains
  BLOCK ||--o{ APARTMENT : locates
  BLOCK ||--o{ DEVICE : locates
  DEVICE ||--o{ MAINTENANCE : serviced
  BLOCK ||--o{ MAINTENANCE : allocated_at_completion
  APARTMENT ||--o{ METER_READING : records
  UTILITY_TARIFF ||--o{ INVOICE : prices_by_period
  USER ||--o{ FEEDBACK : submits
  FEEDBACK ||--o{ FEEDBACK_COMMENT : retains
  FEEDBACK ||--o{ FEEDBACK_ATTACHMENT : protects
  NOTIFICATION ||--o{ NOTIFICATION_RECIPIENT : delivers
  USER ||--o{ NOTIFICATION_RECIPIENT : reads
  AMENITY ||--o{ BOOKING : reserves
  BOOKING ||--o{ AMENITY_SLOT : locks
  VOTE ||--o{ VOTE_RECORD : collects
```

ERD trên mô tả quan hệ nghiệp vụ; các bảng module mới dùng UUID và FK trong migration thay vì ánh xạ tất cả thành quan hệ JPA. Schema đầy đủ nằm trong `src/main/resources/db/migration/`.

## Quy tắc đáng chú ý

- Đặt tiện ích theo khung 30 phút, tối đa 4 giờ, trong 90 ngày tới; giữ 5 phút. Retry cùng `requestKey` không tạo thêm lượt đặt. Cần xác nhận trước khi hết hạn.
- Chỉ số điện/nước liên tục giữa hai kỳ, bất biến sau ghi nhận; đơn giá lấy phiên bản mới nhất có hiệu lực tại kỳ hóa đơn. Sinh lại cùng căn hộ/kỳ trả hóa đơn hiện có. Tiền VND làm tròn HALF_UP đến đồng. Phí quản lý/gửi xe hiện là mức cố định mỗi căn hộ mỗi tháng.
- Chi phí bảo trì lưu block tại lúc hoàn thành. Di chuyển thiết bị không đổi chi phí lịch sử. Bảo trì cũ cần phân bổ một lần với lý do. Báo cáo theo block giữ `null` khi còn chi phí chưa phân bổ; doanh thu là tiền lập hóa đơn, không phải tiền thực thu.
- Đối soát chỉ xử lý REVIEW. Áp khoản thu cần đúng ngân hàng/tài khoản, đúng chiều tiền vào, không vượt dư nợ. Tiền dư cần xử lý riêng; API không tự hoàn tiền hoặc chia sang hóa đơn khác.
- Thông báo lưu người nhận và `readAt`. SSE gửi gợi ý tải lại, không chứa nội dung riêng tư; thay đổi thông báo được định tuyến đến người nhận và BQL. Mọi lần tải lại vẫn kiểm tra quyền trên server.

Chi tiết API và giới hạn: [operations.md](docs/operations.md).

## Kiểm thử và đo lường

```powershell
./mvnw.cmd test
cd frontend
npm ci
npm run typecheck
npm run lint
npm test
npm run build
npm run test:e2e
```

Test cần PostgreSQL/Redis được bật rõ bằng biến môi trường và dùng schema/key riêng. [Hướng dẫn kiểm thử](docs/verification.md) có lệnh cho full application, migration, webhook đồng thời, Redis và trình duyệt live. Workflow [ci.yml](.github/workflows/ci.yml) chuẩn bị service containers, lưu Surefire, JaCoCo và kết quả frontend. Báo cáo JaCoCo nằm ở `target/site/jacoco/index.html`.

Script [load-check.mjs](scripts/load-check.mjs) đo HTTP chỉ đọc với warmup, concurrency, p50/p95/p99 và tỷ lệ lỗi. [Kết quả xác minh](docs/verification.md) ghi rõ môi trường, dữ liệu và phạm vi đo; không suy diễn số request thành số người dùng đồng thời.

## Hồ sơ kỹ thuật / CV

- [Backlog gốc và trạng thái triển khai](docs/cv-improvement-roadmap.md)
- [Quyết định triển khai, Flyway và HTTPS](docs/deployment-and-migrations.md)
- [Quy tắc/API các module mới](docs/operations.md)
- [Kiểm thử, benchmark và giới hạn](docs/verification.md)

Ví dụ mô tả: “Phát triển hệ thống quản lý chung cư với Spring Boot/PostgreSQL và React/TypeScript; triển khai phân quyền theo 5 vai trò, thanh toán idempotent, đặt tiện ích có giữ chỗ hết hạn, audit, SSE và pipeline kiểm thử.” Chỉ thêm số đo từ lần chạy có lưu báo cáo và ghi rõ môi trường.
