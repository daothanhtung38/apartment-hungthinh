# Chạy backend và frontend trên máy phát triển

Backend Spring Boot chạy ở cổng **8080**; frontend Vite chạy ở **8081** và proxy `/api` đến backend. Cần chạy cả hai tiến trình cùng PostgreSQL/Redis trong Docker Compose.

Thanh toán tự động SePay mặc định tắt. Cấu hình riêng nằm tại `.local/sepay.properties`, được import tự động và không bị script khởi động ghi đè. Xem [hướng dẫn SePay](sepay-payment.md) để liên kết ngân hàng, cấu hình webhook HTTPS và chạy sandbox.

## JWT cho môi trường local

Backend yêu cầu `JWT_SECRET`. Chạy từ IntelliJ mà chưa cấu hình biến này sẽ báo:

```text
Could not resolve placeholder 'JWT_SECRET' in value "${JWT_SECRET}"
```

Script `scripts/start-backend.ps1` tạo khóa ngẫu nhiên khi chưa có biến môi trường, giữ lại trong `.local/jwt-secret.txt` và ghi cấu hình `.local/application.properties` cho Spring/IntelliJ. Cả thư mục `.local/` đã được Git ignore. Không chia sẻ hoặc commit các file này.

`application.properties` tự đọc file local khi working directory là thư mục `hungthinh` hoặc thư mục cha `webapp-hungthinh`. Biến môi trường `JWT_SECRET` được ưu tiên nếu đã cấu hình. Môi trường triển khai vẫn phải cấp khóa riêng; không có khóa mặc định trong mã nguồn.

## Chạy bình thường

Tại thư mục chứa `pom.xml`:

```powershell
docker compose up -d
.\scripts\start-backend.ps1
```

Nếu Maven không nằm trong PATH, script dùng `mvnw.cmd`. Có thể chỉ định Maven hoặc settings riêng:

```powershell
.\scripts\start-backend.ps1 -MavenExecutable 'C:\path\to\maven\bin\mvn.cmd'
```

Sau khi file local đã được tạo, có thể chạy `HungthinhApplication` bằng IntelliJ như bình thường. Chỉ chạy một instance backend trên cổng 8080. Nếu đây là database mới chưa có ADMIN, cần đặt `BOOTSTRAP_ADMIN_PASSWORD` theo hướng dẫn backend trước lần chạy đầu tiên; script không đổi mật khẩu của tài khoản đã có.

Mở terminal khác cho frontend:

```powershell
cd frontend
npm run dev
```

Truy cập http://127.0.0.1:8081/login. `/api/auth/login` dùng để đăng nhập; `/api/auth/register` dùng để đăng ký cư dân mới.

## Chạy từ cache đã biên dịch trên máy này

Khi `target/classes` và classpath từ lần xác minh trước vẫn còn, có thể chạy trực tiếp bằng Java mà không tải lại plugin Maven:

```powershell
.\scripts\start-backend.ps1 -ClasspathFile target/redis-verification/test-classpath.txt
```

Lệnh này dùng PostgreSQL/Redis được cấu hình, không chuyển sang H2. Cần biên dịch lại khi thay đổi mã Java. Với bản triển khai chính thức, dùng build Maven thông thường.

## Kiểm tra kết nối

`GET http://127.0.0.1:8080/api/auth/me` khi chưa đăng nhập phải trả **401**. Gửi JSON rỗng đến login/register phải trả **400**. Đây là phản hồi kiểm tra dữ liệu bình thường và cho biết API đã hoạt động; không cần tạo thêm tài khoản để kiểm tra kết nối.

Nếu backend ngừng chạy, proxy trả **502** kèm thông báo không kết nối được backend. Xem log Spring Boot trước khi thay đổi tài khoản hoặc CORS.

## Nâng cấp schema cư dân từ database cũ

Nếu log PostgreSQL báo `null value in column "full_name"` khi thêm cư dân, database có thể còn đồng thời hai cột `full_name` và `fullname` từ các phiên bản mapping khác nhau. Mapping hiện tại dùng `full_name`.

Áp dụng migration sau khi triển khai mã mới, rồi khởi động lại backend nếu IDE chưa tự nạp lớp đã biên dịch:

```powershell
Get-Content -Raw docs/sql/resident-schema-upgrade.sql | docker compose exec -T postgres psql -U apartment_user -d apartment_db -v ON_ERROR_STOP=1
```

Migration giữ lại cột cũ và dữ liệu, bỏ ràng buộc bắt buộc của cột `fullname` không còn được ghi, đồng thời đồng bộ enum quan hệ cư trú. Nếu hai cột chứa tên khác nhau, migration dừng và rollback để tránh ghi đè dữ liệu. Có thể chạy lại an toàn. Không cần xóa bảng hoặc tạo lại database.

Kiểm thử PostgreSQL tùy chọn `ResidentSchemaPostgresTest` sử dụng các schema ngẫu nhiên riêng và dọn dẹp sau khi chạy. Để bật, đặt `RUN_RESIDENT_POSTGRES_TESTS=true` cùng `RESIDENT_TEST_JDBC_URL`, `RESIDENT_TEST_JDBC_USERNAME`, `RESIDENT_TEST_JDBC_PASSWORD` cho PostgreSQL kiểm thử. Mặc định test này được bỏ qua.

## Mã thiết bị tự động

Khi thêm thiết bị, chỉ cần gửi tên và các thông tin vận hành; không cần `deviceCode`. Backend tự tạo mã khi lưu, sau khi Hibernate cấp UUID:

- Tiền tố: chữ đầu mỗi từ trong tên, bỏ dấu tiếng Việt, viết thường, tối đa 8 chữ. Ví dụ `Tủ lạnh` → `tl`, `Máy giặt` → `mg`, `Điều hòa` → `dh`. Tên không có chữ Latin dùng `tb`.
- Hậu tố: 11 chữ số lấy từ UUID quy đổi sang số thập phân, có thêm số 0 bên trái khi cần. Ví dụ định dạng `tl-02913071837`.
- Client không được chọn mã; `deviceCode` gửi trong request tạo mới bị bỏ qua. Mã không thay đổi khi sửa tên thiết bị. Các mã cũ được giữ nguyên.
- Unique constraint của database tiếp tục chặn mã trùng.

Danh sách thiết bị dùng truy vấn Criteria và chỉ thêm bộ lọc có giá trị, tránh lỗi PostgreSQL `lower(bytea)` khi bộ lọc rỗng. Kiểm thử tùy chọn `DevicePostgresQueryTest` xác nhận truy vấn bộ lọc, tạo mã từ UUID và giữ mã sau đổi tên trong schema kiểm thử riêng; bật bằng `RUN_DEVICE_POSTGRES_TESTS=true` cùng các biến `DEVICE_TEST_JDBC_URL`, `DEVICE_TEST_JDBC_USERNAME`, `DEVICE_TEST_JDBC_PASSWORD`.
