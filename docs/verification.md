# Xác minh và đo hiệu năng

## Chạy kiểm thử độc lập

`mvn test` mặc định không kết nối DB vận hành qua test context cũ. Để chạy toàn bộ kiểm thử PostgreSQL/Redis, dùng một DB test có quyền tạo schema và Redis test:

```powershell
$env:TEST_JDBC_URL='jdbc:postgresql://127.0.0.1:5434/test_database'
$env:TEST_JDBC_USERNAME='test_user'
$env:TEST_JDBC_PASSWORD='<mật khẩu DB test>'
$env:TEST_REDIS_HOST='127.0.0.1'
$env:TEST_REDIS_PORT='6379'
./scripts/Invoke-IntegrationTests.ps1
```

Script bật các nhóm CV/SePay/Device/Feedback/Notification/Resident/PostgreSQL và Redis, đặt timezone nhất quán. Test tự tạo schema/key prefix UUID, dọn đúng tài nguyên của mình; không `FLUSHDB/FLUSHALL`. Không đặt `RUN_APPLICATION_CONTEXT_TEST=true`: test context cũ có thể dùng cấu hình local; đã có `CvApplicationIntegrationTest` thay thế với cấu hình cô lập.

```powershell
cd frontend
npm run typecheck
npm run lint
npm test
npm run build
npm run test:e2e
```

Mặc định browser test dùng fixture cho các luồng hiện có. Để chạy 5 browser test mới với API/DB/S3/Redis thật, khởi động demo theo README, đọc mật khẩu từ file env riêng vào môi trường shell rồi đặt:

```powershell
$env:E2E_BASE_URL='http://127.0.0.1:18081'
$env:RUN_OPERATIONS_E2E='true'
$env:DEMO_PASSWORD='<DEMO_PASSWORD của demo>'
$env:DEMO_ADMIN_PASSWORD='<BOOTSTRAP_ADMIN_PASSWORD của demo>'
npm run test:e2e -- e2e/operations-live.spec.ts
```

Không chạy bộ này với dữ liệu thật: nó tạo tiện ích, giữ/hủy đặt chỗ, bình luận/ảnh và thông báo giả lập. Sáu test `live.spec.ts` cũ cần fixture/backend riêng qua `E2E_LIVE_API`; không bật chúng bằng tài khoản demo mới vì tên/mật khẩu fixture khác nhau.

## Các tình huống đã kiểm tra

- Spring Boot khởi động trên schema PostgreSQL riêng, Flyway tạo schema và Hibernate `validate`; OpenAPI và Swagger UI trả 200, API có Bearer auth, CORS theo origin cấu hình và request ID đồng nhất.
- Hai cư dân tranh cùng tiện ích: một thành công; retry cùng key, xác nhận, chặn hủy của người khác, hủy và thu hồi giữ chỗ hết hạn.
- Đơn giá theo kỳ, nhập chỉ số, sinh lại trả cùng hóa đơn, tải Excel; cư dân khác không được xuất hóa đơn đó.
- Hai yêu cầu đối soát cùng event chỉ tạo một khoản thu; hai khoản tiền mặt đồng thời cộng đủ hóa đơn; audit lưu dữ liệu thu tiền được cho phép.
- Timeline giữ các câu trả lời cũ, SLA và giới hạn người xem; PNG được lưu/tải từ S3 thật, người ngoài bị 403.
- Thông báo chỉ người nhận được đánh dấu đọc; SSE qua Redis tới cư dân được chọn, không gửi tới cư dân khác và không mang nội dung riêng tư.
- Phân bổ chi phí cũ có lý do; đổi block thiết bị không di chuyển chi phí lịch sử.
- Nâng snapshot schema legacy có dữ liệu, giữ UUID/hash mật khẩu/token version, số tiền và liên kết hóa đơn/khoản thu; chạy migration lại không tạo thay đổi.
- Desktop/mobile 390px với các trang mới; tạo tiện ích và luồng giữ/xác nhận/hủy bằng UI.

