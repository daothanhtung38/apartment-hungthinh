# Hưng Thịnh — bộ thiết kế webapp

Đích bàn giao: file Figma mới. Hướng đã được người dùng chọn: giao diện sáng, xanh ngọc đậm.
Nguồn nghiệp vụ: controller, DTO, enum và tài liệu API trong repository; không sử dụng dữ liệu cư dân thật.

## Phạm vi

Thiết kế web responsive cho 5 vai trò: ADMIN, MANAGER, ACCOUNTANT, TECHNICIAN, RESIDENT.
Ngôn ngữ tiếng Việt. Desktop 1440 px; cư dân có bộ màn hình mobile riêng ở 390 px.
Các số liệu, người dùng và mã căn hộ trên mockup là dữ liệu minh họa.

## Các nhóm màn hình

1. Đăng nhập, đăng ký cư dân, khôi phục bằng mã BQL cấp, đổi mật khẩu.
2. Tổng quan theo vai trò; các chỉ số được tổng hợp từ API hiện có, chưa có endpoint dashboard riêng.
3. Căn hộ: danh sách, bộ lọc, chi tiết thành viên, thêm/sửa, đổi chủ, xác nhận đổi chủ.
4. Cư dân: danh sách, hồ sơ, thêm/sửa, liên kết/bỏ liên kết tài khoản.
5. Hóa đơn: danh sách, chi tiết phí/công nợ/lịch sử thu, tạo đơn/hàng loạt, hủy có điều kiện.
6. Thanh toán: ghi nhận khoản thu từng đợt, mã giao dịch; cư dân xem dư nợ và hướng dẫn VietQR.
7. Tài chính: báo cáo tháng, năm, công nợ theo block; biểu đồ có nhãn và bảng số liệu.
8. Thiết bị: danh sách, chi tiết, trạng thái, cảnh báo bảo hành/bảo trì, thêm/sửa.
9. Bảo trì: danh sách/lịch, phân công, chi tiết, cập nhật tiến độ/chi phí, việc của kỹ thuật viên.
10. Phản ánh: danh sách/bộ lọc, gửi mới, phân công, phản hồi hiện tại, chuyển trạng thái.
11. Thông báo: danh sách/chi tiết, soạn và gửi theo toàn tòa/block/tầng/căn hộ, mức ưu tiên.
12. Sự kiện: lịch tháng và danh sách, chi tiết, tạo/sửa, công khai/nội bộ.
13. Biểu quyết: danh sách, tạo bản nháp/phương án, mở/đóng/hủy; bỏ phiếu và kết quả sau khi hoàn thành.
14. Tài khoản: danh sách nhân sự/cư dân, thêm/sửa vai trò, cấp mã reset một lần, tài khoản cá nhân.
15. Thư viện component và trạng thái trống, không có quyền, giới hạn tần suất, dịch vụ gián đoạn.

## Quyền hiển thị

| Khu vực | ADMIN | MANAGER | ACCOUNTANT | TECHNICIAN | RESIDENT |
|---|---|---|---|---|---|
| Căn hộ, cư dân | Quản lý | Quản lý | Không | Không | Căn hộ được phép |
| Tài khoản | Quản lý | Chỉ xem | Không | Không | Tài khoản cá nhân |
| Hóa đơn | Quản lý | Chỉ xem | Quản lý | Không | Căn hộ được phép |
| Xác nhận khoản thu | Có | Không | Có | Không | Không |
| Financial | Có | Không theo controller hiện tại | Có | Không | Không |
| Thiết bị | Quản lý | Quản lý | Không | Chỉ xem | Không |
| Bảo trì | Quản lý | Quản lý | Không | Chỉ việc được giao | Không |
| Phản ánh | Tất cả | Tất cả | Được giao | Được giao | Do mình gửi |
| Thông báo | Quản lý | Quản lý | Không | Không | Được nhận |
| Sự kiện | Quản lý/nội bộ | Quản lý/nội bộ | Công khai | Công khai | Công khai |
| Biểu quyết | Quản lý | Quản lý | Không | Không | Đã công bố |

## Các ràng buộc phải thể hiện trong thiết kế

