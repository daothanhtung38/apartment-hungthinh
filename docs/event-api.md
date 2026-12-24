# Event API

Đường dẫn gốc: `/api/events`. Tất cả yêu cầu cần Bearer token.

## Phân quyền

- ADMIN, MANAGER: tạo/sửa/xóa, xem toàn bộ lịch công khai và nội bộ.
- RESIDENT, TECHNICIAN, ACCOUNTANT: chỉ xem các sự kiện `isPublic=true`.
- Công khai ở đây là công khai cho tài khoản đã đăng nhập; không cho truy cập ẩn danh.
- Tài khoản không thuộc BQL gửi bộ lọc `isPublic=false` hoặc truy cập ID lịch nội bộ nhận HTTP 403.
- Quyền được kiểm tra cả tại controller và service theo tài khoản đăng nhập hiện tại.

## Các endpoint

| Phương thức | Đường dẫn | Chức năng |
|---|---|---|
| POST | `/` | BQL tạo sự kiện |
| GET | `/` | Danh sách và bộ lọc |
| GET | `/{id}` | Chi tiết theo quyền được xem |
| PUT | `/{id}` | BQL thay thế thông tin sự kiện |
| DELETE | `/{id}` | BQL xóa sự kiện |

## Tạo và cập nhật

`POST /api/events`:

```json
{
  "title": "Họp cư dân tháng 12",
  "description": "Trao đổi công tác vận hành và tiếp nhận kiến nghị cư dân.",
  "startTime": "2026-12-28T18:30:00",
  "endTime": "2026-12-28T20:00:00",
  "location": "Hội trường tầng 1",
  "eventType": "Họp cư dân",
  "isPublic": true
}
```

- `title` bắt buộc, tối đa 200 ký tự.
- `startTime` bắt buộc.
- `endTime` tùy chọn; nếu có phải bằng hoặc sau startTime.
- `description` tối đa 10000 ký tự; `location` tối đa 200; `eventType` tối đa 50.
- Loại sự kiện là chuỗi tự do, ví dụ Họp cư dân, Cắt điện, Cắt nước, Bảo trì, Sự kiện cộng đồng.
- `isPublic` mặc định true khi tạo nếu bỏ qua/null.
- Có thể nhập lịch quá khứ để quản lý hoặc sửa dữ liệu lịch sử.
- Người tạo được lấy từ tài khoản đăng nhập; client không được đặt người tạo hay các trường audit.

`PUT /api/events/{id}` nhận cùng các trường trên, nhưng bắt buộc gửi rõ `isPublic`.
Thiếu quyền công khai bị từ chối để tránh vô tình công khai lịch nội bộ.
PUT thay thế các trường có thể sửa: bỏ qua/null một trường tùy chọn sẽ xóa giá trị cũ.
Người tạo, ID, thời gian tạo vẫn được giữ nguyên khi BQL khác chỉnh sửa.

`isPublic=false` dành cho lịch nội bộ ADMIN/MANAGER, ví dụ họp điều hành.
`isPublic=true` dành cho lịch cư dân được phép xem, ví dụ cắt điện/nước, họp cư dân, bảo trì, sinh hoạt cộng đồng.

Thời gian sự kiện là LocalDateTime theo giờ địa phương Việt Nam, dạng `yyyy-MM-dd'T'HH:mm:ss`.
Client gửi giờ địa phương không kèm hậu tố múi giờ; chuyển đổi từ múi giờ khác trước khi gọi API nếu cần.

## Lọc lịch

```http
GET /api/events?fromTime=2026-12-01T00:00:00&toTime=2026-12-31T23:59:59.999999&isPublic=true
```

Các tham số tùy chọn:

| Tham số | Ý nghĩa |
|---|---|
| fromTime | Đầu khoảng thời gian muốn xem |
| toTime | Cuối khoảng thời gian muốn xem |
| isPublic | true: công khai, false: nội bộ; BQL bỏ qua để xem cả hai |
| eventType | Khớp loại chính xác, không phân biệt hoa thường, bỏ khoảng trắng hai đầu |

Danh sách được sắp theo startTime tăng dần, sau đó ID.
Ngoài ADMIN/MANAGER, hệ thống luôn áp dụng isPublic=true ngay cả khi không truyền bộ lọc.
Các bộ lọc kết hợp bằng AND. Không có kết quả trả danh sách rỗng.

### Quy tắc giao khoảng thời gian

Khoảng lọc và khoảng sự kiện đều bao gồm hai đầu.

```text
eventStart = startTime
eventEnd   = endTime nếu có, nếu không dùng startTime

Giao nhau khi:
    eventEnd >= fromTime   (nếu truyền fromTime)
    eventStart <= toTime   (nếu truyền toTime)
```

- Sự kiện bắt đầu trước fromTime nhưng kết thúc trong/sau khoảng lọc vẫn xuất hiện.
- Sự kiện bao trùm toàn bộ khoảng lọc vẫn xuất hiện.
- Kết thúc đúng fromTime hoặc bắt đầu đúng toTime vẫn được tính.
- Thiếu endTime là một mốc tại startTime, không được xem là kéo dài vô thời hạn.
- Chỉ truyền fromTime/toTime được hiểu là khoảng mở về phía còn lại.
- fromTime bằng toTime xem các sự kiện giao với đúng thời điểm đó.
- fromTime sau toTime trả HTTP 400.

## Kết quả và lỗi

API trả envelope ApiResult theo cấu trúc chung của dự án.
Tạo thành công trả UUID; sửa/xóa thành công trả status=true và thông điệp.
Response chi tiết chứa lịch, isPublic, người tạo (ID/username) và thời gian audit; không chứa mật khẩu.
Sai JSON, sai định dạng ngày/UUID/boolean, thiếu dữ liệu bắt buộc hoặc khoảng thời gian không hợp lệ trả HTTP 400.
