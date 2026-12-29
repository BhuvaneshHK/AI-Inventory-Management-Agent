package com.inventory.backend.repository;

import com.inventory.backend.model.InventoryItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InventoryRepositoryTest {

    // JUnit creates a fresh temporary folder for each test and deletes it afterwards.
    @TempDir
    Path tempDir;

    private InventoryRepository repository;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource dataSource =
                new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve("test.db"));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        // Same table layout as database/schema.sql.
        jdbc.execute("CREATE TABLE Product (Product_id TEXT PRIMARY KEY, Category TEXT)");
        jdbc.execute("""
                CREATE TABLE Inventory (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    date TEXT, Store_id TEXT, Product_id TEXT,
                    Inventory_level INTEGER, Units_Sold INTEGER, Units_Ordered INTEGER,
                    Demand_Forecast REAL, price REAL, Discount REAL,
                    Weather_Condition TEXT, Holiday_Promotion INTEGER,
                    Competitor_Price REAL, Seasonality TEXT)
                """);

        jdbc.update("INSERT INTO Product VALUES ('P1', 'Toys')");
        jdbc.update("INSERT INTO Product VALUES ('P2', 'Clothing')");

        insert(jdbc, "2024-01-01", "S001", "P1", 100); // older row, should be ignored
        insert(jdbc, "2024-01-02", "S001", "P1", 80);  // latest row for S001 / P1
        insert(jdbc, "2024-01-02", "S001", "P2", 50);
        insert(jdbc, "2024-01-02", "S002", "P1", 60);

        repository = new InventoryRepository(jdbc);
    }

    private void insert(JdbcTemplate jdbc, String date, String store, String product, int level) {
        jdbc.update(
                "INSERT INTO Inventory (date, Store_id, Product_id, Inventory_level, Units_Sold, price, Discount) "
                        + "VALUES (?, ?, ?, ?, 10, 5.0, 0.0)",
                date, store, product, level);
    }

    @Test
    void returnsOnlyTheLatestRowForEachStoreAndProduct() {
        List<InventoryItem> items = repository.findLatestSnapshot(null);

        assertThat(items).hasSize(3);
        InventoryItem item = items.stream()
                .filter(i -> i.storeId().equals("S001") && i.productId().equals("P1"))
                .findFirst()
                .orElseThrow();
        assertThat(item.date()).isEqualTo("2024-01-02");
        assertThat(item.inventoryLevel()).isEqualTo(80);
    }

    @Test
    void filtersByStore() {
        List<InventoryItem> items = repository.findLatestSnapshot("S002");

        assertThat(items).hasSize(1);
        assertThat(items.get(0).storeId()).isEqualTo("S002");
    }

    @Test
    void includesTheCategoryFromTheProductTable() {
        List<InventoryItem> items = repository.findLatestSnapshot("S001");

        assertThat(items).extracting(InventoryItem::category).containsExactlyInAnyOrder("Toys", "Clothing");
    }
}
