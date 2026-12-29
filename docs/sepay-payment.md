# Thanh toán hóa đơn qua SePay

Đã tích hợp QR chuyển khoản ngân hàng và webhook xác nhận tiền vào. SePay mặc định tắt vì dự án chưa có tài khoản ngân hàng liên kết và địa chỉ HTTPS công khai. Chưa có giao dịch ngân hàng thật nào được thực hiện khi phát triển tính năng này.

## Luồng hoạt động

1. Cư dân mở hóa đơn của mình → **Thanh toán qua SePay**.
2. Backend kiểm tra quyền căn hộ, dư nợ, trạng thái hóa đơn và sinh mã đối chiếu duy nhất `HT` + 16 chữ số. Mã giữ nguyên cho các đợt trả của cùng hóa đơn.
3. Trang hiển thị QR, ngân hàng, chủ tài khoản, số tiền và nội dung. Có thể chọn trả một phần bằng số VND nguyên dương không vượt dư nợ.
4. SePay gửi webhook khi ngân hàng báo tiền vào. Backend xác thực API key, kiểm tra tài khoản/ngân hàng, mã hóa đơn và số tiền trước khi ghi `Payment`.
5. Trang tự kiểm tra hóa đơn mỗi 5 giây và khi quay lại tab. Trả thiếu sẽ cập nhật dư nợ, trả đủ chuyển `PAID`; hóa đơn quá hạn vẫn `OVERDUE` đến khi trả đủ. Có nút **Kiểm tra thanh toán** để tải ngay.

Tạo QR, xem ảnh hoặc bấm kiểm tra không ghi nhận tiền. Chỉ webhook hợp lệ hoặc kế toán được cấp quyền mới ghi khoản thu. Cư dân không có nút/API tự xác nhận đã trả tiền.

## Chuẩn bị SePay

