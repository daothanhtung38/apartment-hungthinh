package com.hungthinh.hungthinh.operations;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

@EnabledIfEnvironmentVariable(named = "RUN_CV_INTEGRATION_TESTS", matches = "true")
class MigrationAdoptionIntegrationTest {
  private static java.util.TimeZone originalZone;

  @org.junit.jupiter.api.BeforeAll
  static void timezone() {
    originalZone = java.util.TimeZone.getDefault();
    java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
  }

  @org.junit.jupiter.api.AfterAll
  static void restoreTimezone() {
    java.util.TimeZone.setDefault(originalZone);
  }

  @Test
  void adoptsPopulatedLegacySchemaWithoutReplacingRows() throws Exception {
    String url = System.getenv("CV_TEST_JDBC_URL"),
        user = System.getenv("CV_TEST_JDBC_USERNAME"),
        password = System.getenv("CV_TEST_JDBC_PASSWORD");
    String schema = "cv_adopt_" + UUID.randomUUID().toString().replace("-", "");
    try (var connection = DriverManager.getConnection(url, user, password);
        var sql = connection.createStatement()) {
      sql.execute("create schema " + schema);
      sql.execute("set search_path to " + schema);
      try {
        // Reproduce the immediately preceding Hibernate schema, without the new module
        // tables/columns.
        try (var resource = getClass().getResourceAsStream("/db/migration/V1__baseline.sql")) {
          assertNotNull(resource);
          sql.execute(new String(resource.readAllBytes(), StandardCharsets.UTF_8));
        }
        sql.execute(
            "drop table"
                + " amenities,amenity_bookings,amenity_slots,audit_entries,buildings,building_blocks,feedback_comments,feedback_attachments,feedback_policies,meter_readings,utility_tariffs"
                + " cascade");
        sql.execute(
            "alter table apartments drop column building_block_id; alter table devices drop column"
                + " building_block_id; alter table notification_recipients drop column read_at");
        String id = UUID.randomUUID().toString();
        sql.execute(
            "insert into"
                + " users(id,username,password,role,token_version,create_time,last_modified_time)"
                + " values ('"
                + id
                + "','legacy-fixture','unchanged-hash','RESIDENT',7,now(),now())");
        String apartment = UUID.randomUUID().toString(),
            invoice = UUID.randomUUID().toString(),
            payment = UUID.randomUUID().toString();
        sql.execute(
            "insert into"
                + " apartments(id,apartment_number,floor,block,status,owner_id,create_time,last_modified_time)"
                + " values ('"
                + apartment
                + "','LEGACY-601',6,'A','OCCUPIED','"
                + id
                + "',now(),now())");
        sql.execute(
            "insert into"
                + " invoices(id,invoice_number,apartment_id,month,year,total_amount,status,create_time,last_modified_time)"
                + " values ('"
                + invoice
                + "','LEGACY-INV','"
                + apartment
                + "',12,2026,100000,'PENDING',now(),now())");
        sql.execute(
            "insert into"
                + " payments(id,payment_code,invoice_id,amount,payment_method,create_time,last_modified_time)"
                + " values ('"
                + payment
                + "','LEGACY-PAY','"
                + invoice
                + "',20000,'CASH',now(),now())");
        Flyway flyway =
            Flyway.configure()
                .dataSource(url, user, password)
                .schemas(schema)
                .defaultSchema(schema)
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .cleanDisabled(true)
                .load();
        assertEquals(3, flyway.migrate().migrationsExecuted);
        assertEquals(0, flyway.migrate().migrationsExecuted);
        try (var rows =
            sql.executeQuery(
                "select id,password,token_version from users where username='legacy-fixture'")) {
          assertTrue(rows.next());
          assertEquals(id, rows.getString(1));
          assertEquals("unchanged-hash", rows.getString(2));
          assertEquals(7, rows.getLong(3));
          assertFalse(rows.next());
        }
        try (var rows =
            sql.executeQuery(
                "select count(*) from information_schema.columns where table_schema='"
                    + schema
                    + "' and column_name in ('building_block_id','read_at')")) {
          assertTrue(rows.next());
          assertEquals(3, rows.getInt(1));
        }
        try (var rows =
            sql.executeQuery(
                "select i.total_amount,sum(p.amount),a.owner_id from invoices i join payments p on"
                    + " p.invoice_id=i.id join apartments a on a.id=i.apartment_id where i.id='"
                    + invoice
                    + "' group by i.total_amount,a.owner_id")) {
          assertTrue(rows.next());
          assertEquals(0, new java.math.BigDecimal("100000").compareTo(rows.getBigDecimal(1)));
          assertEquals(0, new java.math.BigDecimal("20000").compareTo(rows.getBigDecimal(2)));
          assertEquals(id, rows.getString(3));
        }
        flyway.validate();
      } finally {
        sql.execute("drop schema " + schema + " cascade");
      }
    }
  }
}
