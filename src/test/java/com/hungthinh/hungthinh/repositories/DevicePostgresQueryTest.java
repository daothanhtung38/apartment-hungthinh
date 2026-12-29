package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Device;
import com.hungthinh.hungthinh.models.entities.enums.DeviceStatus;
import com.hungthinh.hungthinh.models.entities.support.DeviceCodeGenerator;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import java.sql.DriverManager;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "RUN_DEVICE_POSTGRES_TESTS", matches = "true")
class DevicePostgresQueryTest {
    @Test void optionalFiltersExecuteAgainstPostgresWithoutNullParameterErrors() throws Exception {
        String url = System.getenv("DEVICE_TEST_JDBC_URL");
        String user = System.getenv("DEVICE_TEST_JDBC_USERNAME");
        String password = System.getenv("DEVICE_TEST_JDBC_PASSWORD");
        assertNotNull(url, "DEVICE_TEST_JDBC_URL must be configured");
        String schema = "device_query_test_" + UUID.randomUUID().toString().replace("-", "");
        TimeZone previous = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        StandardServiceRegistry registry = null;
        SessionFactory factory = null;
        try (var connection = DriverManager.getConnection(url, user, password)) {
            try (var statement = connection.createStatement()) { statement.execute("CREATE SCHEMA " + schema); }
            try {
                String scoped = url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema;
                registry = new StandardServiceRegistryBuilder().applySetting("hibernate.connection.url", scoped)
                        .applySetting("hibernate.connection.username", user)
                        .applySetting("hibernate.connection.password", password)
                        .applySetting("hibernate.hbm2ddl.auto", "create").applySetting("hibernate.show_sql", false).build();
                factory = new MetadataSources(registry).addAnnotatedClass(Device.class).buildMetadata().buildSessionFactory();
                try (var session = factory.openSession()) {
                    var transaction = session.beginTransaction();
                    session.persist(device("CAM01", "Camera", "Lobby A", DeviceStatus.ACTIVE));
                    session.persist(device("CAM02", "camera", "Roof", DeviceStatus.BROKEN));
                    session.persist(device("PUMP01", "Pump", "Lobby A", DeviceStatus.ACTIVE));
                    session.persist(device("CAM03", "Camera", "Gate%_West", DeviceStatus.ACTIVE));
                    transaction.commit();
                    var repository = new JpaRepositoryFactory(session).getRepository(DeviceRepository.class);
                    assertCodes(repository.search(null, null, null), "CAM01", "CAM02", "CAM03", "PUMP01");
                    assertCodes(repository.search("CAMERA", null, null), "CAM01", "CAM02", "CAM03");
                    assertCodes(repository.search(null, "lObBy", null), "CAM01", "PUMP01");
                    assertCodes(repository.search(null, null, DeviceStatus.ACTIVE), "CAM01", "CAM03", "PUMP01");
                    assertCodes(repository.search("camera", "Lobby", null), "CAM01");
                    assertCodes(repository.search("camera", null, DeviceStatus.BROKEN), "CAM02");
                    assertCodes(repository.search(null, "lobby", DeviceStatus.BROKEN));
                    assertCodes(repository.search("camera", "Lobby", DeviceStatus.ACTIVE), "CAM01");
                    assertCodes(repository.search(null, "%_", null), "CAM03");

                    transaction = session.beginTransaction();
                    Device first = device(null, "Appliance", "Test", DeviceStatus.ACTIVE);
                    first.setDeviceName("Tủ lạnh");
                    Device second = device(null, "Appliance", "Test", DeviceStatus.ACTIVE);
                    second.setDeviceName("Tủ lạnh");
                    session.persist(first);
                    session.persist(second);
                    session.flush();
                    assertNotNull(first.getId());
                    assertTrue(first.getDeviceCode().matches("tl-[0-9]{11}"));
                    assertEquals(DeviceCodeGenerator.fromNameAndId(first.getDeviceName(), first.getId()), first.getDeviceCode());
                    assertNotEquals(first.getDeviceCode(), second.getDeviceCode());
                    String originalCode = first.getDeviceCode();
                    first.setDeviceName("Tủ lạnh đã đổi tên");
                    session.flush();
                    transaction.commit();
                    session.clear();
                    assertEquals(originalCode, repository.findById(first.getId()).orElseThrow().getDeviceCode());
                }
            } finally {
                if (factory != null) factory.close();
                if (registry != null) StandardServiceRegistryBuilder.destroy(registry);
                try (var statement = connection.createStatement()) { statement.execute("DROP SCHEMA " + schema + " CASCADE"); }
            }
        } finally { TimeZone.setDefault(previous); }
    }

    private static Device device(String code, String type, String location, DeviceStatus status) {
        Device device = new Device();
        device.setDeviceCode(code); device.setDeviceName(code); device.setDeviceType(type);
        device.setLocation(location); device.setStatus(status);
        return device;
    }
    private static void assertCodes(List<Device> devices, String... codes) {
        assertEquals(List.of(codes), devices.stream().map(Device::getDeviceCode).toList());
    }
}