1. Tạo tài khoản [SePay](https://my.sepay.vn) và liên kết tài khoản ngân hàng của BQL. Bắt đầu với **Test mode** và backend/database kiểm thử riêng.
2. Bản tích hợp này dùng tài khoản ngân hàng thường; giao dịch có `subAccount` khác rỗng được chuyển sang `REVIEW`, chưa hỗ trợ VA/TKP.
3. Chuẩn bị URL HTTPS tới backend. Khi chạy local, có thể dùng tunnel HTTPS trỏ vào **8080**, ví dụ `ngrok http 8080` nếu máy đã cài ngrok. Không dùng địa chỉ `127.0.0.1` làm URL webhook trên SePay.
4. Ở cấu hình mã thanh toán của SePay, thêm tiền tố **HT**, hậu tố **16–16 ký tự**, loại **Số nguyên**, bật nhận diện. Tham khảo [cấu hình mã thanh toán](https://developer.sepay.vn/vi/sepay-webhooks/cau-hinh-ma-thanh-toan).

## Cấu hình backend

Tại thư mục chứa `pom.xml`, tạo file cấu hình riêng (không ghi đè file đã có):

```powershell
New-Item -ItemType Directory -Path .local -Force | Out-Null
if (!(Test-Path .local/sepay.properties)) {
    Copy-Item docs/examples/sepay.properties.example .local/sepay.properties
}
```

Điền trong `.local/sepay.properties`:

```properties
app.sepay.enabled=true
app.sepay.bank-code=Vietcombank
app.sepay.bank-gateway=Vietcombank
app.sepay.account-number=<SO_TAI_KHOAN_DA_LIEN_KET>
app.sepay.account-name=<TEN_CHU_TAI_KHOAN>
app.sepay.webhook-api-key=<KHOA_NGAU_NHIEN_IT_NHAT_32_KY_TU>
```

`bank-code` là mã ngân hàng được dịch vụ QR hỗ trợ; `bank-gateway` phải khớp trường `gateway` trong giao dịch/webhook SePay (không phân biệt hoa thường). Không suy đoán hai giá trị này luôn giống nhau với mọi ngân hàng. Số tài khoản cần đúng tài khoản SePay theo dõi. Kiểm tra tên người thụ hưởng trong ứng dụng ngân hàng khi dùng lần đầu.

Có thể tự sinh khóa bằng PowerShell 7:

```powershell
$sepayWebhookKey = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

Lưu cùng khóa vào file riêng và cấu hình webhook SePay. Không gửi khóa vào chat, frontend, Git hoặc URL. Không nhầm khóa webhook tự đặt với API token dùng để gọi API quản trị SePay; luồng này không cần API token quản trị.

`application.properties` tự import `.local/sepay.properties` khi chạy từ repo hoặc thư mục cha. File này tách khỏi `.local/application.properties` do script khởi động quản lý để không mất cấu hình SePay sau khi chạy lại script. `.local/` đã được Git ignore. Khi triển khai có thể bỏ file local và dùng các biến môi trường tương ứng:

| Biến | Ý nghĩa |
|---|---|
| `SEPAY_ENABLED` | `true` sau khi cấu hình đủ |
| `SEPAY_BANK_CODE` | Mã ngân hàng để tạo QR |
| `SEPAY_BANK_GATEWAY` | Tên ngân hàng trong webhook |
| `SEPAY_ACCOUNT_NUMBER` | Số tài khoản nhận |
| `SEPAY_ACCOUNT_NAME` | Tên chủ tài khoản |
| `SEPAY_WEBHOOK_API_KEY` | Khóa xác thực webhook, tối thiểu 32 ký tự |

Khởi động lại backend sau khi đổi cấu hình. Nếu bật SePay mà thiếu cấu hình, backend dừng khởi động với thông báo cấu hình chưa hợp lệ; không dùng giá trị giả làm tài khoản nhận tiền. Khi chưa sẵn sàng, giữ `enabled=false`.

## Tạo webhook trong SePay

- URL: `https://<TEN_MIEN_BACKEND>/api/payments/sepay/webhook`.
- Phương thức: **POST**, dữ liệu **JSON**.
- Chọn đúng tài khoản đã liên kết; nhận giao dịch **tiền vào**.
- Bảo mật: **API Key**, nhập đúng `app.sepay.webhook-api-key`. SePay gửi `Authorization: Apikey <khóa>` theo [tài liệu xác thực](https://developer.sepay.vn/vi/sepay-webhooks/xac-thuc).
- Nếu lọc theo mã, dùng mẫu `HT` đã cấu hình ở trên.
- Bật gửi lại khi endpoint lỗi. Hệ thống trả **201** với `{"success":true}` sau khi giao dịch DB hoàn tất, tương thích cả webhook cũ yêu cầu 201. Xem [hợp đồng webhook](https://developer.sepay.vn/vi/sepay-webhooks/tich-hop-webhook).
- Không cần Bearer JWT cho endpoint webhook. Các endpoint tạo QR/xem hóa đơn vẫn yêu cầu đăng nhập và kiểm tra quyền.

## API của dự án

| Phương thức | URL | Quyền |
|---|---|---|
| POST | `/api/invoices/{invoiceNumber}/sepay/qr` | ADMIN, MANAGER, ACCOUNTANT, RESIDENT có quyền căn hộ |
| POST | `/api/payments/sepay/webhook` | API key SePay; không nhận JWT thay thế |
| GET | `/api/payments/sepay/events?status=REVIEW&page=0&size=20` | ADMIN, ACCOUNTANT |

Tạo QR có body tùy chọn `{"amount":400000}`; bỏ body hoặc amount để dùng dư nợ hiện tại. Response nằm trong `ApiResult.data`, gồm `provider`, `invoiceNumber`, `bankCode`, `accountNumber`, `accountName`, `amount`, `transferContent`, `qrImageUrl`. Ảnh QR lấy từ URL cố định `https://vietqr.app/img` theo [hướng dẫn tạo QR của SePay](https://developer.sepay.vn/vi/sepay-webhooks/tao-qr-va-form-thanh-toan).

API events dùng cấu trúc phân trang `PageResponse` hiện có (`content`, `page`, `size`, `totalElements`, ...), giới hạn tối đa 100 dòng/lần; sắp mới nhất trước. Đây là API đối soát cho BQL/kế toán, chưa có màn hình quản trị giao dịch SePay riêng.

## Chống ghi trùng và đối soát

- `sepay_webhook_events.provider_transaction_id` duy nhất. PostgreSQL `INSERT ... ON CONFLICT DO NOTHING` chỉ cho một request xử lý cùng ID, kể cả khi đến đồng thời hoặc nội dung replay bị đổi sang hóa đơn khác.
- Khóa ghi Invoice được dùng chung với luồng thu thủ công/sửa/hủy, nên hai giao dịch không thể cùng sử dụng dư nợ cũ.
- Bản ghi webhook, Payment và trạng thái hóa đơn commit cùng giao dịch. Nếu DB lỗi, rollback cả khóa chống trùng để SePay có thể gửi lại; không trả xác nhận thành công khi ghi thu thất bại.
- Payment tự động dùng `paymentCode=SP<id>`, `transactionId=SEPAY:<id>`, phương thức `BANK_TRANSFER`, ngày giao dịch ngân hàng theo giờ Việt Nam và không có nhân viên thu tiền (`receivedBy=null`). Nhập thủ công không được dùng tiền tố `SEPAY:`.
- Cache báo cáo tài chính được vô hiệu hóa sau commit. Trang QR cập nhật danh sách hóa đơn/tổng quan khi phát hiện số tiền đã thu thay đổi.

Trạng thái sự kiện:

| Trạng thái | Xử lý |
|---|---|
| APPLIED | Đã ghi thu vào hóa đơn |
| IGNORED | Tiền ra hoặc nội dung không có mã HT |
| REVIEW | Sai ngân hàng/tài khoản/VA, nhiều mã HT, mã không tồn tại, hóa đơn PAID/CANCELLED, số tiền dư/không hợp lệ, ngày sai hoặc tham chiếu đã ghi thủ công |
| RECEIVED | Trạng thái nội bộ trong giao dịch, không phải xác nhận thu |

REVIEW không tự tạo khoản thu, không tự cấn tiền sang hóa đơn khác và không tự hoàn tiền. Kế toán kiểm tra giao dịch tại SePay/ngân hàng theo `transactionId`, sau đó xử lý qua nghiệp vụ thu thủ công bằng mã tham chiếu ngân hàng nếu thích hợp. Phải kiểm tra nhật ký để tránh ghi thêm cho giao dịch đã APPLIED. Webhook đã ghi REVIEW không tự chuyển sang APPLIED khi replay cùng ID.

## Kiểm thử trước khi dùng thật

1. Dùng tài khoản/database sandbox, tạo căn hộ và hóa đơn thử. Bật SePay chỉ trên môi trường kiểm thử.
2. Đăng nhập cư dân, tạo QR từ hóa đơn. Chưa gửi webhook thì trạng thái phải giữ nguyên.
3. Dùng Test mode SePay tạo giao dịch mô phỏng đúng tài khoản, số tiền và nội dung HT trên QR; kiểm tra nhật ký webhook, khoản thu và dư nợ.
4. Replay giao dịch đó: không được tăng số tiền đã thu. Gửi giao dịch mới trả phần còn lại: hóa đơn chuyển PAID.
5. Thử sai key (401), sai tài khoản/chuyển dư/hóa đơn hủy (REVIEW), mất DB (5xx và có thể retry). Nút gửi thử webhook với `id=0` chỉ kiểm tra kết nối, được phản hồi thành công nhưng không ghi thu.

Kiểm thử tự động:

```powershell
.\mvnw.cmd '-Dtest=SePayServiceTest,SePayControllerTest,BillingAccessTest,AccountBillingControllerTest' test
cd frontend
npm run test:e2e -- e2e/sepay-payment.spec.ts
```

`SePayPostgresIntegrationTest` kiểm tra DB thật trong schema ngẫu nhiên rồi dọn sạch: webhook đồng thời/trùng ID, tranh chấp dư nợ, replay đổi hóa đơn, rollback sau INSERT rồi retry. Bật bằng `RUN_SEPAY_POSTGRES_TESTS=true` và cấp `SEPAY_TEST_JDBC_URL`, `SEPAY_TEST_JDBC_USERNAME`, `SEPAY_TEST_JDBC_PASSWORD`; chạy `-Dtest=SePayPostgresIntegrationTest`. Kiểm thử không ghi vào schema dữ liệu vận hành và không kết nối API ngân hàng thật.

## Schema và tương thích

Đã thêm cột nullable `invoices.sepay_payment_code` và bảng `sepay_webhook_events`. Với cấu hình local `ddl-auto=update`, Hibernate bổ sung khi khởi động; nếu triển khai bằng migration/validate, chạy [sepay-upgrade.sql](sql/sepay-upgrade.sql) trước khi cập nhật ứng dụng.

Các hóa đơn, khoản thu và API thu thủ công hiện có được giữ nguyên. API `/vietqr` cũ vẫn là hướng dẫn chuyển khoản và đối soát thủ công; frontend mới dùng endpoint `/sepay/qr`. Không dùng mã `HD...` cũ để thử webhook tự động.