## Kết quả chạy trên máy phát triển

Ngày 29/12/2026, Windows, Java 21, PostgreSQL 17 và Redis thực. Bộ backend: **818 test được phát hiện, 817 đạt, 1 bỏ qua**, không failure/error. Một test bỏ qua là `HungthinhApplicationTests` cũ; full application/migration và các test DB/Redis đã được bật.

Frontend: **18 unit test đạt**, typecheck/lint/production build đạt. Playwright chạy tổng hợp **17 đạt, 6 bỏ qua**; 6 test live cũ thiếu fixture riêng được nêu phía trên. Trong 17 test đạt có 5 test mới dùng full stack Compose thật. Các số test không phải số kịch bản tải hoặc số người dùng được hỗ trợ.

JaCoCo backend sau bộ test đầy đủ: **79,57% dòng (3.372/4.238)** và **70,53% nhánh (1.656/2.348)**; không bao gồm coverage frontend. [Tóm tắt JSON](performance/verification-summary.json) lưu phạm vi và số đếm; báo cáo HTML chi tiết được sinh trong `target/site/jacoco/`.

CI đã có cấu hình 3 job: backend với PostgreSQL/Redis services; frontend; Compose smoke với trình duyệt và S3 thật. Workflow chưa được xác nhận chạy trên GitHub trong lượt triển khai này; cần push/PR để có kết quả remote và artifact. Báo cáo local: `target/surefire-reports/`, `target/site/jacoco/`, `frontend/playwright-report/`.

## Benchmark chỉ đọc

Script [load-check.mjs](../scripts/load-check.mjs) dùng Node fetch, timeout 20 giây, 10 request warmup, giới hạn số request/concurrency. Cấp `LOAD_TOKEN` hoặc `LOAD_USERNAME/LOAD_PASSWORD` qua env, không đưa token vào URL hoặc file kết quả. Ví dụ chạy từ root:

```powershell
$env:LOAD_BASE_URL='http://127.0.0.1:18081'
$env:LOAD_USERNAME='demo_admin'
$env:LOAD_PASSWORD='<mật khẩu demo>'
$env:LOAD_DATASET='10001 synthetic devices'
node scripts/load-check.mjs
```

Lần đo: Intel i5-12500H, 16 logical CPU, RAM host 16 GiB, Node 24.22, backend/PostgreSQL/Redis trong Docker Desktop, HTTP qua Nginx loopback. Dữ liệu 10.001 thiết bị giả lập; endpoint `/api/devices?paged=true&size=20&sort=createTime,desc`. Mỗi lần 200 request, concurrency 8, warmup 10:

| Lần đo | p50 | p95 | p99 | lỗi |
|---|---:|---:|---:|---:|
| trước index | 33,42 ms | 41,68 ms | 62,06 ms | 0/200 |
| sau index | 27,29 ms | 38,07 ms | 69,38 ms | 0/200 |

JSON gốc: [trước](performance/load-before.json), [sau](performance/load-after.json). Đây là mẫu nhỏ trên localhost, có ảnh hưởng cache/JIT/tải nền và đã khởi động lại backend giữa hai lần; không quy toàn bộ chênh lệch HTTP cho index, không suy ra khả năng phục vụ production hay số cư dân đồng thời.

EXPLAIN cho truy vấn trang đầu với cùng thứ tự sort:

- [Trước index](performance/device-before.txt): Seq Scan 10.001 dòng + top-N sort, execution 2,053 ms.
- [Sau index](performance/device-after.txt): Index Scan `idx_device_created_id`, execution 0,076 ms. Index được đưa vào V3 sau khi quan sát plan.

Các index quan hệ/FK ở V2 hỗ trợ các bộ lọc thường dùng; hiện chỉ index trang thiết bị có so sánh EXPLAIN ghi lại. Chưa có benchmark full-text, soak test dài hạn, stress test mất node, SLA production hoặc đo hiệu năng public HTTPS.
