# API và quy tắc các module mở rộng

Các đường dẫn dưới đây bắt đầu bằng `/api`, cần `Authorization: Bearer ...`. JSON thông thường bọc bởi `ApiResult`; trang có `content,page,size,totalElements,totalPages,first,last`. Mỗi trang tối đa 100 bản ghi. File Excel/ảnh trả binary.

## Đặt tiện ích

| Method | Path | Quyền/chức năng |
|---|---|---|
| GET/POST | `/operations/amenities` | xem tiện ích / ADMIN, MANAGER tạo |
| PATCH | `/operations/amenities/{id}?active=false` | ADMIN, MANAGER mở/tạm đóng |
| GET | `/operations/bookings?page=0&size=12` | cư dân xem của mình, BQL xem tất cả |
| POST | `/operations/bookings` | RESIDENT giữ chỗ |
| POST | `/operations/bookings/{id}/confirm` | người giữ xác nhận |
| POST | `/operations/bookings/{id}/cancel` | người giữ hoặc BQL hủy trước giờ bắt đầu |

Payload giữ chỗ: `amenityId,apartmentId,startsAt,endsAt,requestKey`. Timestamp là giờ địa phương tòa nhà; môi trường triển khai cần đặt timezone thống nhất `Asia/Ho_Chi_Minh`. Khung 30 phút (phút 00 hoặc 30, giây 0), dài tối đa 4 giờ, đặt trong 90 ngày tới. Giữ chỗ 5 phút; job mỗi phút thu hồi, đồng thời yêu cầu mới cũng dọn lượt đã hết hạn trước khi kiểm tra.

Trạng thái `HELD → CONFIRMED/CANCELLED/EXPIRED`; xác nhận/hủy lặp lại không tạo bản ghi mới. Khóa pessimistic theo tiện ích và unique `(amenity_id,starts_at)` bảo vệ khung giờ tại DB. Unique `(user_id,request_key)` bảo vệ retry; một key không được tái sử dụng cho lựa chọn khác. Không xóa lịch sử đặt chỗ khi thu hồi slot.

## Chỉ số, đơn giá và hóa đơn

| Method | Path | Payload |
|---|---|---|
| GET/POST | `/operations/tariffs` | `utilityType,effectiveFrom,unitPrice` |
| GET/POST | `/operations/readings` | `apartmentId,period,utilityType,previousValue,currentValue` |
| POST | `/operations/generate-invoice` | `apartmentId,period` |
| GET | `/invoices/{id}/export.xlsx` | tải hóa đơn, kiểm tra quyền căn hộ |

ADMIN/ACCOUNTANT quản lý; cư dân được xuất hóa đơn của căn hộ mình. `period/effectiveFrom` là ngày 01. WATER/ELECTRICITY tính `(current-previous) × unitPrice`, làm tròn HALF_UP đến đồng. MANAGEMENT/PARKING là mức cố định/tháng/căn hộ. Đơn giá là các phiên bản bất biến; kỳ hóa đơn lấy giá mới nhất không sau ngày đầu kỳ. Các chỉ số tiếp nối kỳ trước và không được nhập lùi/bỏ kỳ. Bản nhập sai cần quy trình hiệu chỉnh riêng có audit trước khi vận hành thực tế; API hiện tại không sửa/xóa chỉ số.

Sinh hóa đơn khóa căn hộ, yêu cầu đủ hai chỉ số và hai đơn giá; thiếu dữ liệu trả lỗi có ý nghĩa. Unique kỳ/căn hộ và tra cứu trước khi ghi giúp chạy lại an toàn. Hóa đơn đã tồn tại, kể cả hóa đơn tạo thủ công, được trả về; không tự tạo lại hóa đơn CANCELLED. Phí khác mặc định 0. Hạn trả là ngày 10 tháng kế tiếp kỳ tính phí.

Job lúc 06:00 ngày 01 tính kỳ trước, tắt mặc định. Bật `APP_BILLING_SCHEDULED_ENABLED=true` (hoặc `app.billing.scheduled-enabled=true`) khi đã có quy trình nhập chỉ số/đơn giá. Lỗi từng căn hộ được ghi log và không chặn các căn còn lại. Excel ghi chuỗi/numeric cell, không dựng công thức từ dữ liệu người dùng.

## Phản ánh có lịch sử, ảnh và SLA

| Method | Path | Chức năng |
|---|---|---|
| GET | `/feedbacks/{id}/thread` | tối đa 100 bình luận mới nhất, ảnh và SLA |
| POST | `/feedbacks/{id}/comments` | `{content}` tối đa 5.000 ký tự |
| PATCH | `/feedbacks/{id}/priority` | BQL đặt `{priority: NORMAL/HIGH/URGENT}` |
| POST | `/feedbacks/{id}/attachments` | multipart `file`, PNG/JPEG ≤5 MB, tối đa 10 ảnh |
| GET | `/feedback-attachments/{id}` | binary riêng tư, cần quyền đọc phản ánh |

