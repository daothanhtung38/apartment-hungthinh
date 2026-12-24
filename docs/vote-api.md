# Vote API

Đường dẫn gốc: `/api/votes`. Các yêu cầu cần Bearer token.

## Quyền và nguyên tắc

- ADMIN/MANAGER quản lý bản nháp, mở/đóng/hủy và xem kết quả.
- RESIDENT xem cuộc đã công bố, bỏ phiếu, xem phiếu của mình và xem kết quả sau khi hoàn thành.
- TECHNICIAN/ACCOUNTANT không truy cập module này bằng vai trò nhân sự.
- Trong **mỗi cuộc**, mỗi tài khoản chỉ có một phiếu và mỗi căn hộ chỉ có một người đại diện đã bỏ phiếu.
- Một người đứng tên nhiều căn hộ vẫn chỉ bầu một lần trong cùng cuộc biểu quyết.
- Cư dân được chọn căn hộ nếu là Apartment.owner hoặc có hồ sơ Resident liên kết tài khoản trong căn hộ đó.
- Không tự suy đoán quyền cư trú qua tên, số điện thoại hay email.
- Sau khi gửi không thay đổi hoặc rút phiếu. Kết quả không trả danh tính/lựa chọn của người khác.

## Endpoint

| Phương thức | Đường dẫn | Chức năng |
|---|---|---|
| POST | `/` | Tạo DRAFT kèm phương án |
| PUT | `/{id}` | Thay thế nội dung/phương án bản nháp |
| DELETE | `/{id}` | Xóa bản nháp chưa có phiếu |
| PATCH | `/{id}/status` | Mở/đóng/hủy |
| GET | `/` | Lọc theo status, voteType |
| GET | `/{id}` | Xem nội dung, phương án, trạng thái |
| GET | `/my-apartments` | Cư dân lấy UUID các căn hộ có quyền bỏ phiếu |
| POST | `/{id}/ballots` | Cư dân bỏ phiếu |
| GET | `/{id}/my-vote` | Phiếu của chính tài khoản đăng nhập |
| GET | `/{id}/results` | Kết quả tổng hợp |

## Tạo và công bố

Ví dụ `POST /api/votes`:

```json
{
  "title": "Chọn hạng mục ưu tiên cải tạo",
  "description": "Mỗi căn hộ/người chỉ có một lượt bỏ phiếu.",
  "startDate": "2026-12-25T08:00:00",
  "endDate": "2026-12-31T20:00:00",
  "voteType": "SINGLE_CHOICE",
  "options": ["Sân chơi", "Sảnh chung", "Khu vực để xe"]
}
```

Thay ngày bằng khoảng thời gian phù hợp trước khi mở. Thời gian dùng giờ địa phương Việt Nam.
endDate bắt buộc sau startDate. Tiêu đề tối đa 200 ký tự, mô tả tối đa 10000.
SINGLE_CHOICE và MULTIPLE_CHOICE cần 2–50 phương án, mỗi phương án tối đa 500 ký tự,
không được trống hoặc trùng nhau sau khi bỏ khoảng trắng/không phân biệt hoa thường.
YES_NO tự tạo hai phương án Có/Không; không truyền danh sách options riêng.

Tạo mới luôn DRAFT; người tạo lấy từ tài khoản đăng nhập. Cư dân không xem được bản nháp.
PUT thay thế toàn bộ thông tin bản nháp; các phương án cũ được thay bằng danh sách mới.
Cuộc đã mở không được sửa nội dung/phương án hoặc xóa để bảo toàn phiếu đã ghi nhận.

Mở bằng `PATCH /api/votes/{id}/status`:

```json
{"status":"ACTIVE"}
```

Luồng trạng thái:

```text
DRAFT → ACTIVE → COMPLETED
               └→ CANCELLED
```

- Có thể công bố ACTIVE trước startDate để cư dân xem trước, nhưng chưa được bỏ phiếu.
- Chỉ nhận phiếu trong khoảng **startDate <= thời điểm server < endDate**.
- BQL có thể đóng sớm bằng COMPLETED hoặc hủy khi chưa hết hạn bằng CANCELLED.
- Hết endDate, API tự coi ACTIVE là COMPLETED khi đọc/lọc kết quả, đồng thời chặn phiếu mới.
  BQL vẫn có thể PATCH COMPLETED để lưu trạng thái kết thúc vào database.
