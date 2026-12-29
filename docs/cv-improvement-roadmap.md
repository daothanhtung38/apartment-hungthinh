# Đánh giá dự án Hưng Thịnh Residence để đưa vào CV

Phạm vi: source backend/frontend, cấu hình, tài liệu, kiểm thử và khả năng triển khai trong repository hiện tại. Đây là dự án quản lý chung cư, không phải dự án đặt vé xem phim.

## Cập nhật triển khai ngày 29/12/2026

Đã triển khai CV-01–CV-10 và cả bốn hướng mở rộng trong source. Các nhận xét ở phần rà soát ban đầu phía dưới được giữ để đối chiếu lịch sử; không còn mô tả trạng thái source mới.

| Hạng mục | Kết quả |
|---|---|
| CV-01 | springdoc 3.2.1; kiểm tra OpenAPI, Swagger UI và Bearer tại runtime |
| CV-02 | README, ERD, sơ đồ kiến trúc, ảnh demo, quyền, quy tắc và tài liệu chạy |
| CV-03 | Docker full stack, prod/test/demo, reverse proxy/SSE/healthcheck; mẫu HTTPS Caddy |
| CV-04 | Flyway V1–V3, validate; test nâng schema legacy và giữ dữ liệu; không tự chuyển DB vận hành |
| CV-05 | workflow backend/frontend/Compose smoke, service containers, Surefire/JaCoCo/Playwright artifact |
| CV-06 | API + UI lọc/xử lý REVIEW, lý do, quyền kế toán và khóa giao dịch |
| CV-07 | audit cùng transaction, trước/sau theo danh sách trường an toàn; ADMIN tra cứu |
| CV-08 | readAt, unread count, SSE có Bearer, định tuyến thông báo và Redis Pub/Sub |
| CV-09 | trang server cho Device/Feedback/Notification/Event; V3 dựa trên EXPLAIN 10.001 thiết bị |
| CV-10 | request ID, log JSON production, health/metrics và benchmark có JSON kết quả |
| Mở rộng 1 | phản ánh: timeline, ảnh S3 riêng tư, ưu tiên/SLA, giữ lịch sử response |
| Mở rộng 2 | chỉ số, đơn giá hiệu lực, hóa đơn idempotent, job định kỳ và Excel |
| Mở rộng 3 | tiện ích: giữ 5 phút, slot 30 phút, xác nhận/hủy/hết hạn, kiểm thử tranh chấp |
| Mở rộng 4 | tòa nhà/block, gán căn hộ/thiết bị, snapshot chi phí bảo trì và phân bổ dữ liệu cũ |

Xem [README](../README.md), [API/quy tắc](operations.md), [triển khai/migration](deployment-and-migrations.md), [kết quả kiểm thử và benchmark](verification.md). HTTPS public, chạy CI trên GitHub và thanh toán ngân hàng live vẫn cần môi trường/tài khoản tương ứng; không coi các mục này đã được xác minh chỉ vì có mã cấu hình.

## Kết quả xác minh ở lượt rà soát

- 800 kiểm thử backend được chọn đã đạt, không có lỗi hoặc kiểm thử bị bỏ qua trong nhóm này.
- Nhóm backend trên chủ động loại `HungthinhApplicationTests`, các lớp PostgreSQL và `RedisLiveIntegrationTest` để không khởi động context hoặc kết nối dữ liệu vận hành.
- 18 kiểm thử frontend đã đạt; TypeScript và ESLint đạt.
- Không chạy lại Playwright, thử tải hoặc kiểm thử PostgreSQL/Redis trực tiếp trong lượt này. Các lớp kiểm thử tích hợp đã tồn tại trong source, gồm kiểm thử webhook SePay đồng thời và rollback.
- Thử đọc `http://127.0.0.1:8080/v3/api-docs` không kết nối được vì backend không lắng nghe tại địa chỉ đó lúc rà soát. Chưa kết luận tình trạng Swagger tại runtime.
- Không sửa source nghiệp vụ hoặc cấu hình riêng khi rà soát; báo cáo này là file mới duy nhất của lượt đánh giá.

## Những điểm hiện có nên thể hiện trên CV

- Backend Java 21/Spring Boot, PostgreSQL, JPA; frontend React/TypeScript, Tailwind, TanStack Query, Zustand và Axios.
- Năm vai trò với kiểm tra quyền dữ liệu căn hộ ở backend; JWT, refresh token, logout, mã reset một lần.
- Nghiệp vụ căn hộ/cư dân, hóa đơn, thanh toán nhiều đợt, báo cáo tài chính, thiết bị, bảo trì, phản ánh, thông báo, sự kiện và biểu quyết.
- Redis cho cache, quản lý token và rate limiting.
- Tích hợp QR/webhook SePay: khóa giao dịch theo hóa đơn, chống ghi trùng bằng unique constraint, nhật ký REVIEW và kiểm thử tranh chấp/rollback trên PostgreSQL.
- Kiểm thử nghiệp vụ, HTTP security, repository, frontend và Playwright. Tài liệu nghiệp vụ đã có trong `docs/`.