SLA NORMAL 72 giờ, HIGH 24 giờ, URGENT 4 giờ từ lúc gửi; quá hạn là cờ tính theo thời gian và trạng thái, chưa tự leo thang/phạt. Nhân sự phải được phân công hoặc có quyền BQL. Trả lời bằng API `response` cũ cũng thêm một dòng lịch sử, không mất câu trả lời trước đó. Cư dân xác nhận đóng phản ánh đã RESOLVED bằng API trạng thái hiện có; CLOSED chặn bình luận/ảnh mới.

Kiểm tra magic bytes, kích thước và kích thước ảnh giải mã header; tối đa 30 triệu pixel. Tên object do server tạo; ảnh chỉ tải qua backend có xác thực và `nosniff`. Lỗi DB sau upload được dọn object khi rollback. Kho S3 cần khóa truy cập hợp lệ; API thông báo rõ khi chưa cấu hình. Nên bổ sung quét malware và lifecycle/backup khi triển khai dữ liệu thật.

## Tòa nhà/block và chi phí

`GET/POST /operations/buildings`, `GET/POST /operations/blocks`; block có `buildingId,code,name`, mã duy nhất toàn hệ thống để tương thích bộ lọc block cũ. BQL dùng `POST /operations/blocks/assignment` với `blockId` và đúng một trong `apartmentId/deviceId`.

Khi bảo trì hoàn thành, lưu `allocatedBlockId` từ thiết bị. Chi phí lịch sử không đổi khi thiết bị chuyển block. Bảo trì cũ chưa phân bổ dùng `POST /operations/maintenance-allocation` với `maintenanceId,blockId,reason`; chỉ phân bổ một lần, ghi audit. `GET /operations/block-expenses?year=2026&month=12` trả nhóm chi phí và nhóm `blockId=null` chưa phân bổ. ADMIN/ACCOUNTANT xem báo cáo; MANAGER quản lý danh mục nhưng không xem báo cáo tài chính.

Báo cáo tháng/năm hiện có dùng snapshot phân bổ. Nếu block chưa đăng ký hoặc còn bảo trì hoàn thành chưa phân bổ trong kỳ, tổng chi phí/lợi nhuận theo block là `null`. Chi phí chưa biết (`cost=null`) cũng không bị coi là 0.

## Đối soát và audit

`GET /operations/sepay` nhận `status,fromDate,toDate,invoiceNumber,page,size`. `POST /operations/sepay/{id}/resolve` nhận `action: APPLY/IGNORE`, `invoiceId` khi APPLY, `reason` 5–300 ký tự. ADMIN/ACCOUNTANT xử lý REVIEW; `RECONCILED/REJECTED` là trạng thái cuối. Tiền, invoice, event và audit cùng transaction. Khóa event rồi invoice, chống ghi lặp khoản thu; từ chối dư tiền/tài khoản khác/chiều tiền ra. Thời điểm Payment đối soát là lúc kế toán xác nhận, không giả lập ngày giao dịch ngân hàng.

ADMIN tra `GET /operations/audit?actor=...&action=...&page=0&size=12`. Audit lưu giá trị trước/sau của trường nghiệp vụ được phép cho hóa đơn, thu tiền, chuyển chủ, đổi vai trò, phân công/tiến độ/chi phí; các thao tác mới ghi trực tiếp. Không serialize DTO tài khoản hoặc payload token. Audit hiện chưa có chính sách retention/tamper-proof riêng; quyền API chỉ đọc ADMIN.

## Thông báo/realtime/phân trang

`GET /notifications/unread-count`, `GET /notifications/read-state?ids=...`, `PATCH /notifications/{id}/read` dành cho RESIDENT và chỉ người nhận. `GET /live` dùng Bearer SSE; không truyền JWT qua query string. Notification send/update/delete định tuyến hint đến người nhận cũ/mới và BQL; các nghiệp vụ khác phát hint chung không chứa dữ liệu riêng tư. Redis Pub/Sub đồng bộ hint giữa các instance; không phải durable event queue. Tải lại API luôn kiểm tra quyền.

Frontend tự kết nối lại, làm mới token khi cần và đóng stream lúc logout. Polling dự phòng giảm xuống 60 giây khi SSE kết nối, 15 giây khi mất kết nối. Redis lỗi lúc publish fallback local; giữa các instance có thể cần polling bù.

Device/Feedback/Notification/Event hỗ trợ `paged=true&page=0&size=12&q=...&sort=...` và bộ lọc nghiệp vụ. API List cũ được giữ cho client cũ; giao diện danh sách chính đã dùng trang server. Lịch sự kiện hiển thị các sự kiện thuộc trang đang chọn; chuyển trang để xem tiếp. Các danh mục nhỏ (tòa nhà/block/tiện ích/đơn giá) giới hạn tối đa 1.000; không dùng chúng thay cho API danh sách lớn. Trường sort được cho phép rõ, có ID phân định khi bằng nhau.
