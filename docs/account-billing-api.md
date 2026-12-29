# Auth, quyền căn hộ, hóa đơn và quản trị

## Khởi chạy và nâng cấp

Trước lần khởi chạy đầu tiên, cấu hình biến môi trường trong terminal/IDE chạy ứng dụng:

```powershell
$env:JWT_SECRET = '<khóa bí mật ngẫu nhiên riêng, tối thiểu 32 byte UTF-8>'
$env:BOOTSTRAP_ADMIN_USERNAME = 'admin'
$env:BOOTSTRAP_ADMIN_PASSWORD = '<mật khẩu riêng, ít nhất 8 ký tự>'
```

Không dùng nguyên chuỗi mẫu; không commit mật khẩu/khóa vào Git. Mật khẩu tối đa 72 byte UTF-8 do dùng BCrypt.
JWT_SECRET thay thế khóa mẫu cũ, bắt buộc có khi chạy ứng dụng. Các test riêng lẻ sử dụng khóa test riêng.

Seeder mặc định bật. Nếu chưa có ADMIN, nó tạo tài khoản với mật khẩu đã băm.
Nếu đã có ADMIN thì không thay đổi mật khẩu hay tạo thêm. Nếu username đã thuộc tài khoản khác,
seeder dừng và yêu cầu xử lý cấu hình; không tự nâng quyền. Thiếu mật khẩu khi cần tạo ADMIN sẽ báo lỗi cấu hình.
Có thể tắt bằng `BOOTSTRAP_ADMIN_ENABLED=false` khi tự quản lý tài khoản khởi tạo.

Với database đã có dữ liệu, rà soát và triển khai [SQL nâng cấp](sql/account-billing-upgrade.sql)
trước khi chạy phiên bản mới. Script không được ứng dụng tự chạy. Các bản ghi trùng phải được đối soát,
không tự xóa lịch sử tài chính để vượt constraint. `ddl-auto=update` hiện tại vẫn tạo bảng mới khi khởi động;
schema thực tế và dữ liệu cũ cần được kiểm tra riêng trước khi triển khai production.

Token cũ thiếu thông tin phiên sẽ hết hiệu lực sau nâng cấp; người dùng cần đăng nhập lại.

## Auth

| API | Quyền | Nội dung |
|---|---|---|
| POST `/api/auth/login` | Công khai | username, password; trả accessToken/refreshToken |
| POST `/api/auth/register` | Công khai | JSON username/password; luôn tạo RESIDENT |
| POST `/api/auth/refresh-token` | Công khai, cần refresh token hợp lệ | Xoay vòng refresh token |
| POST `/api/auth/logout` | Đã đăng nhập | Thu hồi phiên của Bearer token hiện tại |
| GET `/api/auth/me` | Đã đăng nhập | ID, username, role và các căn hộ của chính mình |
| POST `/api/auth/change-password` | Đã đăng nhập | Đổi mật khẩu, thu hồi mọi phiên |
| POST `/api/auth/users/{userId}/password-reset-token` | ADMIN | Cấp mã reset dùng một lần, hạn 15 phút |
| POST `/api/auth/reset-password` | Công khai, cần mã reset hợp lệ | Đặt mật khẩu mới, thu hồi mọi phiên |

Refresh:

```json
{"refreshToken":"<refreshToken nhận từ login hoặc refresh trước>"}
```

Sau mỗi lần refresh, lưu lại cả hai token mới và không gửi các yêu cầu refresh song song.
Refresh token cũ không dùng lại được; không chấp nhận access token ở endpoint refresh.
Thời hạn refresh token được cấu hình là 24 giờ (`86400000` milliseconds).
Refresh token không dùng làm Bearer token gọi API nghiệp vụ. Database chỉ lưu hash refresh token.
Logout thu hồi cả access/refresh của phiên hiện tại; các thiết bị đăng nhập khác vẫn hoạt động.
Đổi/reset mật khẩu thu hồi tất cả phiên. Đổi username/role làm token cũ hết hiệu lực qua tokenVersion.
`expiresIn` giữ tương thích hợp đồng cũ: **thời điểm hết hạn Unix milliseconds**, không phải số giây còn lại.

Đổi mật khẩu:

```json
{"currentPassword":"<mật khẩu hiện tại>","newPassword":"<mật khẩu mới>"}
```

Khôi phục mật khẩu theo phương án ADMIN cấp mã đã thống nhất:

1. ADMIN xác minh chủ tài khoản qua kênh quản lý, gọi endpoint cấp mã reset.
2. Response chỉ hiển thị mã thô một lần cùng expiresAt. Database lưu hash, người cấp và tài khoản đích.
3. ADMIN chuyển mã riêng cho chủ tài khoản; không đăng lên thông báo công khai hoặc nhật ký ứng dụng.
4. Chủ tài khoản gọi endpoint reset:

