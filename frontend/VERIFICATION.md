# Kết quả kiểm tra frontend

## Bổ sung sau khi sửa lỗi khởi động/xác thực

- TypeScript, ESLint, build production: đạt.
- 18 kiểm thử logic/tích hợp proxy và 4 kiểm thử trình duyệt form công khai: đạt.
- Backend hiện khởi động với PostgreSQL và Redis của dự án tại cổng 8080; xác nhận `/auth/me` trả 401 khi chưa đăng nhập, login/register trả 400 với dữ liệu rỗng và login trả 401 với thông tin sai qua proxy 8081. Không tạo tài khoản kiểm thử trong database hiện tại.
- Xác nhận thêm một instance tạm khởi động được khi không có biến môi trường `JWT_SECRET`, bằng file local được Git ignore; instance tạm đã dừng sau kiểm tra.
- Toàn bộ kiểm thử nghiệp vụ live ở bảng dưới vẫn là kết quả H2 trong phiên triển khai ban đầu, không phải xác nhận lại toàn bộ nghiệp vụ trên PostgreSQL.

## Phiên triển khai ban đầu

Đã chạy trên máy dự án với Node.js 24, Google Chrome và backend Spring Boot đã biên dịch của dự án.

| Kiểm tra | Kết quả |
| --- | --- |
| TypeScript strict, gồm cả cấu hình và E2E | Đạt |
| ESLint, quy tắc React Hooks | Đạt |
| Vitest | 15/15 đạt |
| Playwright với Vite dev | 10/10 đạt: 4 test phản hồi kiểm thử, 6 test API thật |
| Build production | Đạt |
| Kiểm tra trình duyệt với bản production | 2/2 đạt: form xác thực, toàn bộ đường dẫn ADMIN |
| Xem trực tiếp | Đăng nhập, dashboard desktop, danh sách thiết bị ở 390px, đăng xuất |

Các luồng API thật đã kiểm tra gồm 5 vai trò, mở toàn bộ module ADMIN, CRUD thiết bị, thanh toán hai đợt chuyển PAID, cư dân gửi phản ánh/bỏ phiếu phương án đã xác nhận, không gọi kết quả biểu quyết đang mở, chặn cư dân/manager khỏi báo cáo tài chính, kỹ thuật viên bắt đầu/hoàn thành bảo trì. Chi phí bảo trì được kiểm tra bằng chênh lệch `maintenanceExpense` trước/sau hoàn thành.

Kiểm tra auth bao gồm refresh đồng thời chỉ gửi một request, token xoay vòng, mất phiên khi refresh không hợp lệ, giữ refresh khi dịch vụ gián đoạn, giới hạn retry 401, bỏ response của phiên cũ, không khôi phục phiên đã đăng xuất và không hiển thị lỗi nội bộ.

Backend kiểm thử dùng H2 trong bộ nhớ và tắt Redis riêng ở tham số tiến trình. Không thay đổi cấu hình backend hoặc dữ liệu PostgreSQL. Tiến trình H2 tạm đã được dừng sau kiểm tra. Bản preview frontend ở cổng 8081 tiếp tục sử dụng đích proxy mặc định 8080; cần chạy backend của dự án để đăng nhập bằng dữ liệu thật.

Chưa chạy live suite trên PostgreSQL/Redis của môi trường vận hành. Chưa xác nhận giao dịch ngân hàng thực; VietQR sử dụng cấu hình và API backend, không tự đánh dấu đã thu tiền. Xem README để chạy lại các kiểm thử.
