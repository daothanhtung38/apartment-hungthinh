# Redis: cache, token state và rate limiting

Ứng dụng dùng Spring Data Redis/Lettuce và Bucket4j 8.16.0. API nghiệp vụ và cấu trúc response giữ nguyên.
Redis không thay thế PostgreSQL cho hóa đơn, phiếu bầu, mật khẩu hay lịch sử phiên đăng nhập.

## Chạy Redis và cấu hình

Trong thư mục chứa docker-compose.yml:

```powershell
docker compose up -d redis
docker compose exec redis redis-cli ping
```

Service mặc định dùng Redis 7.4, cổng chỉ bind `127.0.0.1:6379`, AOF và volume riêng.
Compose đặt maxmemory 256 MB, policy noeviction để không tự loại bỏ bộ đếm rate limit khi thiếu RAM.
Khi đầy RAM, các lệnh ghi có thể lỗi: cần theo dõi và tăng dung lượng hoặc tách Redis cache/rate limit nếu quy mô tăng.
Compose này dành môi trường phát triển cục bộ. Production cần Redis riêng, ACL/mật khẩu, TLS và hạn chế mạng truy cập.

```properties
REDIS_ENABLED=true
REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_USERNAME=
REDIS_PASSWORD=
REDIS_SSL_ENABLED=false
REDIS_TIMEOUT=2s
REDIS_CONNECT_TIMEOUT=1s
REDIS_KEY_PREFIX=hungthinh:v1
```

Các biến trên có thể đặt qua môi trường/IDE. Không commit mật khẩu vào file cấu hình.
Các instance cùng môi trường phải dùng cùng Redis, key prefix và chính sách rate limit.
Dùng prefix khác nhau cho dev/staging/production. Vẫn cần JWT_SECRET và cấu hình ADMIN như trong
[hướng dẫn Auth](account-billing-api.md).

```properties
REDIS_CACHE_ENABLED=true
REDIS_TOKENS_ENABLED=true
REDIS_RATE_LIMIT_ENABLED=true
REDIS_FINANCIAL_TTL=60s
REDIS_APARTMENT_TTL=60s
REDIS_VOTE_TTL=30s
REDIS_ACTIVE_VOTE_TTL=5s
RATE_LIMIT_LOGIN_CAPACITY=10
RATE_LIMIT_LOGIN_PERIOD=1m
RATE_LIMIT_FEEDBACK_CAPACITY=5
RATE_LIMIT_FEEDBACK_PERIOD=1m
RATE_LIMIT_TIMEOUT=2s
```

Tắt toàn bộ tính năng Redis bằng REDIS_ENABLED=false khi phát triển không có Redis.
Đây là lựa chọn cấu hình rõ ràng: lúc đó không có rate limit phân tán. Không tự chuyển sang bucket cục bộ theo từng instance.

## Refresh token và blacklist

- PostgreSQL vẫn là nguồn kiểm tra bắt buộc cho user/tokenVersion và phiên chưa bị thu hồi.
- Redis lưu **hash** refresh token theo session ID, không lưu token thô hay mật khẩu.
- Hash chỉ được công bố sau khi transaction tạo/xoay token commit. TTL bằng thời gian sống còn lại.
- Logout commit trước, sau đó ghi blacklist access jti, đánh dấu revoked cả session và xóa hash refresh.
- Blacklist jti hết hạn theo access token; revoked-session tồn tại đến thời điểm muộn hơn giữa hạn access và refresh.
- Access token cũ trong cùng phiên cũng bị chặn qua revoked-session/kiểm tra DB.
- Lệnh ghi hash có kiểm tra revoked-session bằng Lua để callback refresh đến muộn không tạo lại hash sau logout.
- Đổi/reset mật khẩu thu hồi phiên và tăng tokenVersion trong DB như trước. Hash Redis còn sót chỉ là dữ liệu phụ,
  sẽ hết TTL; không thể dùng nó để vượt qua kiểm tra DB.

Các key ví dụ, với prefix mặc định:

```text
hungthinh:v1:auth:{session-uuid}:refresh
hungthinh:v1:auth:{session-uuid}:revoked
hungthinh:v1:auth:blacklist:access-jti
```

Khi Redis lỗi, mất dữ liệu hoặc callback ghi Redis thất bại, luồng xác thực vẫn phải qua DB.
Không chấp nhận token chỉ vì tìm thấy hash trong Redis; không coi việc thiếu blacklist là bằng chứng token hợp lệ.
Xoay vòng refresh/replay protection vẫn được kiểm tra bằng hash và khóa phiên trong DB.
Redis refresh hash là bản sao phụ, có thể chậm trong sự cố hoặc callback đồng thời; không dùng nó thay hash DB.

## Cache nghiệp vụ

| Dữ liệu | Phạm vi và TTL mặc định |
|---|---|
| Báo cáo tháng/năm/công nợ Financial | 60 giây; key gồm loại báo cáo, kỳ, block, ngày hiện tại |
| Kết quả Vote | 5 giây khi ACTIVE, 30 giây ở trạng thái khác; key gồm UUID và trạng thái hiệu lực |
| Danh sách Apartment có phân trang | Chỉ ADMIN/MANAGER, 60 giây; key gồm bộ lọc, trang và thứ tự sắp xếp |