## Những việc nên ưu tiên

| ID | Ưu tiên | Công việc | Căn cứ hiện tại | Điều kiện hoàn thành |
|---|---|---|---|---|
| CV-01 | P0 | Đồng bộ Spring Boot và springdoc | `pom.xml` đang dùng Boot 4.1.2 với springdoc 2.8.8; không đúng họ tương thích được nhà cung cấp công bố | Chọn springdoc phù hợp Boot 4.1; kiểm tra `/v3/api-docs`, Swagger UI và Bearer authentication trên môi trường test |
| CV-02 | P0 | README gốc và hồ sơ dự án | Có README frontend và nhiều tài liệu nghiệp vụ, chưa có README ở gốc repository; metadata POM còn trống | Có ảnh demo, mô tả bài toán, ERD, sơ đồ kiến trúc, quyền theo vai trò, hướng dẫn chạy, môi trường test/demo và các quyết định kỹ thuật |
| CV-03 | P0 | Docker hóa toàn bộ và tách profile | Compose hiện chỉ có PostgreSQL/Redis; đã có mẫu Nginx nhưng chưa có Dockerfile cho ứng dụng; JPA dùng `ddl-auto=update` và bật SQL log | Có image backend/frontend, cấu hình dev/test/prod, HTTPS/reverse proxy khi triển khai, healthcheck và lệnh chạy toàn hệ thống; secret ở môi trường triển khai |
| CV-04 | P0 | Version hóa schema bằng Flyway hoặc Liquibase | Schema đang cập nhật qua Hibernate và script SQL thủ công trong `docs/sql` | Tạo mới DB và nâng cấp DB cũ bằng cùng bộ migration; dùng `validate` ở profile triển khai; kiểm thử bảo toàn dữ liệu |
| CV-05 | P0 | CI và môi trường kiểm thử độc lập | Chưa thấy workflow CI; các test DB/Redis trực tiếp phụ thuộc biến môi trường và dịch vụ được chuẩn bị trước | Mỗi PR chạy backend test, frontend typecheck/lint/test/build; dùng Testcontainers hoặc service containers riêng cho PostgreSQL/Redis; có báo cáo test và coverage |
| CV-06 | P1 | Màn hình đối soát SePay | Backend có `/api/payments/sepay/events`, frontend chưa có màn hình nhật ký/REVIEW | Kế toán lọc theo trạng thái/ngày/hóa đơn, xem lý do; xử lý REVIEW có phân quyền, khóa giao dịch, lý do và audit; xử lý lặp không tạo thêm khoản thu |
| CV-07 | P1 | Lịch sử thao tác nghiệp vụ | `BaseEntity` có thời gian tạo/sửa; chưa thấy audit log theo người thao tác và giá trị trước/sau | Theo dõi sửa/hủy hóa đơn, ghi thu, chuyển chủ, phân công và thay đổi quyền; ADMIN tra cứu được; không lưu mật khẩu/token trong audit |
| CV-08 | P1 | Thông báo đã đọc/chưa đọc và realtime | Có snapshot người nhận; `NotificationRecipient` chưa có trạng thái đọc; frontend đang polling 5–15 giây | Có `readAt`, số chưa đọc, đánh dấu đọc; SSE/WebSocket gửi đúng người nhận; tải lại vẫn giữ trạng thái và kiểm tra quyền ở server |
| CV-09 | P1 | Phân trang server và đo truy vấn | User/Apartment/Resident/Invoice có phân trang; Device/Feedback/Notification/Event còn trả List và chia trang ở client | Các danh sách lớn dùng Pageable, lọc/sắp xếp server; đo với dữ liệu mẫu; bổ sung index dựa trên truy vấn/EXPLAIN thay vì thêm theo phỏng đoán |
| CV-10 | P1 | Logging, quan sát và thử tải | `traceID` sinh trong response; lỗi còn có nơi `printStackTrace` hoặc bị gom thành 500 thiếu log liên kết; chưa thấy Actuator/Micrometer/kịch bản tải | Request ID xuyên request/log, log có cấu trúc, health/readiness và metrics được bảo vệ; có số đo p95, tỷ lệ lỗi, điều kiện máy và dữ liệu test |

P0 là nền tảng để người khác chạy và đánh giá dự án. P1 giúp chứng minh chiều sâu nghiệp vụ và khả năng vận hành.

## Chức năng mới phù hợp để chọn tiếp

**1. Hoàn thiện xử lý phản ánh.** Hiện phản ánh có một trường `response` thay thế câu trả lời cũ. Có thể thêm timeline bình luận, ảnh đính kèm, mức ưu tiên và SLA. Lưu file ở object storage, kiểm tra kích thước/loại file và quyền tải xuống. Tiêu chí demo: cư dân gửi ảnh → BQL phân công → kỹ thuật viên trả lời → cư dân xác nhận → lịch sử vẫn đầy đủ.

