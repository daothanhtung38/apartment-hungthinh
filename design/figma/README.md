# Hưng Thịnh Residence — UI handoff

Mở [file Figma](https://www.figma.com/design/hjVQsh2UEm944ZyJzI1thl?node-id=3-244).

- [Prototype cư dân trên mobile](https://www.figma.com/proto/hjVQsh2UEm944ZyJzI1thl?node-id=6-11644&page-id=3%3A174&starting-point-node-id=6%3A11644&scaling=scale-down).
- Bản xem trước có điều hướng: mở `preview/index.html` bằng trình duyệt. Dữ liệu được nhúng sẵn, không cần server.
- Tài liệu chức năng/quyền: [DESIGN-BRIEF.md](DESIGN-BRIEF.md).
- 153 màn hình/trạng thái theo 5 vai trò; desktop 1440px, 15 trạng thái mobile 390px.
- Text, vector, biểu đồ, component instance và biến màu đều chỉnh sửa được trong Figma.

## Tái tạo bản xem trước

Chạy tại thư mục Maven `hungthinh` với Node.js:

```powershell
node design/figma/generate-design.cjs
node design/figma/render-preview.cjs
```

`generate-design.cjs` là nguồn bố cục và dữ liệu minh họa. `render-preview.cjs` xuất HTML và SVG.
Các file `exports/batches/` và `exports/ledger-*.json` ghi lại giai đoạn dựng ban đầu qua MCP;
không chạy lại chúng như một bước cập nhật file đã bàn giao.

Giới hạn MCP của gói Starter xuất hiện sau 47 màn hình. Phần còn lại đã được hoàn tất qua giao diện
Figma bằng Scripter từ Figma Community, dùng Plugin API tiêu chuẩn và tái sử dụng component đã tạo.
`exports/complete-native.js` ghi lại bước này; `exports/polish-native.js` ghi lại các sửa đổi cuối.
Không thay đổi gói Figma hoặc quyền chia sẻ của file.

## Kiểm tra đã thực hiện

- Kiểm tra trực quan component states, dashboard quản trị, khu cư dân và mobile.
- Kiểm tra cấu trúc màn hình, instance và liên kết trong Figma bằng script chỉ đọc.
- Chạy prototype mobile: trang chủ → chi tiết hóa đơn → hướng dẫn chuyển khoản.
- Chạy prototype biểu quyết: chọn phương án 2 → xác nhận đúng phương án 2.
- Kiểm tra cú pháp JavaScript của preview và các đích điều hướng trong scene.

Đây là thiết kế và prototype; các form, số liệu, biên nhận và thông tin cư dân đều là dữ liệu minh họa.