Danh sách căn hộ của RESIDENT luôn truy vấn theo quyền cư trú hiện tại, không lấy cache quản trị.
Vote luôn kiểm tra người dùng, khả năng xem cuộc biểu quyết và thời điểm công bố kết quả trước khi đọc dữ liệu cache.
Financial vẫn được bảo vệ bởi phân quyền controller. Cache không đặt trước lớp kiểm tra quyền.
Chỉ DTO được cache, không cache JPA entity hoặc ApiResult: trace ID được tạo mới cho mỗi response.
JSON dùng Jackson 3 và kiểu DTO/generic cụ thể; không bật polymorphic default typing hoặc Java deserialization.

Các mutation được đánh dấu @InvalidateCaches và xử lý qua Spring AOP:

- Invoice tạo/sửa/hủy, Payment ghi nhận thu, Maintenance lập/sửa lịch/trạng thái/chi phí: làm mới namespace Financial.
- Apartment tạo/sửa/xóa/chuyển chủ và User đổi thông tin/xóa: làm mới Financial và Apartment.
- Tạo/sửa/xóa/mở/đóng/hủy Vote hoặc bỏ phiếu: làm mới namespace kết quả Vote.
- Tác vụ chuyển hóa đơn quá hạn: làm mới Financial.

Chỉ làm mới sau transaction thành công; rollback không công bố dữ liệu hoặc xóa cache.
Mỗi namespace có generation ngẫu nhiên. Làm mới chỉ đổi generation, không dùng KEYS/FLUSHDB.
Key cũ tự hết TTL. Lua kiểm tra generation trước khi ghi để tác vụ đọc cũ không ghi vào generation mới.
Vote chụp generation trước lần đọc DB đầu tiên để tương thích transaction REPEATABLE_READ.
Các key tham gia cùng Lua có cùng hash tag để dùng được trên Redis Cluster.

Cache là cơ chế nhất quán cuối cùng có giới hạn TTL, không thay thế truy vấn đối soát tài chính.
Nếu Redis hoặc lần invalidation sau commit lỗi, dữ liệu cũ có thể còn đến hết TTL khi Redis hoạt động lại.
Thay đổi DB ngoài các service không tự phát invalidation; cần chờ TTL hoặc đổi generation/prefix có kiểm soát.

## Rate limiting với Bucket4j

Sử dụng [Bucket4j Redis/Lettuce CAS backend](https://bucket4j.com/8.16.0/toc.html), không lưu bộ đếm trong Map của JVM.
Hai instance dùng cùng key tiêu thụ chung một bucket. Bucket có TTL theo thời gian nạp đầy cộng 10 giây.

- POST `/api/auth/login`: bucket theo địa chỉ mạng của request, mặc định burst tối đa 10, nạp lại 10 token/phút.
- POST `/api/feedbacks`: bucket theo UUID tài khoản RESIDENT đã xác thực, mặc định burst 5, nạp lại 5 token/phút.
- Thay apartmentNumber hoặc nội dung phản ánh không đổi bucket. Rate limit áp dụng tất cả danh mục.
- Bucket nạp token liên tục (greedy refill), không phải bộ đếm xóa đồng loạt vào phút tiếp theo.
- Filter chạy sau JWT, trước controller và không được đăng ký chạy thêm như servlet filter độc lập.
- Không đọc trực tiếp X-Forwarded-For do client gửi. Sau reverse proxy, cần cấu hình proxy tin cậy và loại bỏ header giả mạo;
  nếu chưa cấu hình, các client cùng proxy/NAT có thể dùng chung bucket IP.
- Key Redis băm IP/identity, không đưa mật khẩu, token thô hoặc nội dung phản ánh vào key/log.

Vượt giới hạn trả HTTP 429, Retry-After (giây) và X-Rate-Limit-Remaining.
Không gọi authentication/service tạo phản ánh khi bị chặn.

**Redis rate limiter không khả dụng:** hai thao tác được bảo vệ trả HTTP 503, Retry-After: 5.
Ứng dụng không tự bỏ qua giới hạn. Các API khác vẫn xử lý; cache/token Redis có cơ chế dự phòng DB như trên.
Việc dùng một Redis chung có nghĩa là lỗi Redis có thể tạm ngăn login/gửi phản ánh khi rate limit đang bật.

## Kiểm thử

Unit/HTTP tests kiểm tra TTL, cache JSON/generic, cache hit, lỗi Redis, invalidation sau commit/rollback,
chống publish cache cũ, quyền cư dân, metadata blacklist, Bucket4j refill, HTTP 429/503 và thứ tự JWT/rate filter.
Các kiểm thử transport dùng mock Redis và không thay thế xác minh Lua/CAS trên server thật.

Có kiểm thử opt-in dùng Redis thật, không cần PostgreSQL và không xóa key ngoài prefix test ngẫu nhiên:

```powershell
$env:RUN_REDIS_INTEGRATION_TESTS='true'
$env:TEST_REDIS_HOST='127.0.0.1'
$env:TEST_REDIS_PORT='6379'
mvn test '-Dtest=RedisLiveIntegrationTest'
```

Nếu Redis yêu cầu mật khẩu, thêm TEST_REDIS_PASSWORD. Dùng Redis dành riêng kiểm thử.
Test kiểm tra Lua/TTL thật và các yêu cầu đồng thời qua hai Bucket4j manager chỉ tiêu thụ đúng số token cho phép.
Khi RUN_REDIS_INTEGRATION_TESTS chưa bật, hai test này được bỏ qua, không tự kết nối Redis.
