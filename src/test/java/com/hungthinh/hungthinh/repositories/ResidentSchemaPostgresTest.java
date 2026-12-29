package com.hungthinh.hungthinh.repositories;

import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Resident;
import com.hungthinh.hungthinh.models.entities.bases.User;
import com.hungthinh.hungthinh.models.entities.enums.RelationshipType;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.TimeZone;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

// Every test uses its own randomly named schema; public application tables are never changed.
@EnabledIfEnvironmentVariable(named = "RUN_RESIDENT_POSTGRES_TESTS", matches = "true")
class ResidentSchemaPostgresTest {
    private String schema;
    private Connection connection;
    private StandardServiceRegistry registry;
    private SessionFactory factory;
    private static TimeZone previousZone;

    @BeforeAll static void timezone() {
        previousZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
    }
    @AfterAll static void restoreTimezone() { TimeZone.setDefault(previousZone); }

    @BeforeEach void createIsolatedSchema() throws Exception {
        String url = System.getenv("RESIDENT_TEST_JDBC_URL");
        String username = System.getenv("RESIDENT_TEST_JDBC_USERNAME");
        String password = System.getenv("RESIDENT_TEST_JDBC_PASSWORD");
        assertNotNull(url, "RESIDENT_TEST_JDBC_URL must point to the test PostgreSQL instance");
        connection = DriverManager.getConnection(url, username, password);
        schema = "resident_schema_test_" + UUID.randomUUID().toString().replace("-", "");
        execute("CREATE SCHEMA " + schema);
        execute("SET search_path TO " + schema);
        String scopedUrl = url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema;
        registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.connection.url", scopedUrl)
                .applySetting("hibernate.connection.username", username)
                .applySetting("hibernate.connection.password", password)
                .applySetting("hibernate.hbm2ddl.auto", "create")
                .applySetting("hibernate.show_sql", false).build();
        factory = new MetadataSources(registry).addAnnotatedClass(User.class)
                .addAnnotatedClass(Apartment.class).addAnnotatedClass(Resident.class)
                .buildMetadata().buildSessionFactory();
    }

    @AfterEach void cleanup() throws Exception {
        try {
            if (factory != null) factory.close();
            if (registry != null) StandardServiceRegistryBuilder.destroy(registry);
        } finally {
            if (connection != null) {
                try {
                    execute("ROLLBACK");
                    if (schema != null) execute("DROP SCHEMA " + schema + " CASCADE");
                } finally { connection.close(); }
            }
        }
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void migrationPreservesExistingNamesAndAllowsNewResident(boolean bothColumns) throws Exception {
        UUID homeId = seedResident();
        if (bothColumns) {
            execute("ALTER TABLE residents ADD COLUMN fullname varchar(100)");
            execute("UPDATE residents SET fullname=full_name");
            execute("ALTER TABLE residents ALTER COLUMN fullname SET NOT NULL");
        } else {
            execute("ALTER TABLE residents RENAME COLUMN full_name TO fullname");
        }
        migrate();
        migrate(); // Rerunning the migration must also be safe.
        try (var session = factory.openSession()) {
            var transaction = session.beginTransaction();
            var resident = Resident.builder().fullName("New Resident").phone("0900000000")
                    .relationship(RelationshipType.FORMER_OWNER)
                    .apartment(session.find(Apartment.class, homeId)).build();
            session.persist(resident);
            session.flush();
            transaction.commit();
        }
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT full_name, is_temporary FROM residents ORDER BY full_name")) {
            assertTrue(result.next()); assertEquals("Existing Resident", result.getString(1));
            assertTrue(result.next()); assertEquals("New Resident", result.getString(1));
            assertFalse(result.getBoolean(2)); assertFalse(result.next());
        }
    }

    @Test void conflictingNamesAbortWithoutChangingExistingData() throws Exception {
        seedResident();
        execute("ALTER TABLE residents ADD COLUMN fullname varchar(100) NOT NULL DEFAULT 'Different Name'");
        assertThrows(SQLException.class, this::migrate);
        execute("ROLLBACK");
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT full_name, fullname FROM residents")) {
            assertTrue(result.next());
            assertEquals("Existing Resident", result.getString(1));
            assertEquals("Different Name", result.getString(2));
        }
    }

    private UUID seedResident() {
        try (var session = factory.openSession()) {
            var transaction = session.beginTransaction();
            var home = Apartment.builder().apartmentNumber("TEST-A101").floor(1).build();
            session.persist(home);
            session.persist(Resident.builder().fullName("Existing Resident").phone("0900000000")
                    .relationship(RelationshipType.OWNER).apartment(home).build());
            transaction.commit();
            return home.getId();
        }
    }
    private void migrate() throws Exception {
        execute(Files.readString(Path.of("docs/sql/resident-schema-upgrade.sql")));
    }
    private void execute(String sql) throws SQLException {
        try (var statement = connection.createStatement()) { statement.execute(sql); }
    }
}