- Không mở lại cuộc đã hoàn thành/hủy. Bản nháp không cần hủy; có thể xóa nếu chưa có phiếu.
- DTO có votingOpen để phân biệt ACTIVE đã công bố nhưng chưa tới giờ với thời gian đang nhận phiếu.

## Bỏ phiếu

Lấy apartmentId từ `GET /api/votes/my-apartments`; lấy ID phương án từ `GET /api/votes/{id}`.
Người bầu lấy từ tài khoản đăng nhập, không nhận voterId từ client.

YES_NO:

```json
{
  "apartmentId":"<UUID căn hộ>",
  "voteValue":"YES"
}
```

Chỉ dùng YES hoặc NO; không truyền selectedOptionId/selectedOptionIds.

SINGLE_CHOICE:

```json
{
  "apartmentId":"<UUID căn hộ>",
  "selectedOptionId":"<UUID một phương án>"
}
```

MULTIPLE_CHOICE:

```json
{
  "apartmentId":"<UUID căn hộ>",
  "selectedOptionIds":["<UUID phương án 1>","<UUID phương án 2>"]
}
```

Phải chọn ít nhất một phương án. Không nhận ID trùng, ID null hoặc phương án của cuộc khác.
Thay tất cả `<...>` bằng UUID thực tế khi gửi yêu cầu.

Mỗi lần bỏ phiếu là một VoteRecord; nhiều lựa chọn được lưu trong vote_record_options,
không tạo nhiều VoteRecord. Mọi kiểu phiếu đều ghi lựa chọn vào bảng nối để thống kê nhất quán.
YES_NO/SINGLE_CHOICE đồng thời giữ selected_option_id; YES_NO giữ vote_value để tương thích entity hiện tại.

`GET /{id}/my-vote` trả hasVoted=false và danh sách rỗng nếu tài khoản chưa bầu;
nếu đã bầu chỉ trả căn hộ/lựa chọn của tài khoản hiện tại, không xem theo ID người khác.

## Kết quả

BQL xem ở mọi trạng thái. Cư dân xem sau COMPLETED (kể cả hết hạn theo giờ server).
Không công khai kết quả cuộc CANCELLED cho cư dân.

Kết quả gồm totalBallots (số phiếu), totalSelections (số lượt chọn),
và từng phương án với voteCount, percentage. Phương án chưa có người chọn vẫn trả 0.

```text
percentage = voteCount / totalBallots × 100
```

Làm tròn hai chữ số thập phân. Chưa có phiếu trả 0.00, không chia cho 0.
MULTIPLE_CHOICE tính tỷ lệ trên số phiếu nên tổng tỷ lệ các phương án có thể vượt 100%.
Không suy ra tỷ lệ tham gia trên toàn cư dân vì module không lưu danh sách cử tri chốt từ đầu.

## Chống gửi trùng và schema

API khóa bản ghi Vote trước khi mở/đóng hoặc ghi phiếu, kiểm tra thời gian sau khi có khóa,
rồi kiểm tra giới hạn tài khoản/căn hộ và ghi phiếu trong cùng transaction.
Database bổ sung unique (vote_id,voter_id) và unique (vote_id,apartment_id),
cùng bảng vote_record_options để lưu các lựa chọn của một phiếu.
Các constraint bảo vệ cả trường hợp có yêu cầu đồng thời hoặc có luồng khác ghi dữ liệu.

Cấu hình ddl-auto=update hiện tại sẽ cập nhật schema khi khởi động.
Nếu đã có dữ liệu cũ, cần kiểm tra các cặp trùng trước khi bổ sung unique index;
không xóa phiếu tự động để vượt qua ràng buộc.
Các bản ghi selected_option_id cũ cần được chuyển vào bảng nối để kết quả tính đủ.
Chỉ chuyển lựa chọn thực sự thuộc đúng cuộc biểu quyết; phiếu cũ thiếu thông tin phải được đối soát, không suy đoán.
File [SQL cập nhật schema](sql/vote-schema-upgrade.sql) tạo các ràng buộc/bảng nối và sao chép các lựa chọn cũ xác định được.
File được cung cấp để rà soát/triển khai; ứng dụng không tự chạy script này.
