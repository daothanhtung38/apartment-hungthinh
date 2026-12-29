# Phản ánh / kiến nghị cư dân

Đường dẫn gốc: `/api/feedbacks`. Gửi Bearer token của tài khoản đăng nhập.

## Phân quyền

| Vai trò | Quyền |
|---|---|
| RESIDENT | Gửi cho căn hộ đang cư trú, xem phản ánh mình gửi, xác nhận đóng phản ánh đã xử lý của mình |
| ADMIN, MANAGER | Xem toàn bộ, phân công, xử lý, trả lời và đóng phản ánh |
| TECHNICIAN, ACCOUNTANT | Chỉ xem, trả lời và xử lý phản ánh được giao cho chính mình |

Người gửi được lấy từ tài khoản đăng nhập, không nhận residentId từ JSON tạo mới.
Cùng căn hộ không đồng nghĩa được xem phản ánh của nhau. Lịch sử do người gửi tạo vẫn được xem khi chuyển chỗ ở.

## Xác minh căn hộ

Tài khoản có quyền gửi cho căn hộ nếu là `Apartment.owner` hoặc có một hồ sơ `Resident`
được BQL liên kết với tài khoản và căn hộ đó. Không suy đoán quyền theo tên, email hoặc số điện thoại.

BQL liên kết tài khoản với hồ sơ cư dân hiện có bằng:

```http
PUT /api/residents/{residentId}/account
```

```json
{
  "userId": "<UUID tài khoản có vai trò RESIDENT>"
}
```

`userId: null` hoặc body `{}` bỏ liên kết tài khoản. Đây là PUT thay thế liên kết hiện tại.
Không thay đổi người đứng tên `Apartment.owner`. Bỏ liên kết hồ sơ không thu hồi quyền chủ hộ;
khi chuyển chủ hộ cần cập nhật chủ hộ qua nghiệp vụ quản lý căn hộ.

API này chỉ cho ADMIN/MANAGER thao tác. Các API tạo/sửa hồ sơ cư dân hiện có không tự thay đổi liên kết.
`ResidentGetResponse.userId` cho biết tài khoản đang liên kết.

## Danh mục và gửi phản ánh

`GET /api/feedbacks/categories` trả các mã và nhãn:

| Mã | Nhãn |
|---|---|
| MAINTENANCE | Bảo trì |
| COMPLAINT | Khiếu nại |
| SUGGESTION | Đề xuất |
| EMERGENCY | Khẩn cấp |
| OTHER | Khác |

`POST /api/feedbacks` bằng tài khoản RESIDENT:

```json
{
  "apartmentNumber": "A101",
  "title": "Rò rỉ nước tại hành lang",
  "content": "Khu vực trước căn hộ bị rò rỉ nước, nhờ BQL kiểm tra.",
  "category": "MAINTENANCE"
}
```

Phản ánh mới có trạng thái PENDING, chưa phân công và chưa có câu trả lời.
Tiêu đề tối đa 200 ký tự; nội dung và câu trả lời tối đa 5000 ký tự.

## Xem và lọc

- `GET /api/feedbacks/{id}`: xem chi tiết theo phạm vi được phép.
- `GET /api/feedbacks`: danh sách, mới nhất trước.
- Bộ lọc tùy chọn: `apartmentNumber`, `category`, `status`, `residentId`, `assignedToId`, `fromDate`, `toDate`.
- Khoảng ngày lọc theo ngày tạo, bao gồm cả ngày đầu và ngày cuối, định dạng `yyyy-MM-dd`.
- Cư dân luôn bị giới hạn `residentId` theo chính mình; lọc người gửi khác trả 403.
- Nhân sự luôn bị giới hạn `assignedToId` theo chính mình; lọc người xử lý khác trả 403.
- Các bộ lọc còn lại kết hợp bằng AND, không mở rộng phạm vi truy cập.
- Phản ánh PENDING chưa phân công vẫn hiển thị cho người gửi và BQL. Truy vấn Criteria chỉ thêm bộ lọc được truyền, tránh lỗi PostgreSQL không xác định được kiểu của tham số ngày null.

