# Maintenance API

Đường dẫn gốc: `/api/maintenances`. Các yêu cầu cần Bearer token.

## Phân quyền

- `ADMIN`, `MANAGER`: lập lịch, sửa lịch, phân công, cập nhật trạng thái và chi phí, xem toàn bộ công việc.
- `TECHNICIAN`: chỉ xem và bắt đầu/hoàn thành công việc được giao cho mình.
- Kỹ thuật viên không được tự phân công, hủy công việc hoặc sửa chi phí sau khi hoàn thành.

## Các endpoint

| Phương thức | Đường dẫn | Chức năng |
|---|---|---|
| POST | `/` | Tạo lịch ở trạng thái SCHEDULED |
| GET | `/` | Danh sách và bộ lọc |
| GET | `/{id}` | Chi tiết công việc |
| PUT | `/{id}` | Thay thế thông tin lịch SCHEDULED |
| PATCH | `/{id}/assignment` | Phân công/đổi kỹ thuật viên của công việc chưa đóng |
| PATCH | `/{id}/status` | Cập nhật tiến độ |
| PATCH | `/{id}/cost` | Cập nhật chi phí công việc IN_PROGRESS hoặc COMPLETED |
| GET | `/technicians` | Danh sách ID và username của tài khoản TECHNICIAN |

Danh sách hỗ trợ các tham số tùy chọn: `deviceId`, `technicianId`, `status`, `fromDate`, `toDate`.
Khoảng ngày lọc theo `scheduledDate`, bao gồm hai đầu. Ngày có định dạng `yyyy-MM-dd`.
Với kỹ thuật viên, hệ thống luôn giới hạn `technicianId` theo tài khoản đăng nhập;
yêu cầu lọc sang kỹ thuật viên khác trả HTTP 403.

## Lập lịch và phân công

`POST /api/maintenances`:

```json
{
  "deviceId": "<UUID thiết bị>",
  "description": "Kiểm tra thang máy định kỳ",
  "scheduledDate": "2026-12-24",
  "technicianId": "<UUID tài khoản TECHNICIAN>",
  "maintenanceType": "Định kỳ",
  "notes": "Kiểm tra hệ thống phanh"
}
```

Chọn ngày hôm nay hoặc tương lai. Không lập lịch cho thiết bị INACTIVE.
Có thể bỏ `technicianId` khi tạo, nhưng phải phân công trước khi bắt đầu.
Các UUID trong ví dụ phải được thay bằng ID thật; ngày lập lịch phải phù hợp ngày gửi yêu cầu.

`PUT /{id}` nhận các trường tương tự, ngoại trừ `deviceId`.
`description` và `scheduledDate` bắt buộc. Các trường tùy chọn bị bỏ qua hoặc bằng null
sẽ được xóa; `technicianId: null` bỏ phân công. Chỉ sửa lịch SCHEDULED.
Lịch đã quá hạn được giữ nguyên ngày khi sửa nội dung; nếu đổi ngày thì chọn hôm nay hoặc tương lai.

`PATCH /{id}/assignment`:

```json
{
  "technicianId": "<UUID tài khoản TECHNICIAN>"
}
```

Có thể đổi người phụ trách khi công việc đang thực hiện. Người phụ trách cũ lập tức mất quyền
thao tác công việc khi kiểm tra lại phân công.

## Tiến độ và chi phí

Luồng trạng thái:

```text
SCHEDULED → IN_PROGRESS → COMPLETED
     └──────────┴──────→ CANCELLED (ADMIN/MANAGER)
```

Không bỏ qua bước IN_PROGRESS, quay lại SCHEDULED hoặc mở lại công việc đã đóng.
Giữ lịch sử bằng cách hủy công việc chưa đóng; API không xóa bản ghi bảo trì.

Bắt đầu, `PATCH /{id}/status`:

```json
{
  "status": "IN_PROGRESS"
}
```

Hoàn thành:

```json
{
  "status": "COMPLETED",
  "completedDate": "2026-12-24",
  "cost": 1500000,
  "notes": "Đã kiểm tra và thay linh kiện"
}
```

- `completedDate` mặc định là ngày hiện tại nếu bỏ qua; không được ở tương lai hoặc trước ngày lắp đặt.
- Khi hoàn thành phải có chi phí hợp lệ, có thể dùng chi phí thực tế đã ghi nhận trước đó.
- Nhập rõ `cost: 0` nếu không phát sinh chi phí.
- Chi phí không âm, tối đa 13 chữ số nguyên và 2 chữ số thập phân.
- Trong PATCH tiến độ, `notes` bị bỏ qua/null giữ giá trị cũ; chuỗi rỗng xóa ghi chú.

Quản lý sửa chi phí thực tế bằng `PATCH /{id}/cost`:

```json
{
  "cost": 1750000
}
```

Sửa chi phí không đổi trạng thái hoặc ngày hoàn thành.

## Đồng bộ Device và Financial

- Mỗi thiết bị chỉ có một công việc IN_PROGRESS. Các yêu cầu thay đổi khóa thiết bị trước khi cập nhật công việc.
- Bắt đầu chuyển thiết bị sang UNDER_MAINTENANCE, đồng thời lưu tình trạng trước đó.
- Hoàn thành cập nhật `Device.lastMaintenanceDate` nếu ngày hoàn thành mới hơn giá trị hiện có.
- Hoàn thành chuyển thiết bị từ UNDER_MAINTENANCE sang ACTIVE khi không còn công việc khác đang thực hiện.
- Hủy công việc đang thực hiện khôi phục tình trạng trước đó. Với dữ liệu cũ không có tình trạng trước đó,
  hệ thống dùng BROKEN để không khẳng định nhầm thiết bị hoạt động bình thường.
- Không ghi đè tình trạng thiết bị nếu quản lý đã chủ động đổi khỏi UNDER_MAINTENANCE trong lúc thực hiện.
- Financial chỉ cộng `cost` của COMPLETED theo `completedDate`; SCHEDULED, IN_PROGRESS, CANCELLED không được cộng.
- Báo cáo đọc dữ liệu hiện tại; sửa chi phí COMPLETED làm thay đổi báo cáo của kỳ hoàn thành tương ứng.

Ngày nghiệp vụ và validation ngày dùng múi giờ `Asia/Ho_Chi_Minh`.

## Cột dữ liệu bổ sung

Entity Maintenance bổ sung cột nullable `previous_device_status` để khôi phục tình trạng thiết bị khi hủy.
Dự án hiện dùng `spring.jpa.hibernate.ddl-auto=update`, Hibernate sẽ bổ sung khi khởi động.
Nếu quản lý schema bằng migration, áp dụng tương đương:

```sql
ALTER TABLE maintenances
    ADD COLUMN IF NOT EXISTS previous_device_status varchar(30);
```
