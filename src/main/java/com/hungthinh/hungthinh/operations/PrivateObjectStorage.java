package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import io.minio.*;
import java.io.ByteArrayInputStream;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class PrivateObjectStorage {
  @Value("${app.storage.endpoint:http://localhost:9000}")
  private String endpoint;

  @Value("${app.storage.access-key:}")
  private String accessKey;

  @Value("${app.storage.secret-key:}")
  private String secretKey;

  @Value("${app.storage.bucket:hungthinh-private}")
  private String bucket;

  private MinioClient client() {
    if (accessKey.isBlank() || secretKey.isBlank())
      throw new UserMessageException("Kho ảnh chưa được cấu hình. Liên hệ BQL.");
    return MinioClient.builder()
        .endpoint(endpoint)
        .credentials(accessKey, secretKey)
        .httpClient(
            new okhttp3.OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build())
        .build();
  }

  public void put(String key, String type, byte[] bytes) {
    try {
      var c = client();
      if (!c.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
        try {
          c.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        } catch (io.minio.errors.ErrorResponseException e) {
          if (!java.util.Set.of("BucketAlreadyOwnedByYou", "BucketAlreadyExists")
              .contains(e.errorResponse().code())) throw e;
        }
      }
      c.putObject(
          PutObjectArgs.builder().bucket(bucket).object(key).contentType(type).stream(
                  new ByteArrayInputStream(bytes), bytes.length, -1)
              .build());
    } catch (UserMessageException e) {
      throw e;
    } catch (Exception e) {
      throw new UserMessageException("Không thể lưu ảnh vào kho. Vui lòng thử lại.");
    }
  }

  public byte[] get(String key) {
    try (var response =
        client().getObject(GetObjectArgs.builder().bucket(bucket).object(key).build())) {
      return response.readNBytes(5 * 1024 * 1024 + 1);
    } catch (Exception e) {
      throw new UserMessageException("Không thể tải ảnh");
    }
  }

  public void delete(String key) {
    try {
      client().removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());
    } catch (Exception e) {
      org.slf4j.LoggerFactory.getLogger(getClass()).warn("Object cleanup failed key={}", key);
    }
  }
}
