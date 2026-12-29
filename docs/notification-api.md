# Notification API

Đường dẫn gốc: `/api/notifications`. Tất cả yêu cầu cần Bearer token.

## Quyền và các endpoint

| Phương thức | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| POST | `/` | ADMIN, MANAGER | Gửi ngay thông báo, lưu danh sách người nhận |
| GET | `/` | ADMIN, MANAGER | Xem/lọc toàn bộ thông báo đã gửi |
| GET | `/targets` | ADMIN, MANAGER | Lấy UUID căn hộ, số căn hộ, block và tầng để chọn phạm vi |
| GET | `/me` | RESIDENT | Xem thông báo đã gửi cho chính mình |
| GET | `/{id}` | ADMIN, MANAGER, người nhận RESIDENT | Xem chi tiết |
| PUT | `/{id}` | ADMIN | Sửa nội dung, mức ưu tiên hoặc phạm vi nhận |
| DELETE | `/{id}` | ADMIN | Xóa thông báo và các bản ghi người nhận |

TECHNICIAN và ACCOUNTANT không có quyền gửi/xem module này.
Người gửi và thời gian gửi do server lấy từ tài khoản đăng nhập và đồng hồ nghiệp vụ,
không nhận senderId hoặc sendTime từ client.

## Phạm vi gửi

| targetType | targetValue | targetBlock |
|---|---|---|
| ALL | Bỏ qua/null | Bỏ qua/null |
| BLOCK | Tên block, tối đa 10 ký tự | Bỏ qua/null |
| FLOOR | Số tầng dạng chuỗi | Tùy chọn; bỏ trống để gửi cùng số tầng ở mọi block |
| APARTMENT | UUID căn hộ, không phải số căn hộ | Bỏ qua/null |

Block được so khớp không phân biệt hoa thường. Tầng được chuẩn hóa về số nguyên;
tầng trệt 0 và tầng âm hợp lệ nếu có căn hộ tại tầng đó.
Không dùng targetBlock cho các phạm vi ngoài FLOOR để tránh hiểu nhầm phạm vi gửi.
Phạm vi không có căn hộ hoặc không có tài khoản cư dân hợp lệ trả HTTP 400 và không tạo thông báo.

Gửi toàn tòa nhà, `POST /api/notifications`:

```json
{
  "title": "Lịch kiểm tra hệ thống báo cháy",
  "content": "BQL thông báo lịch kiểm tra hệ thống báo cháy vào sáng mai.",
  "targetType": "ALL",
  "priority": "HIGH"
}
```

Theo block:

```json
{
  "title": "Bảo trì thang máy block A",
  "content": "Thang máy số 1 tạm ngừng hoạt động để bảo trì.",
  "targetType": "BLOCK",
  "targetValue": "A",
  "priority": "HIGH"
}
```

Theo tầng trong một block:

```json
{
  "title": "Kiểm tra đường ống tầng 5 block A",
  "content": "Nhờ cư dân phối hợp với nhân viên kỹ thuật.",
  "targetType": "FLOOR",
  "targetValue": "5",
  "targetBlock": "A",
  "priority": "NORMAL"
}
```

Theo căn hộ:

```json
{
  "title": "Thông báo riêng cho căn hộ",
  "content": "Vui lòng liên hệ BQL để xác nhận lịch hẹn.",
  "targetType": "APARTMENT",
  "targetValue": "<UUID căn hộ lấy từ GET /api/notifications/targets>",
  "priority": "NORMAL"
}
```

Thay phần `<...>` bằng UUID thực tế khi gửi yêu cầu.
Tiêu đề bắt buộc, tối đa 200 ký tự; nội dung bắt buộc, tối đa 10000 ký tự.
priority có thể bỏ qua/null để dùng NORMAL. Các giá trị hợp lệ là NORMAL, HIGH, URGENT.

Kết quả gửi nằm trong ApiResult:

```json
{
  "status": true,
  "data": {
    "id": "<UUID thông báo>",
    "sendTime": "2026-12-24T11:00:00",
    "recipientCount": 12
  }
}
```

## Xác định người nhận

- Tại thời điểm gửi, lấy tài khoản RESIDENT là chủ hộ hoặc được BQL liên kết với hồ sơ Resident trong phạm vi đã chọn.
- Người thuê/thành viên cần được BQL liên kết tài khoản qua `PUT /api/residents/{id}/account`.
- Một tài khoản chỉ nhận một bản cho mỗi thông báo, dù có nhiều hồ sơ hoặc nhiều căn hộ trong phạm vi.
- Hồ sơ chưa liên kết tài khoản không được suy đoán người nhận qua tên, email hay số điện thoại.
- Thông báo và danh sách người nhận được ghi trong cùng giao dịch với snapshot dữ liệu nhất quán.
- Nếu việc lưu danh sách người nhận lỗi, toàn bộ giao dịch gửi được rollback.

