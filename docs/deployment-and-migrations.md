# Triển khai, profile và migration

## Profile

| Profile | Schema | Cấu hình riêng |
|---|---|---|
| mặc định/local | Hibernate `update`, Flyway tắt để giữ cách chạy IDE hiện có | `.local/sepay.properties` nếu đã cấu hình |
| `dev` | giống local, tắt SQL log, bật Swagger | dùng khi chạy IDE với profile rõ ràng |
| `test` | Flyway + Hibernate `validate` | xóa import local, tắt SePay/admin seeder/billing job |
| `prod` | Flyway + Hibernate `validate` | DB/JWT/storage qua môi trường; Swagger tắt mặc định; log JSON ECS |
| `prod,demo` | giống prod | chỉ tạo dữ liệu giả khi `DEMO_ENABLED=true`, bắt buộc `DEMO_PASSWORD` |

Để chạy production, sao chép `.env.example` thành `.env` và điền mật khẩu/khóa ngẫu nhiên. Không dùng khóa của bản demo cho dữ liệu thật. Chạy `docker compose -f compose.app.yml up -d --build`. Backend, PostgreSQL, Redis và S3 chỉ giao tiếp trong mạng Compose; frontend bind loopback. Có thể cấu hình dịch vụ S3 ngoài bằng `STORAGE_ENDPOINT`, `STORAGE_ACCESS_KEY`, `STORAGE_SECRET_KEY` khi chạy backend ngoài Compose.

Để triển khai HTTPS, đặt `DOMAIN` trỏ tới VPS, mở cổng 80/443 rồi chạy:

```sh
docker compose -f compose.app.yml -f compose.https.yml up -d --build
```

Caddy xin và gia hạn chứng chỉ, Nginx phục vụ SPA và proxy `/api/`. SSE tắt proxy buffering và có timeout riêng; backend đóng kết nối sau 55 giây để client kết nối/xác thực lại. Không publish trực tiếp cổng backend/DB/Redis/S3 ra Internet. HTTPS public cần DNS/VPS của người triển khai; không được tạo tự động trong lần sửa source.

SePay mặc định tắt. Chỉ bật khi có tài khoản/webhook HTTPS và cấu hình ngân hàng đúng; xem [sepay-payment.md](sepay-payment.md). Không dùng giao dịch demo làm chứng từ ngân hàng thật.

Compose dùng image SeaweedFS `4.59` cho S3 thay vì phụ thuộc image MinIO không còn tải công khai ổn định. SDK MinIO được dùng như S3 client, không yêu cầu server MinIO. Tham khảo [hướng dẫn container SeaweedFS](https://github.com/seaweedfs/seaweedfs/blob/master/docker/README.md), [bản phát hành đã chọn](https://github.com/seaweedfs/seaweedfs/releases/tag/4.59). Với dịch vụ thật cần backup volume DB/S3 và kiểm tra phục hồi định kỳ.

## Cơ sở dữ liệu mới

Flyway tự chạy `V1__baseline.sql`, `V2__relations_and_indexes.sql` và các version sau theo thứ tự, sau đó Hibernate kiểm tra schema. V1 tạo bảng còn thiếu và không ghi đè dữ liệu. V2 thêm quan hệ/cột mới, ràng buộc và index. Không sửa migration đã chạy trên môi trường chia sẻ; tạo version tiếp theo.

## Chuyển DB cũ từ Hibernate sang Flyway

Không bật `baseline-on-migrate` đại trà. Dừng các instance ghi dữ liệu, backup DB và phục hồi backup sang DB thử trước. Kiểm tra đúng DB/schema và đối chiếu các script nâng cấp cũ trong `docs/sql/` nếu DB còn ở phiên bản trước các module tài khoản, SePay hoặc biểu quyết.

Với schema ngay trước lần nâng cấp này:

1. Chạy bản sao bằng profile `prod`, trỏ `DB_URL/DB_USERNAME/DB_PASSWORD` tới **bản sao**.
2. Bật một lần `SPRING_FLYWAY_BASELINE_ON_MIGRATE=true` và `SPRING_FLYWAY_BASELINE_VERSION=0`. Version 0 giúp V1 vẫn chạy để tạo các bảng mới; không baseline tại 1.
3. Flyway giữ nguyên bảng/dữ liệu đã có, tạo bảng thiếu, thêm cột nullable và constraint của V2. Hibernate `validate` sẽ chặn startup nếu schema cũ không tương thích. Constraint sẽ chặn dữ liệu trùng/sai; không tự xóa hay sửa dữ liệu để vượt qua lỗi.
4. So sánh số bản ghi, số dư hóa đơn/tổng thanh toán, tài khoản và liên kết căn hộ trước/sau. Đăng nhập, xem báo cáo và thử luồng nghiệp vụ trên bản sao.
5. Chỉ khi bản sao đạt kiểm tra mới thực hiện cùng quy trình trên DB đích đã backup. Xóa biến baseline sau lần đầu; các lần khởi động sau dùng mặc định `false`.

Không chạy `Flyway clean`, `repair` hoặc xóa `flyway_schema_history` để bỏ qua checksum. Không dùng `ddl-auto=create` cho dữ liệu cần giữ. Khi migration thất bại, dừng ứng dụng và sửa nguyên nhân dữ liệu/schema trên bản sao; rollback bằng backup cùng phiên bản ứng dụng tương ứng.

`MigrationAdoptionIntegrationTest` tạo schema legacy giả lập có dữ liệu, bỏ các bảng/cột mới, nâng từ baseline 0 và kiểm tra UUID/password hash/token version được giữ, migration chạy lại không thay đổi. Đây là kiểm thử snapshot hỗ trợ, không thay thế kiểm tra backup của từng hệ thống đã tùy biến.

## Quan sát

- `/actuator/health/liveness`, `/actuator/health/readiness`: probe cho container; readiness ở prod kiểm tra cả PostgreSQL và Redis.
- `/actuator/metrics`, `/actuator/prometheus`: cần ADMIN, không proxy ra public trong cấu hình frontend.
- Response có `X-Request-ID`; `ApiResult.traceID` dùng cùng ID. Client có thể gửi ID tối đa 64 ký tự hợp lệ. Log production ECS có MDC `requestId`, method/path/status/thời gian.
- Không log Authorization, request body, mật khẩu, refresh token hoặc khóa ngân hàng. Audit chỉ dùng các trường được cho phép.

Khi cần xem metrics qua mạng nội bộ, scrape backend bằng tài khoản/quyền được quản lý. Cấu hình hiện tại dùng Bearer JWT nên cần cơ chế cấp/đổi token cho scraper hoặc một cơ chế xác thực hạ tầng riêng trước khi vận hành dài hạn.
