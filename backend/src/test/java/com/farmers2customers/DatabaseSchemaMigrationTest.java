package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest
@Testcontainers
class DatabaseSchemaMigrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired
    private JdbcTemplate jdbc;

    private Long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }

    @Test
    void flywayAppliedAllMigrations() {
        assertThat(count("SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1"))
                .isEqualTo(49);
        assertThat(count("SELECT COUNT(*) FROM flyway_schema_history WHERE version = '0049' AND success = 1"))
                .isEqualTo(1);
    }

    @Test
    void productsTableHasRichMetadataColumns() {
        List<String> cols = jdbc.queryForList(
                "SELECT column_name FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'products'",
                String.class);
        assertThat(cols).contains(
                "name_kn", "brand", "product_type", "origin_country", "dietary_preference",
                "shelf_life", "storage_type", "storage_instructions", "usage_instructions",
                "ingredients", "nutritional_info", "health_benefits", "highlights_json", "badge_text");
    }

    @Test
    void productsTableHasOptionalKannadaName() {
        assertThat(count("SELECT COUNT(*) FROM information_schema.columns "
                + "WHERE table_schema = DATABASE() AND table_name = 'products' AND column_name = 'name_kn'"))
                .isEqualTo(1);
    }

    @Test
    void allDesignedTablesExist() {
        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()",
                String.class);
        assertThat(tables).contains(
                "users", "user_roles", "otp_challenges", "refresh_tokens", "consent_records", "addresses",
                "stores", "store_users", "store_service_areas", "store_operating_hours", "store_holidays",
                "delivery_slots", "store_settings", "brand_settings",
                "categories", "tax_classes", "products", "product_variants", "product_images", "product_imports",
                "store_products", "store_product_prices", "store_inventory", "stock_movements", "stock_reservations",
                "carts", "cart_items", "cart_migrations", "cart_migration_items", "wishlists", "wishlist_items",
                "coupons",
                "orders", "order_items", "order_status_history", "coupon_redemptions",
                "payments", "payment_transactions", "refunds", "webhook_events",
                "finance_alerts", "cod_settlements", "settlement_batches", "settlement_lines",
                "crm_touches", "otp_send_attempts", "ops_alerts",
                "purchase_orders", "purchase_order_items", "ops_heartbeats",
                "serviceability_exceptions",
                "delivery_providers", "delivery_bookings", "delivery_events",
                "notifications", "device_tokens", "support_tickets", "support_ticket_messages", "reviews",
                "audit_logs", "event_outbox");
    }

    @Test
    void referenceDataSeeded() {
        assertThat(count("SELECT COUNT(*) FROM roles")).isEqualTo(10);
        assertThat(count("SELECT COUNT(*) FROM stores")).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM categories")).isEqualTo(18);
        assertThat(count("SELECT COUNT(*) FROM delivery_providers WHERE is_active = 0")).isEqualTo(4);
        // Outlets stay non-serviceable until business data (coords/hours) is configured.
        // Only Mangammanapalya lacks coordinates at seed time.
        assertThat(count("SELECT COUNT(*) FROM stores WHERE latitude IS NULL OR longitude IS NULL"))
                .isEqualTo(1);
    }

    @Test
    void everyOrderRequiresExactlyOneOutlet() {
        Map<String, Object> col = jdbc.queryForMap(
                "SELECT is_nullable FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'orders' AND column_name = 'store_id'");
        assertThat(col.get("IS_NULLABLE")).isEqualTo("NO");
    }

    @Test
    void orderItemsPreserveHistoricalSnapshots() {
        List<String> cols = jdbc.queryForList(
                "SELECT column_name FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'order_items'",
                String.class);
        assertThat(cols).contains("product_name", "variant_name", "sku", "unit_price", "line_total",
                "discount_amount", "tax_rate", "tax_amount");
    }

    @Test
    void inventoryPreventsOversellAtDatabaseLevel() {
        Long checks = count("SELECT COUNT(*) FROM information_schema.table_constraints "
                + "WHERE table_schema = DATABASE() AND table_name = 'store_inventory' "
                + "AND constraint_type = 'CHECK'");
        assertThat(checks).isGreaterThanOrEqualTo(2);
    }

    @Test
    void webhookDeduplicationIsUniquePerProviderEvent() {
        Long uniques = count("SELECT COUNT(*) FROM information_schema.table_constraints "
                + "WHERE table_schema = DATABASE() AND table_name = 'webhook_events' "
                + "AND constraint_type = 'UNIQUE'");
        assertThat(uniques).isGreaterThanOrEqualTo(1);
    }
}