- Bỏ phiếu một lần cho mỗi tài khoản và mỗi căn hộ; không có nút sửa/rút phiếu.
- Cư dân không thấy kết quả Vote đang diễn ra. MULTIPLE_CHOICE có thể có tổng tỷ lệ vượt 100%.
- Quét QR không tự thành PAID. Chỉ ADMIN/ACCOUNTANT xác nhận tiền thực nhận, tối đa bằng dư nợ.
- Không hủy/sửa hóa đơn đã có khoản thu. Màn hình chi tiết tách tổng phí, đã thu, còn phải trả.
- Feedback có một response hiện tại, không phải hội thoại/chat nhiều tin nhắn.
- Không giả định thông báo có API đánh dấu đã đọc hoặc đếm chưa đọc.
- Sự kiện nội bộ chỉ ADMIN/MANAGER được xem.
- Quên mật khẩu dùng mã ADMIN cấp, không mô tả email tự động chưa có.
- Không đưa Redis hoặc chi tiết token vào các màn hình của cư dân; lỗi giới hạn tần suất dùng câu chữ dễ hiểu.
- API cá nhân hiện có username/role/căn hộ; không giả định có sửa avatar/email/số điện thoại trên User.
- Dữ liệu chủ sở hữu trong ApartmentGetResponse hiện chưa có ownerId/ownerName: màn chi tiết dùng hồ sơ cư dân
  có sẵn; nếu triển khai thẻ chủ sở hữu đầy đủ cần mở rộng DTO, không suy đoán từ tên.

## Luồng cần có trong prototype

Đăng nhập → tổng quan → hóa đơn → chi tiết → ghi nhận thu từng đợt.
Cư dân → hóa đơn của tôi → hướng dẫn VietQR → chờ kế toán xác nhận.
Cư dân → gửi phản ánh → BQL phân công → kỹ thuật viên xử lý → cư dân xem phản hồi/xác nhận đóng.
BQL → tạo biểu quyết nháp → mở → cư dân chọn căn hộ/phương án → xác nhận → kết quả khi hoàn thành.
BQL → thiết bị cảnh báo → lập lịch → phân công → kỹ thuật viên bắt đầu/hoàn thành.
BQL → căn hộ → đổi chủ → xác nhận thu hồi quyền chủ cũ.

## Định hướng thị giác

Nền sáng hơi ấm, bề mặt trắng, sidebar xanh ngọc rất đậm, CTA xanh ngọc.
Typography ưu tiên tiếng Việt rõ ràng, số tiền tabular và phân nhóm hàng nghìn.
Lưới 8 px; bo góc 12–16 px; đường viền mảnh; đổ bóng nhẹ, không dùng kính mờ hoặc gradient trang trí nặng.
Màu trạng thái luôn đi kèm chữ/icon. Focus rõ; trường nhập có nhãn; lỗi gần trường; nút chạm tối thiểu 44 px.
Các màn hình danh sách có tìm kiếm, bộ lọc đang áp dụng, tổng số bản ghi và phân trang theo năng lực API.

## File Figma đã bàn giao

[Hưng Thịnh Residence — Webapp UI](https://www.figma.com/design/hjVQsh2UEm944ZyJzI1thl?node-id=3-244)

File nằm trong Drafts, có 153 màn hình/trạng thái với layer chỉnh sửa được, tổ chức trong 3 page:

- `00 — Hệ thống & Components`: cover, màu sắc, typography, Button/Badge/Input và các trạng thái hệ thống.
- `01 — Quản trị & Vận hành`: 110 màn hình cho ADMIN, MANAGER, ACCOUNTANT và TECHNICIAN.
- `02 — Cư dân & Mobile`: 39 màn hình gồm đăng nhập, cư dân desktop/mobile và các xác nhận biểu quyết.

153 bao gồm 4 trạng thái hệ thống trên page 00; không tính các frame tài liệu và main component.
Desktop 1440×1024, mobile 390×844. Thư viện có 23 variant thuộc 3 component set, 6 text style,
61 biến primitive/semantic/spacing/radius trong chế độ sáng.

Đã kiểm tra trên Figma: cấu trúc 147 màn hình ban đầu, 628 component instance và 1.825 liên kết prototype;
sau đó thêm 6 trạng thái xác nhận/kết quả theo từng lựa chọn biểu quyết. Đã chạy thử trực tiếp các luồng
mobile từ trang chủ tới chi tiết hóa đơn/hướng dẫn chuyển khoản và xác nhận phương án biểu quyết thứ hai.

Các ô nhập và bộ lọc trong Figma là thành phần thiết kế; prototype dùng dữ liệu minh họa, không gọi API thật.
Khu vực QR thể hiện trạng thái chưa có mã, vì chưa được cung cấp thông tin tài khoản thụ hưởng cho mockup.

Bản xem trước độc lập: `preview/index.html`. Nguồn màn hình: `exports/scenes.json`;
danh mục: `exports/screen-inventory.json`; SVG từng màn hình: `preview/svg/`.
