# Chạy backend và frontend trên máy phát triển

Backend Spring Boot chạy ở cổng **8080**; frontend Vite chạy ở **8081** và proxy `/api` đến backend. Cần chạy cả hai tiến trình cùng PostgreSQL/Redis trong Docker Compose.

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