```json
{"token":"<mã reset ADMIN cấp>","newPassword":"<mật khẩu mới>"}
```

Cấp mã mới làm mã cũ hết hiệu lực; mã đã dùng hoặc hết hạn đều bị từ chối.
Đây là quy trình cấp mã bởi ADMIN; chưa có luồng gửi email/SMTP tự phục vụ.

## Quyền căn hộ và IDOR

Một RESIDENT có quyền đối với căn hộ khi là Apartment.owner hoặc có Resident.user liên kết rõ ràng
với tài khoản đó trong căn hộ. Không suy đoán liên kết từ tên, điện thoại, email.

- Áp dụng ở service cho xem căn hộ, cư dân, hóa đơn, thanh toán và VietQR.
- API danh sách tự giới hạn ở database về căn hộ được phép; tổng số dòng phân trang cũng nằm trong phạm vi đó.
- Truyền ID/số căn hộ khác hoặc mã hóa đơn/thanh toán của căn hộ khác trả 403.
- ADMIN/MANAGER quản lý cư dân/căn hộ. ADMIN/ACCOUNTANT tạo/sửa/hủy hóa đơn và xác nhận khoản thu.
- MANAGER có thể đọc hóa đơn qua API `/api/invoices` và báo cáo, không tự xác nhận thu tiền.
- API User dành ADMIN/MANAGER đọc, chỉ ADMIN sửa/xóa/tạo tài khoản qua controller User.
- Các URL cũ `/api/admin/...` được giữ cho quản trị; quyền controller và service vẫn được kiểm tra.

## Danh sách có phân trang

| API | Bộ lọc |
|---|---|
| GET `/api/users` (alias `/api/admin/users`) | q (username), role |
| GET `/api/apartments` (alias `/api/admin/apartment`) | q (số căn hộ), block, floor, status |
| GET `/api/residents` (alias `/api/admin/residents`) | q (họ tên/điện thoại/email), apartmentId |
| GET `/api/invoices` | q (mã hóa đơn/số căn hộ), status, month, year, apartmentId |

Ví dụ: `/api/invoices?page=0&size=20&sort=dueDate,asc&status=OVERDUE&year=2026`.
page bắt đầu từ 0, size mặc định 20 và tối đa 100. Chỉ nhận các trường sort cho phép.
Nếu không truyền sort, dùng lastModifiedTime giảm dần; luôn thêm id để ổn định thứ tự khi trùng giá trị.
q được tìm theo chuỗi con không phân biệt hoa/thường; %, _ được xem là ký tự thường.

Các API danh sách phân trang trả `ApiResult.data` theo cấu trúc:

```json
{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0,"first":true,"last":true}
```

**Thay đổi hợp đồng response** của các URL quản trị danh sách User/Apartment/Resident cũ:
frontend cần đọc `data.content` thay vì trực tiếp `data`.
Các endpoint hóa đơn cũ theo căn hộ/filter vẫn giữ mảng và giới hạn 100 dòng;
dùng `/api/invoices` để đọc đầy đủ qua các trang. Endpoint cư dân cũ theo căn hộ giữ response mảng.

Chi tiết: GET `/api/users/{id}`, `/api/apartments/{id}`, `/api/residents/{id}`, `/api/invoices/{id}`.
Các response dùng DTO, không trả password hoặc hash mật khẩu.

## Chuyển nhượng căn hộ

PATCH `/api/apartments/{apartmentId}/owner`, ADMIN/MANAGER:

```json
{"newOwnerId":"<UUID tài khoản RESIDENT mới>"}
```

Khóa căn hộ, thay owner và ghi apartment_ownership_history (chủ cũ, chủ mới, người thực hiện, thời gian).
Gỡ mọi Resident.user của chủ cũ tại riêng căn hộ này để tránh giữ quyền qua liên kết cư trú cũ;
hồ sơ OWNER cũ thành FORMER_OWNER. Giữ các thông tin hồ sơ và các cư dân khác.
Hồ sơ đã liên kết chủ mới được đổi quan hệ thành OWNER; không tạo hồ sơ cá nhân giả nếu chưa có.
Nếu chủ cũ thực tế vẫn cư trú, BQL rà soát lại hồ sơ/quan hệ và liên kết lại qua API quản lý cư dân.
Hóa đơn và các khoản thu lịch sử vẫn thuộc căn hộ đó; API hiện giới hạn theo quyền căn hộ hiện tại.

## Hóa đơn và thu tiền nhiều đợt

