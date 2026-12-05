-- V6__seed_demo_data.sql
-- Demo seed data for 'dev' profile only (not executed in 'test' or 'prod')
-- Demo credentials:
--   admin      / Admin123!      (ADMIN)
--   dispatcher / Dispatcher123! (DISPATCHER)
--   worker     / Worker123!     (WORKER)

INSERT INTO users (username, password_hash, full_name, role, active, version, created_at, updated_at)
VALUES
    ('admin', '$2a$10$vO8bIZtjyK2afcUVk9hzsOJlCz3dVpntvRZcxpdtomgeGaAJX/n/e', 'Rendszer Adminisztrátor', 'ADMIN', TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('dispatcher', '$2a$10$imENimXnuo4IKJGBY1sDFuWqp5KC/mPISC8cE4R9VbbKD9plCfDYu', 'Központi Diszpécser', 'DISPATCHER', TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('worker', '$2a$10$B.z546avKMIqhlKJVC6iJ.q3QQPqw2PYgVk./RKqcmDq8YyivNaGW', 'Raktári Operátor', 'WORKER', TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO warehouses (code, name, address, active, created_at, updated_at)
VALUES ('WH-DEB-01', 'Debrecen Központi Raktár', '4028 Debrecen, Kassai út 26.', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO zones (warehouse_id, code, name, zone_type, active, created_at, updated_at)
VALUES
    ((SELECT id FROM warehouses WHERE code = 'WH-DEB-01'), 'Z-NORM-01', 'Normál tárolózóna', 'NORMAL', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM warehouses WHERE code = 'WH-DEB-01'), 'Z-CHILL-01', 'Hűtött tárolózóna', 'CHILLED', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM warehouses WHERE code = 'WH-DEB-01'), 'Z-HAZ-01', 'Veszélyes anyag zóna', 'HAZARDOUS', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO shelves (zone_id, code, storage_type, max_tiers, max_weight_kg, max_volume_m3, current_weight_kg, current_volume_m3, active, version, created_at, updated_at)
VALUES
    ((SELECT id FROM zones WHERE code = 'Z-NORM-01'), 'S-NORM-01', 'RACK', 4, 2000.000, 10.000000, 304.000, 0.320000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-NORM-01'), 'S-NORM-02', 'GROUND', 3, 5000.000, 25.000000, 0.000, 0.000000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-CHILL-01'), 'S-CHILL-01', 'RACK', 3, 1000.000, 5.000000, 103.000, 0.105000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-HAZ-01'), 'S-HAZ-01', 'RACK', 2, 800.000, 4.000000, 0.000, 0.000000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO products (sku, barcode, name, description, unit_weight_kg, unit_volume_m3, required_zone_type, min_stock_level, active, version, created_at, updated_at)
VALUES
    ('SKU-WATER-01', '5991000000011', 'Ásványvíz 1.5L', 'Szénsavmentes természetes ásványvíz', 1.520, 0.001600, 'NORMAL', 50, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-MILK-01', '5991000000028', 'Tej 2.8% 1L', 'Pasztőrözött UHT tej', 1.030, 0.001050, 'CHILLED', 30, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-CHEM-01', '5991000000035', 'Ipari tisztítószer 5L', 'Koncentrált zsíroldó tisztítószer', 5.400, 0.005500, 'HAZARDOUS', 10, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO lots (product_id, lot_number, expiration_date, created_at)
VALUES
    ((SELECT id FROM products WHERE sku = 'SKU-WATER-01'), 'LOT-WATER-2026-01', DATE '2027-06-30', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-MILK-01'), 'LOT-MILK-2026-01', DATE '2026-12-15', CURRENT_TIMESTAMP);

INSERT INTO inventory_items (shelf_id, lot_id, tier_level, quantity, reserved_quantity, status, received_at, version, updated_at)
VALUES
    ((SELECT id FROM shelves WHERE code = 'S-NORM-01'), (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-01'), 0, 200, 0, 'STORED', CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    ((SELECT id FROM shelves WHERE code = 'S-CHILL-01'), (SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-01'), 0, 100, 0, 'STORED', CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP);

INSERT INTO stock_movements (movement_type, lot_id, inventory_item_id, from_shelf_id, from_tier_level, to_shelf_id, to_tier_level, quantity, reason, task_id, delivery_order_id, performed_by, created_at)
VALUES
    ('INBOUND',
     (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-01'),
     (SELECT id FROM inventory_items WHERE lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-01') AND tier_level = 0),
     NULL, NULL,
     (SELECT id FROM shelves WHERE code = 'S-NORM-01'), 0,
     200, 'Kezdeti demó bevételezés', NULL, NULL,
     (SELECT id FROM users WHERE username = 'admin'),
     CURRENT_TIMESTAMP),
    ('INBOUND',
     (SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-01'),
     (SELECT id FROM inventory_items WHERE lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-01') AND tier_level = 0),
     NULL, NULL,
     (SELECT id FROM shelves WHERE code = 'S-CHILL-01'), 0,
     100, 'Kezdeti demó bevételezés', NULL, NULL,
     (SELECT id FROM users WHERE username = 'admin'),
     CURRENT_TIMESTAMP);
