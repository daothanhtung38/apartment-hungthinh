package com.hungthinh.hungthinh.operations;

import com.hungthinh.hungthinh.models.entities.bases.*;
import com.hungthinh.hungthinh.models.entities.enums.*;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Opt-in, synthetic data only. Run against a separate demo database. */
@Component
@Profile("demo")
@ConditionalOnProperty(name = "app.demo.enabled", havingValue = "true")
@RequiredArgsConstructor
public class DemoDataSeeder implements ApplicationRunner {
  private final EntityManager em;
  private final PasswordEncoder passwords;

  @Value("${app.demo.password:}")
  private String password;

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (password.length() < 12)
      throw new IllegalStateException("DEMO_PASSWORD must contain at least 12 characters");
    if (em.createQuery("select count(u) from User u where username='demo_resident'", Long.class)
            .getSingleResult()
        > 0) return;
    Map<UserRole, User> users = new EnumMap<>(UserRole.class);
    for (var pair :
        Map.of(
                UserRole.RESIDENT,
                "demo_resident",
                UserRole.ACCOUNTANT,
                "demo_accountant",
                UserRole.MANAGER,
                "demo_manager",
                UserRole.TECHNICIAN,
                "demo_technician")
            .entrySet()) {
      var u =
          User.builder()
              .username(pair.getValue())
              .password(passwords.encode(password))
              .role(pair.getKey())
              .build();
      em.persist(u);
      users.put(pair.getKey(), u);
    }
    var other =
        User.builder()
            .username("demo_other")
            .password(passwords.encode(password))
            .role(UserRole.RESIDENT)
            .build();
    em.persist(other);
    var building = new DirectoryModels.Building();
    building.setName("Tòa nhà minh họa");
    building.setAddress("Địa chỉ giả lập phục vụ demo");
    em.persist(building);
    var block = new DirectoryModels.BuildingBlock();
    block.setBuildingId(building.getId());
    block.setCode("DEMO");
    block.setName("Block mẫu");
    em.persist(block);
    var home =
        Apartment.builder()
            .apartmentNumber("DEMO-601")
            .floor(6)
            .block("DEMO")
            .area(new BigDecimal("72"))
            .owner(users.get(UserRole.RESIDENT))
            .build();
    home.setBuildingBlockId(block.getId());
    em.persist(home);
    em.persist(
        Apartment.builder()
            .apartmentNumber("DEMO-602")
            .floor(6)
            .block("DEMO")
            .area(new BigDecimal("68"))
            .owner(other)
            .build());
    var amenity = new BookingModels.Amenity();
    amenity.setName("Phòng sinh hoạt cộng đồng");
    amenity.setDescription("Đặt theo khung 30 phút, tối đa 4 giờ");
    em.persist(amenity);
    var period = LocalDate.now().withDayOfMonth(1);
    for (String type : List.of("WATER", "ELECTRICITY")) {
      var tariff = new BillingModels.Tariff();
      tariff.setUtilityType(type);
      tariff.setEffectiveFrom(period);
      tariff.setUnitPrice(new BigDecimal(type.equals("WATER") ? "6000" : "3000"));
      em.persist(tariff);
      var reading = new BillingModels.Reading();
      reading.setApartmentId(home.getId());
      reading.setPeriod(period);
      reading.setUtilityType(type);
      reading.setPreviousValue(BigDecimal.TEN);
      reading.setCurrentValue(new BigDecimal("20"));
      em.persist(reading);
    }
    var feedback = new Feedback();
    feedback.setTitle("Đèn hành lang nhấp nháy (dữ liệu mẫu)");
    feedback.setContent("Nhờ kỹ thuật viên kiểm tra đèn khu vực tầng 6.");
    feedback.setCategory("MAINTENANCE");
    feedback.setApartment(home);
    feedback.setResident(users.get(UserRole.RESIDENT));
    feedback.setAssignedTo(users.get(UserRole.TECHNICIAN));
    feedback.setStatus(FeedbackStatus.IN_PROGRESS);
    em.persist(feedback);
    var notification =
        Notification.builder()
            .title("Chào mừng cư dân đến bản demo")
            .content("Toàn bộ căn hộ, cư dân và nghiệp vụ trong bản demo là dữ liệu giả lập.")
            .targetType(TargetType.ALL)
            .priority(Priority.NORMAL)
            .sendTime(LocalDateTime.now())
            .sender(users.get(UserRole.MANAGER))
            .build();
    em.persist(notification);
    for (User u : List.of(users.get(UserRole.RESIDENT), other))
      em.persist(NotificationRecipient.builder().notification(notification).resident(u).build());
    var device = new Device();
    device.setDeviceCode("DEMO-PUMP");
    device.setDeviceName("Máy bơm mẫu");
    device.setDeviceType("Máy bơm");
    device.setLocation("Tầng kỹ thuật");
    device.setBuildingBlockId(block.getId());
    device.setInstallationDate(LocalDate.now().minusMonths(6));
    device.setMaintenanceCycleDays(30);
    device.setLastMaintenanceDate(LocalDate.now().minusDays(32));
    em.persist(device);
    var maintenance = new Maintenance();
    maintenance.setDevice(device);
    maintenance.setTechnician(users.get(UserRole.TECHNICIAN));
    maintenance.setDescription("Kiểm tra máy bơm mẫu");
    maintenance.setScheduledDate(LocalDate.now());
    em.persist(maintenance);
    var event = new SePayWebhookEvent();
    event.setProviderTransactionId(9000000001L);
    event.setBankGateway("DEMO");
    event.setAccountNumber("0000000000");
    event.setTransferType("in");
    event.setTransferAmount(new BigDecimal("90000"));
    event.setStatus(SePayEventStatus.REVIEW);
    event.setReason("Giao dịch giả lập để demo bỏ qua REVIEW; không có chuyển tiền thật.");
    em.persist(event);
    em.flush();
    em.createNativeQuery(
            "insert into"
                + " devices(id,device_code,device_name,device_type,location,status,create_time,last_modified_time)"
                + " select gen_random_uuid(),'DEMO-'||n,'Thiết bị mẫu '||n,'Thiết bị mẫu','Kho"
                + " mẫu','ACTIVE',now(),now() from generate_series(1,10000) n")
        .executeUpdate();
  }
}