- GET `/api/invoices/{id}` trả invoice, status dạng enum, paidAmount, outstandingAmount, payments.
- PATCH `/api/invoices/{id}/cancel` (alias `/api/admin-accountant/invoices/{id}/cancel`) chuyển CANCELLED.
- Chỉ hủy hóa đơn chưa có khoản thu và chưa PAID. Hủy lặp lại không gây tác dụng phụ.
- Chỉ sửa phí/hạn thanh toán khi chưa có khoản thu, chưa PAID/CANCELLED. Không gán PAID tùy ý qua PUT.
- PUT `/api/admin-accountant/invoices/{id}` đã sửa tên PathVariable; hỗ trợ dueDate.
- Một căn hộ chỉ có một hóa đơn cho cùng tháng/năm, kể cả hóa đơn đã hủy.
- Tác vụ 00:05 hằng ngày, giờ Việt Nam, chuyển PENDING có dueDate < ngày hiện tại và còn nợ sang OVERDUE.
  Có thể cấu hình `INVOICE_OVERDUE_CRON`; ngày đến hạn vẫn được thanh toán trong ngày.

ADMIN/ACCOUNTANT ghi nhận tiền **đã thực thu** bằng POST `/api/invoices/{invoiceNumber}/payments`.
URL cũ `/api/admin-accountant-resident/invoices/{invoiceNumber}/payment` vẫn dùng nhưng chỉ cho ADMIN/ACCOUNTANT.

Đọc lịch sử theo căn hộ bằng GET `/api/admin-accountant-resident/payments/apartment/{apartmentNumber}`.
Endpoint đọc này không nhận POST; gửi sai phương thức trả 405 kèm header Allow.

```json
{"amount":400000,"paymentMethod":"BANK_TRANSFER","transactionId":"<mã giao dịch thực>","notes":"Đợt 1"}
```

paymentMethod: CASH, BANK_TRANSFER, QR_CODE, E_WALLET. Các phương thức ngoài CASH cần transactionId.
Mã giao dịch không được trùng trên toàn hệ thống. Khoản thu lưu invoice, paymentCode, ngày nhận tiền theo server,
người xác nhận receivedBy. Không nhận thông báo chuyển tiền do cư dân tự gửi như bằng chứng đã thu.

Tiền còn nợ = totalAmount − SUM(payments.amount). Từng đợt phải dương và không vượt số dư.
Trả đủ tự thành PAID; trả thiếu giữ PENDING hoặc OVERDUE theo hạn. Khóa cùng bản ghi Invoice khi ghi thu/sửa/hủy
để các yêu cầu đồng thời không cùng tiêu số dư cũ. Các unique constraint bảo vệ mã giao dịch và kỳ hóa đơn.
Tạo hóa đơn 0 đồng cho phép các phí bằng 0 và tự coi PAID.

## VietQR

Mặc định tắt. Cấu hình thông tin tài khoản thật:

```properties
VIETQR_ENABLED=true
VIETQR_BANK_BIN=<BIN 6 chữ số>
VIETQR_ACCOUNT_NUMBER=<số tài khoản>
VIETQR_ACCOUNT_NAME=<tên người thụ hưởng>
```

GET `/api/invoices/{invoiceNumber}/vietqr?amount=400000` trả thông tin tài khoản, số tiền, nội dung và qrImageUrl.
Bỏ amount để dùng số dư. Chỉ nhận số VND nguyên dương không vượt dư nợ; kiểm tra quyền căn hộ trước khi trả QR.
Dùng [VietQR Quick Link dạng SVG](https://www.vietqr.io/qr-dong), không gọi API generate cũ.
Khi frontend tải qrImageUrl, ngân hàng/tài khoản/số tiền/nội dung trong URL được gửi đến dịch vụ ảnh VietQR.
QR chứa mã đối soát ổn định dựa trên UUID hóa đơn. Tạo hoặc quét QR không đổi trạng thái thanh toán.
QR đã cấp có thể chứa số dư cũ sau một khoản thu mới; luôn lấy QR mới và đối soát số tiền thực nhận.

Đã bổ sung luồng QR + webhook SePay để xác nhận thu tự động, độc lập với endpoint VietQR cũ ở trên.
Xem [cấu hình và kiểm thử SePay](sepay-payment.md). SePay mặc định tắt cho đến khi có tài khoản ngân hàng liên kết và khóa webhook.

## Kiểm thử và giới hạn xác minh

Các test gồm refresh/logout/reset, quyền service và HTTP, IDOR qua URL cũ/mới, cộng dồn tiền,
chặn hủy/sửa sau thu, cập nhật quá hạn, chuyển chủ, phân trang và kiểm tra HQL/Criteria bằng Hibernate.
Repository được mock trong kiểm thử nghiệp vụ/HTTP; kiểm tra model/query không kết nối database.
Phần SePay có kiểm thử PostgreSQL trong schema riêng cho gửi trùng/đồng thời và rollback, cùng kiểm thử giao diện trả nhiều đợt.
Chưa thử chuyển tiền thật; cần hoàn tất cấu hình và kiểm tra Test mode theo tài liệu SePay.