Danh sách người nhận được lưu riêng trong notification_recipients và không tính lại khi đọc.
Cư dân chuyển chỗ ở vẫn xem được thông báo đã gửi cho mình; người mới chuyển vào không thấy thông báo riêng cũ.
Người mới chỉ nhận các thông báo gửi sau khi quyền cư trú đã được cập nhật, hoặc khi ADMIN chủ động đổi phạm vi của thông báo để gửi tới nhóm mới.
Các thông báo cũ không có danh sách người nhận không được tự gán cho cư dân hiện tại.

## Hiển thị trên frontend và kiểm tra PostgreSQL

- Trang thông báo và bảng tin cư dân tải lại mỗi 15 giây khi đang mở, đồng thời tải lại khi quay về tab. Trang danh sách có nút **Làm mới**.
- Tài khoản chưa liên kết căn hộ sẽ được hướng dẫn liên hệ BQL khi hộp thư rỗng; không suy đoán hoặc tự cấp quyền đọc thông báo dựa trên tên/email.
- `search` và `findDeliveredTo` dùng Criteria, bỏ các bộ lọc không được truyền để tránh lỗi PostgreSQL `could not determine data type of parameter` với ngày null. Việc đọc vẫn dựa trên `notification_recipients`; không thay bằng truy vấn toàn bộ thông báo.
- Kiểm thử `NotificationPostgresQueryTest` chạy trong schema ngẫu nhiên riêng, kiểm tra bộ lọc ngày rỗng/một phía/hai phía, thứ tự ưu tiên và cách ly người nhận. Bật bằng `RUN_NOTIFICATION_POSTGRES_TESTS=true`, đồng thời đặt `NOTIFICATION_TEST_JDBC_URL`, `NOTIFICATION_TEST_JDBC_USERNAME`, `NOTIFICATION_TEST_JDBC_PASSWORD` cho PostgreSQL kiểm thử.

## Chỉnh sửa và xóa

`PUT /api/notifications/{id}` dùng cùng JSON với API tạo: `title`, `content`, `targetType`, `targetValue`, `targetBlock`, `priority`. Chỉ ADMIN có quyền gọi; MANAGER vẫn được gửi và xem nhưng không được sửa/xóa.

- Chỉ sửa nội dung hoặc mức ưu tiên sẽ giữ nguyên danh sách người nhận đã lưu, kể cả khi cư dân đã chuyển căn hộ.
- Nếu đổi phạm vi, server kiểm tra căn hộ và tài khoản cư dân hợp lệ trong phạm vi mới trước khi thay thế danh sách người nhận. Người ngoài phạm vi mới sẽ không còn thấy thông báo này. Việc sửa và thay người nhận nằm trong cùng giao dịch; lỗi sẽ rollback toàn bộ.
- Người gửi và thời gian gửi gốc không đổi khi sửa.
- `DELETE /api/notifications/{id}` không có body. Server xóa các bản ghi người nhận trước, sau đó xóa thông báo trong cùng giao dịch. Cư dân đã nhận sẽ không còn thấy thông báo đã xóa.
- Sửa/xóa dùng khóa ghi trên thông báo để tránh hai thao tác quản trị cùng thay đổi một bản ghi.

Giao diện ADMIN có nút **Chỉnh sửa** và **Xóa** tại danh sách lẫn trang chi tiết. Xóa yêu cầu xác nhận; nếu API lỗi, hộp xác nhận vẫn mở để thử lại. Hộp thư rỗng không hiển thị dòng giải thích căn hộ đang liên kết.

Kiểm thử PostgreSQL ở trên cũng chạy chỉnh sửa nội dung, thay phạm vi và xóa qua service với repository thật trong schema riêng, xác minh xóa sạch khóa ngoại và không ảnh hưởng thông báo khác.

## Danh sách và mức ưu tiên

```http
GET /api/notifications/me?priority=URGENT&fromDate=2026-12-01&toDate=2026-12-31
```

Inbox không nhận ID người nhận hay căn hộ từ client; luôn dùng tài khoản đang đăng nhập.
Cư dân chỉ được xem chi tiết ID có trong danh sách đã nhận, biết UUID không tạo thêm quyền truy cập.

BQL có thể lọc thêm targetType:

```http
GET /api/notifications?targetType=BLOCK&priority=HIGH
```

Các tham số lọc là tùy chọn và kết hợp bằng AND.
Khoảng ngày áp dụng cho sendTime và bao gồm cả ngày đầu/cuối.
Danh sách sắp theo URGENT → HIGH → NORMAL; trong cùng mức ưu tiên, thông báo mới nhất đứng trước.
Thời gian gửi do server ghi theo Asia/Ho_Chi_Minh.

## Schema

Entity Notification bổ sung cột nullable `target_block`.
Entity NotificationRecipient tạo bảng notification_recipients với khóa ngoại notification_id, resident_id
và ràng buộc duy nhất cho cặp (notification_id, resident_id).
Cấu hình `spring.jpa.hibernate.ddl-auto=update` hiện tại sẽ bổ sung khi khởi động ứng dụng.
Nếu dùng migration riêng, cần tạo cột/bảng và các khóa ngoại tương ứng trước khi chạy phiên bản mới.