## Hiển thị và kiểm tra

- Sau khi gửi thành công, giao diện quay về danh sách phản ánh không có bộ lọc hoặc phân trang cũ, để phản ánh mới không bị ẩn bởi trạng thái/danh mục/khoảng ngày/tìm kiếm trước đó.
- Danh sách có nút **Làm mới**; danh sách, chi tiết và thẻ phản ánh tại trang chủ cư dân tự tải lại mỗi 15 giây khi đang mở và khi quay về tab.
- Nếu gửi lỗi, biểu mẫu giữ nguyên nội dung và hiển thị lỗi để người dùng thử lại.
- `FeedbackPostgresQueryTest` tạo schema ngẫu nhiên riêng rồi dọn sạch sau khi chạy. Kiểm thử gửi qua service, truy vấn repository thật với bộ lọc ngày rỗng/một phía/hai phía, phản ánh chưa phân công, thứ tự mới nhất và quyền riêng của cư dân/nhân sự/BQL.
- Bật kiểm thử bằng `RUN_FEEDBACK_POSTGRES_TESTS=true`, cấu hình `FEEDBACK_TEST_JDBC_URL`, `FEEDBACK_TEST_JDBC_USERNAME`, `FEEDBACK_TEST_JDBC_PASSWORD` cho PostgreSQL kiểm thử. Không tạo hoặc thay đổi phản ánh trong schema dữ liệu vận hành.

## Phân công và trả lời

`GET /api/feedbacks/assignees` cho BQL danh sách nhân sự có thể phân công.
Không cho phân công tài khoản RESIDENT.

`PATCH /api/feedbacks/{id}/assignment`:

```json
{
  "assignedToId": "<UUID nhân sự xử lý>"
}
```

Chỉ phân công/đổi người xử lý khi PENDING hoặc IN_PROGRESS. Việc phân công không tự đổi trạng thái.

`PATCH /api/feedbacks/{id}/response`:

```json
{
  "response": "BQL đã tiếp nhận và sẽ kiểm tra trong hôm nay."
}
```

Trường response lưu câu trả lời hiện tại, không phải chuỗi hội thoại. API này thay thế câu trả lời cũ.
Cho phép BQL hoặc nhân sự được giao cập nhật trước khi CLOSED; cư dân không được sửa câu trả lời.

## Trạng thái

Luồng thông thường:

```text
PENDING → IN_PROGRESS → RESOLVED → CLOSED
```

`PATCH /api/feedbacks/{id}/status`:

```json
{
  "status": "RESOLVED",
  "response": "Đã sửa đường ống và vệ sinh khu vực hành lang."
}
```

- IN_PROGRESS và RESOLVED cần có nhân sự xử lý hợp lệ.
- RESOLVED cần có câu trả lời; có thể gửi kèm trong PATCH hoặc dùng câu trả lời đã ghi nhận trước đó.
- Người gửi hoặc BQL đóng phản ánh RESOLVED bằng `{"status":"CLOSED"}`.
- Cư dân không được gửi kèm response khi đóng.
- BQL có thể đóng trực tiếp PENDING khi từ chối/trùng lặp nhưng bắt buộc có câu trả lời giải thích.
- Nhân sự được giao không tự đóng phản ánh; không quay lại trạng thái trước hoặc mở lại CLOSED.
- Không có API xóa phản ánh. CLOSED giữ nguyên nội dung và câu trả lời để lưu lịch sử.

## Dữ liệu bổ sung

Entity Resident bổ sung liên kết nullable `user_id` tới User. Cấu hình hiện tại
`spring.jpa.hibernate.ddl-auto=update` sẽ bổ sung cột khi khởi động ứng dụng.
Nếu dùng migration riêng, thực hiện tương đương:

```sql
ALTER TABLE residents
    ADD COLUMN IF NOT EXISTS user_id uuid REFERENCES users(id);
```

Liên kết cho người thuê/thành viên phải được BQL xác minh và nhập rõ; không tự liên kết dữ liệu cũ theo email.
Entity Feedback vẫn giữ category dạng varchar; API mới lưu mã danh mục nêu trên.