**2. Tự động tính phí theo chỉ số và đơn giá.** Hiện đã tạo hóa đơn hàng loạt và có job chuyển quá hạn; bước tiếp theo là nhập chỉ số điện/nước, đơn giá có hiệu lực theo thời gian, sinh hóa đơn định kỳ có khả năng chạy lại mà không tạo trùng, cùng xuất hóa đơn/báo cáo PDF hoặc Excel. Phân biệt tiền lập hóa đơn với tiền thực thu khi trình bày báo cáo.

**3. Đặt tiện ích chung cư.** Thêm đặt phòng sinh hoạt, sân thể thao hoặc tiện ích theo khung giờ. Đây là bài toán đặt chỗ phù hợp nghiệp vụ dự án và nối tiếp chủ đề xử lý đặt vé đồng thời: giữ chỗ có hạn, kiểm tra trùng lịch tại DB, transaction/idempotency, hủy/hết hạn và kiểm thử nhiều yêu cầu tranh cùng một chỗ. Chọn một loại tài nguyên trước và xác định rõ quy tắc khung giờ hoặc khoảng thời gian giao nhau.

**4. Chuẩn hóa tòa nhà/block và phân bổ chi phí.** Apartment đang dùng block dạng chuỗi; thiết bị dùng vị trí dạng văn bản. `FinancialService` đã ghi rõ chi phí theo block chưa xác định khi chưa có mô hình phân bổ. Có thể chuẩn hóa Building/Block, gắn thiết bị và chi phí bảo trì vào phạm vi, rồi hoàn thiện báo cáo chi phí theo block.

Nên chọn một chức năng mới sau nhóm P0 và đối soát/audit. Giữ cấu trúc modular monolith với các module nghiệp vụ rõ ràng để dễ theo dõi transaction và kiểm thử.

## Các tình huống nên có trong video/demo kỹ thuật

1. Cư dân thử truy cập hóa đơn căn hộ khác bị từ chối; tài khoản kế toán và cư dân có giao diện/quyền khác nhau.
2. Thanh toán hóa đơn nhiều đợt; replay webhook không tăng khoản thu; giao dịch dư tiền được đưa vào REVIEW.
3. Phân công/xử lý phản ánh và cư dân nhận cập nhật.
4. Hai yêu cầu cạnh tranh cùng tài nguyên: chỉ một yêu cầu thành công theo ràng buộc nghiệp vụ.
5. Chạy pipeline và khởi động bản demo từ môi trường sạch với dữ liệu giả lập.

Môi trường demo cần tài khoản/dữ liệu riêng, thông tin cư dân giả lập và chế độ thanh toán test được ghi rõ. Không dùng dữ liệu ngân hàng/cư dân thật làm nội dung công khai trong ảnh, video hoặc repository.

## Gợi ý ghi CV dựa trên phần đã có

> Phát triển ứng dụng quản lý chung cư bằng Spring Boot, PostgreSQL và React/TypeScript; triển khai phân quyền theo 5 vai trò và kiểm soát quyền truy cập dữ liệu căn hộ.

> Tích hợp QR/webhook SePay, thanh toán nhiều đợt và chống ghi nhận trùng bằng transaction, khóa ghi và unique constraint; xây dựng kiểm thử tranh chấp và rollback trên PostgreSQL.

> Sử dụng Redis cho caching, quản lý token và rate limiting; xây dựng kiểm thử nghiệp vụ, API security và giao diện.

Chỉ bổ sung số đo hiệu năng, coverage, quy mô người dùng hoặc trạng thái thanh toán live sau khi đo/xác minh. Con số 800 ở trên là số test đã thực thi trong lệnh lựa chọn, không phải số trường hợp integration/E2E hay bằng chứng chịu tải.

## Nguồn và vị trí đối chiếu

- [POM và dependency](../pom.xml), [Compose](../docker-compose.yml), [cấu hình JPA](../src/main/resources/application.properties).
- [Xử lý lỗi API](../src/main/java/com/hungthinh/hungthinh/controllers/ApiBaseController.java), [exception handler](../src/main/java/com/hungthinh/hungthinh/exceptions/GlobalExceptionHandler.java), [ApiResult](../src/main/java/com/hungthinh/hungthinh/models/global/ApiResult.java).
- [Luồng SePay](../src/main/java/com/hungthinh/hungthinh/services/implement/SePayService.java), [kiểm thử đồng thời PostgreSQL](../src/test/java/com/hungthinh/hungthinh/services/implement/SePayPostgresIntegrationTest.java).
- [Người nhận thông báo](../src/main/java/com/hungthinh/hungthinh/models/entities/bases/NotificationRecipient.java), [phản ánh](../src/main/java/com/hungthinh/hungthinh/models/entities/bases/Feedback.java), [báo cáo tài chính](../src/main/java/com/hungthinh/hungthinh/services/implement/FinancialService.java).
- [Ma trận Spring Boot/springdoc](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot): Boot 4 dùng springdoc 3.x; chọn nhánh cụ thể theo Boot 4.1.
- [Spring Boot: database initialization và migration](https://docs.spring.io/spring-boot/how-to/data-initialization.html).
- [Spring Boot: Testcontainers](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html).
