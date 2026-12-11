-- V6__seed_demo_data.sql
-- Rich realistic demo seed data for 'local' and 'dev' profiles (not executed in 'test' or 'prod')
-- Demo credentials (BCrypt strength 10):
--   admin        / Admin123!      (ADMIN,      active)
--   varga.eszter / Admin123!      (ADMIN,      active)
--   dispatcher   / Dispatcher123! (DISPATCHER, active)
--   nagy.petra   / Dispatcher123! (DISPATCHER, active)
--   worker       / Worker123!     (WORKER,     active)
--   toth.bence   / Worker123!     (WORKER,     active)
--   kiss.laszlo  / Worker123!     (WORKER,     active)
--   inaktiv.user / Worker123!     (WORKER,     INACTIVE - demonstrates disabled account rejection)

-- 1. Users
INSERT INTO users (username, password_hash, full_name, role, active, version, created_at, updated_at)
VALUES
    ('admin',        '$2a$10$vO8bIZtjyK2afcUVk9hzsOJlCz3dVpntvRZcxpdtomgeGaAJX/n/e', 'Rendszer Adminisztrátor', 'ADMIN',      TRUE,  0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('varga.eszter', '$2a$10$vO8bIZtjyK2afcUVk9hzsOJlCz3dVpntvRZcxpdtomgeGaAJX/n/e', 'Varga Eszter',            'ADMIN',      TRUE,  0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('dispatcher',   '$2a$10$imENimXnuo4IKJGBY1sDFuWqp5KC/mPISC8cE4R9VbbKD9plCfDYu', 'Központi Diszpécser',     'DISPATCHER', TRUE,  0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('nagy.petra',   '$2a$10$imENimXnuo4IKJGBY1sDFuWqp5KC/mPISC8cE4R9VbbKD9plCfDYu', 'Nagy Petra',              'DISPATCHER', TRUE,  0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('worker',       '$2a$10$B.z546avKMIqhlKJVC6iJ.q3QQPqw2PYgVk./RKqcmDq8YyivNaGW', 'Raktári Operátor',        'WORKER',     TRUE,  0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('toth.bence',   '$2a$10$B.z546avKMIqhlKJVC6iJ.q3QQPqw2PYgVk./RKqcmDq8YyivNaGW', 'Tóth Bence',              'WORKER',     TRUE,  0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('kiss.laszlo',  '$2a$10$B.z546avKMIqhlKJVC6iJ.q3QQPqw2PYgVk./RKqcmDq8YyivNaGW', 'Kiss László',             'WORKER',     TRUE,  0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('inaktiv.user', '$2a$10$B.z546avKMIqhlKJVC6iJ.q3QQPqw2PYgVk./RKqcmDq8YyivNaGW', 'Horváth Márton (Inaktív)','WORKER',     FALSE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

-- 2. Warehouses
INSERT INTO warehouses (code, name, address, active, created_at, updated_at)
VALUES
    ('WH-DEB-01', 'Debrecen Központi Raktár',     '4028 Debrecen, Kassai út 26.', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('WH-BP-02',  'Budapest Logisztikai Központ', '1239 Budapest, Európa utca 6.', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

-- 3. Zones (NORMAL, CHILLED, HAZARDOUS across both warehouses)
INSERT INTO zones (warehouse_id, code, name, zone_type, active, created_at, updated_at)
VALUES
    ((SELECT id FROM warehouses WHERE code = 'WH-DEB-01'), 'Z-NORM-01',  'Normál tárolózóna A',  'NORMAL',    TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM warehouses WHERE code = 'WH-DEB-01'), 'Z-CHILL-01', 'Hűtött tárolózóna',    'CHILLED',   TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM warehouses WHERE code = 'WH-DEB-01'), 'Z-HAZ-01',   'Veszélyes anyag zóna', 'HAZARDOUS', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM warehouses WHERE code = 'WH-BP-02'),  'Z-BP-NORM',  'Normál elosztó zóna',  'NORMAL',    TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM warehouses WHERE code = 'WH-BP-02'),  'Z-BP-CHILL', 'Frissáru hűtőzóna',    'CHILLED',   TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM warehouses WHERE code = 'WH-BP-02'),  'Z-BP-HAZ',   'Vegyi anyag tároló',   'HAZARDOUS', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

-- 4. Shelves (RACK & GROUND; mathematically exact current_weight_kg / current_volume_m3;
--    covers <70% green, 70-90% warning/primary, and >90% critical/danger utilization bands)
INSERT INTO shelves (zone_id, code, storage_type, max_tiers, max_weight_kg, max_volume_m3, current_weight_kg, current_volume_m3, active, version, created_at, updated_at)
VALUES
    ((SELECT id FROM zones WHERE code = 'Z-NORM-01'),  'S-NORM-01',    'RACK',   4, 1000.000, 10.000000, 734.000, 0.880000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-NORM-01'),  'S-NORM-02',    'GROUND', 3, 2000.000, 20.000000, 228.000, 0.240000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-NORM-01'),  'S-NORM-03',    'RACK',   3,  500.000,  5.000000,  49.500, 0.083000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-CHILL-01'), 'S-CHILL-01',   'RACK',   3,  200.000,  4.000000, 187.750, 0.200250, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-CHILL-01'), 'S-CHILL-02',   'RACK',   3,  400.000,  5.000000,  53.600, 0.068000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-HAZ-01'),   'S-HAZ-01',     'RACK',   2,  500.000,  4.000000, 446.000, 0.495000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-HAZ-01'),   'S-HAZ-02',     'RACK',   2,  100.000,  2.000000,   0.000, 0.000000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-BP-NORM'),  'S-BP-NORM-01', 'GROUND', 2, 1500.000, 15.000000, 304.000, 0.320000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-BP-CHILL'), 'S-BP-CHILL-01','RACK',   3,  300.000,  3.000000,  48.000, 0.060000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ((SELECT id FROM zones WHERE code = 'Z-BP-HAZ'),   'S-BP-HAZ-01',  'RACK',   2,  150.000,  2.000000, 142.500, 0.146000, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

-- 5. Products (12 products across NORMAL, CHILLED, HAZARDOUS with valid EAN-13 barcodes)
INSERT INTO products (sku, barcode, name, description, unit_weight_kg, unit_volume_m3, required_zone_type, min_stock_level, active, version, created_at, updated_at)
VALUES
    ('SKU-WATER-01',  '5991000000011', 'Ásványvíz 1.5L',              'Szénsavmentes természetes ásványvíz',     1.520, 0.001600, 'NORMAL',     50, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-MILK-01',   '5991000000028', 'Tej 2.8% 1L',                 'Pasztőrözött UHT tej',                    1.030, 0.001050, 'CHILLED',    30, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-CHEM-01',   '5991000000035', 'Ipari tisztítószer 5L',       'Koncentrált zsíroldó tisztítószer',       5.400, 0.005500, 'HAZARDOUS',  10, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-FLOUR-01',  '5991000000042', 'Finomliszt BL-55 1kg',        'Búza finomliszt pékárukhoz',              1.000, 0.001200, 'NORMAL',     80, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-PASTA-01',  '5991000000059', 'Durum spagetti 500g',         'Olasz típusú durum száraztészta',         0.520, 0.000800, 'NORMAL',     60, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-COFFEE-01', '5991000000066', 'Szemes kávé 1kg',             'Közepes pörkölésű arabica szemes kávé',   1.050, 0.002500, 'NORMAL',     40, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-OIL-01',    '5991000000073', 'Napraforgó étolaj 1L',        'Finomított napraforgó étolaj',            0.950, 0.001100, 'NORMAL',    100, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-YOGURT-01', '5991000000080', 'Natúr joghurt 450g',          'Élőflórás natúr joghurt hűtőláncba',      0.480, 0.000600, 'CHILLED',    40, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-CHEESE-01', '5991000000097', 'Trappista sajt 700g',         'Félkemény érlelt trappista sajt',         0.720, 0.000900, 'CHILLED',    25, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-BUTTER-01', '5991000000103', 'Teavaj 250g',                 '82% zsírtartalmú márkázott vaj',          0.260, 0.000350, 'CHILLED',    50, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-SOLV-01',   '5991000000110', 'Oldószer 10L (ADR)',          'Ipari festékoldószer ADR besorolással',   9.200, 0.011000, 'HAZARDOUS',  15, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('SKU-ACID-01',   '5991000000127', 'Vízkőoldó koncentrátum 2L',   'Savas ipari vízkőoldó folyadék',          2.300, 0.002400, 'HAZARDOUS',  20, TRUE, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

-- 6. Lots (future, non-perishable NULL, expiring soon, and expired for FEFO & scrap demos)
INSERT INTO lots (product_id, lot_number, expiration_date, created_at)
VALUES
    ((SELECT id FROM products WHERE sku = 'SKU-WATER-01'),  'LOT-WATER-2026-01',     DATE '2028-06-30', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-WATER-01'),  'LOT-WATER-2026-02',     DATE '2028-11-30', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-MILK-01'),   'LOT-MILK-2026-01',      DATE '2027-08-31', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-MILK-01'),   'LOT-MILK-2026-EXPIRED', DATE '2026-11-15', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-CHEM-01'),   'LOT-CHEM-2026-01',      NULL,              CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-FLOUR-01'),  'LOT-FLOUR-2026-01',     DATE '2027-10-15', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-PASTA-01'),  'LOT-PASTA-2026-01',     DATE '2028-03-31', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-COFFEE-01'), 'LOT-COFFEE-2026-01',    DATE '2027-09-30', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-OIL-01'),    'LOT-OIL-2026-01',       DATE '2027-12-31', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-YOGURT-01'), 'LOT-YOGURT-2026-SOON',  DATE '2026-12-18', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-YOGURT-01'), 'LOT-YOGURT-2026-FRESH', DATE '2027-04-15', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-CHEESE-01'), 'LOT-CHEESE-2026-01',    DATE '2027-05-20', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-BUTTER-01'), 'LOT-BUTTER-2026-BLOCK', DATE '2027-02-28', CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-SOLV-01'),   'LOT-SOLV-2026-01',      NULL,              CURRENT_TIMESTAMP),
    ((SELECT id FROM products WHERE sku = 'SKU-ACID-01'),   'LOT-ACID-2026-EXP',     DATE '2026-11-20', CURRENT_TIMESTAMP);

-- 7. Inventory Items (quantities & reserved_quantity match shelves & active reservations exactly)
INSERT INTO inventory_items (shelf_id, lot_id, tier_level, quantity, reserved_quantity, status, received_at, version, updated_at)
VALUES
    -- S-NORM-01 (734.000 kg, 0.880000 m3)
    ((SELECT id FROM shelves WHERE code = 'S-NORM-01'), (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-01'),     0, 200, 40, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    ((SELECT id FROM shelves WHERE code = 'S-NORM-01'), (SELECT id FROM lots WHERE lot_number = 'LOT-FLOUR-2026-01'),     1, 300,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    ((SELECT id FROM shelves WHERE code = 'S-NORM-01'), (SELECT id FROM lots WHERE lot_number = 'LOT-PASTA-2026-01'),     2, 250, 25, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    -- S-NORM-02 (228.000 kg, 0.240000 m3)
    ((SELECT id FROM shelves WHERE code = 'S-NORM-02'), (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-02'),     0, 150,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    -- S-NORM-03 (49.500 kg, 0.083000 m3) - low stock items (SKU-COFFEE-01: 20 < 40, SKU-OIL-01: 30 < 100)
    ((SELECT id FROM shelves WHERE code = 'S-NORM-03'), (SELECT id FROM lots WHERE lot_number = 'LOT-COFFEE-2026-01'),    0,  20,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    ((SELECT id FROM shelves WHERE code = 'S-NORM-03'), (SELECT id FROM lots WHERE lot_number = 'LOT-OIL-2026-01'),       1,  30,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    -- S-CHILL-01 (187.750 kg, 0.200250 m3 -> 94% critical!) - includes near-expiry & expired lots
    ((SELECT id FROM shelves WHERE code = 'S-CHILL-01'),(SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-01'),      0, 120, 20, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    ((SELECT id FROM shelves WHERE code = 'S-CHILL-01'),(SELECT id FROM lots WHERE lot_number = 'LOT-YOGURT-2026-SOON'),  1,  80,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    ((SELECT id FROM shelves WHERE code = 'S-CHILL-01'),(SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-EXPIRED'), 2,  25,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    -- S-CHILL-02 (53.600 kg, 0.068000 m3) - includes BLOCKED lot for quarantine demo
    ((SELECT id FROM shelves WHERE code = 'S-CHILL-02'),(SELECT id FROM lots WHERE lot_number = 'LOT-CHEESE-2026-01'),    0,  60,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    ((SELECT id FROM shelves WHERE code = 'S-CHILL-02'),(SELECT id FROM lots WHERE lot_number = 'LOT-BUTTER-2026-BLOCK'), 1,  40,  0, 'BLOCKED', CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    -- S-HAZ-01 (446.000 kg, 0.495000 m3 -> 89%)
    ((SELECT id FROM shelves WHERE code = 'S-HAZ-01'),  (SELECT id FROM lots WHERE lot_number = 'LOT-CHEM-2026-01'),      0,  40,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    ((SELECT id FROM shelves WHERE code = 'S-HAZ-01'),  (SELECT id FROM lots WHERE lot_number = 'LOT-SOLV-2026-01'),      1,  25,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    -- S-BP-NORM-01 (304.000 kg, 0.320000 m3)
    ((SELECT id FROM shelves WHERE code = 'S-BP-NORM-01'),(SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-02'),   0, 200,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    -- S-BP-CHILL-01 (48.000 kg, 0.060000 m3)
    ((SELECT id FROM shelves WHERE code = 'S-BP-CHILL-01'),(SELECT id FROM lots WHERE lot_number = 'LOT-YOGURT-2026-FRESH'), 0, 100, 0, 'STORED', CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    -- S-BP-HAZ-01 (142.500 kg, 0.146000 m3 -> 95% critical!) - includes expired hazardous lot
    ((SELECT id FROM shelves WHERE code = 'S-BP-HAZ-01'),(SELECT id FROM lots WHERE lot_number = 'LOT-CHEM-2026-01'),     0,  20,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP),
    ((SELECT id FROM shelves WHERE code = 'S-BP-HAZ-01'),(SELECT id FROM lots WHERE lot_number = 'LOT-ACID-2026-EXP'),    1,  15,  0, 'STORED',  CURRENT_TIMESTAMP, 0, CURRENT_TIMESTAMP);

-- 8. Delivery Orders (IN_PICKING, SHIPPED, OPEN)
INSERT INTO delivery_orders (do_number, customer_name, status, due_date, created_by, version, created_at, updated_at)
VALUES
    ('DO-2026-0001', 'Alföld Élelmiszer Kft.',  'IN_PICKING', DATE '2026-12-12', (SELECT id FROM users WHERE username = 'dispatcher'), 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('DO-2026-0002', 'Hajdú Pékáru Zrt.',       'SHIPPED',    DATE '2026-12-05', (SELECT id FROM users WHERE username = 'nagy.petra'), 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('DO-2026-0003', 'Tisza Gasztro Kft.',      'OPEN',       DATE '2026-12-20', (SELECT id FROM users WHERE username = 'dispatcher'), 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO delivery_order_lines (delivery_order_id, line_no, product_id, requested_lot_id, quantity, picked_quantity)
VALUES
    ((SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0001'), 1, (SELECT id FROM products WHERE sku = 'SKU-WATER-01'),  NULL, 40,  0),
    ((SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0001'), 2, (SELECT id FROM products WHERE sku = 'SKU-MILK-01'),   NULL, 20,  0),
    ((SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0002'), 1, (SELECT id FROM products WHERE sku = 'SKU-FLOUR-01'),  NULL, 30, 30),
    ((SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0003'), 1, (SELECT id FROM products WHERE sku = 'SKU-CHEESE-01'), NULL, 15,  0);

-- 9. Tasks (PENDING, IN_PROGRESS, COMPLETED across PICKING, TRANSFER, PUTAWAY)
INSERT INTO tasks (task_type, status, priority, delivery_order_id, created_by, assigned_to, note, cancel_reason, created_at, started_at, completed_at, cancelled_at, version)
VALUES
    ('PICKING',  'PENDING',     1, (SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0001'),
     (SELECT id FROM users WHERE username = 'dispatcher'), (SELECT id FROM users WHERE username = 'worker'),
     'DO-2026-0001 ásványvíz kigyűjtés (S-NORM-01)', NULL, CURRENT_TIMESTAMP, NULL, NULL, NULL, 0),
    ('PICKING',  'IN_PROGRESS', 2, (SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0001'),
     (SELECT id FROM users WHERE username = 'dispatcher'), (SELECT id FROM users WHERE username = 'worker'),
     'DO-2026-0001 hűtött tej kigyűjtés (S-CHILL-01)', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, NULL, NULL, 0),
    ('TRANSFER', 'PENDING',     3, NULL,
     (SELECT id FROM users WHERE username = 'nagy.petra'), (SELECT id FROM users WHERE username = 'toth.bence'),
     'Tészta áthelyezés tömbtárolóra (S-NORM-01 -> S-NORM-02)', NULL, CURRENT_TIMESTAMP, NULL, NULL, NULL, 0),
    ('PUTAWAY',  'PENDING',     2, NULL,
     (SELECT id FROM users WHERE username = 'dispatcher'), (SELECT id FROM users WHERE username = 'worker'),
     'Beérkezett ásványvíz betárolása (S-NORM-02)', NULL, CURRENT_TIMESTAMP, NULL, NULL, NULL, 0),
    ('PICKING',  'COMPLETED',   1, (SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0002'),
     (SELECT id FROM users WHERE username = 'nagy.petra'), (SELECT id FROM users WHERE username = 'kiss.laszlo'),
     'DO-2026-0002 finomliszt kigyűjtés lezárva', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, NULL, 0);

-- 10. Task Lines
INSERT INTO task_lines (task_id, line_no, lot_id, source_item_id, source_shelf_id, source_tier_level, target_shelf_id, target_tier_level, delivery_order_line_id, quantity, confirmed_quantity)
VALUES
    -- Task 1: PICKING 40 water from S-NORM-01 tier 0
    ((SELECT id FROM tasks WHERE note = 'DO-2026-0001 ásványvíz kigyűjtés (S-NORM-01)'), 1,
     (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-01'),
     (SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-NORM-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-01') AND tier_level = 0),
     (SELECT id FROM shelves WHERE code = 'S-NORM-01'), 0, NULL, NULL,
     (SELECT id FROM delivery_order_lines WHERE delivery_order_id = (SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0001') AND line_no = 1),
     40, 0),
    -- Task 2: PICKING 20 milk from S-CHILL-01 tier 0
    ((SELECT id FROM tasks WHERE note = 'DO-2026-0001 hűtött tej kigyűjtés (S-CHILL-01)'), 1,
     (SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-01'),
     (SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-CHILL-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-01') AND tier_level = 0),
     (SELECT id FROM shelves WHERE code = 'S-CHILL-01'), 0, NULL, NULL,
     (SELECT id FROM delivery_order_lines WHERE delivery_order_id = (SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0001') AND line_no = 2),
     20, 0),
    -- Task 3: TRANSFER 25 pasta from S-NORM-01 tier 2 -> S-NORM-02 tier 1
    ((SELECT id FROM tasks WHERE note = 'Tészta áthelyezés tömbtárolóra (S-NORM-01 -> S-NORM-02)'), 1,
     (SELECT id FROM lots WHERE lot_number = 'LOT-PASTA-2026-01'),
     (SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-NORM-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-PASTA-2026-01') AND tier_level = 2),
     (SELECT id FROM shelves WHERE code = 'S-NORM-01'), 2,
     (SELECT id FROM shelves WHERE code = 'S-NORM-02'), 1,
     NULL, 25, 0),
    -- Task 4: PUTAWAY 15 water to S-NORM-02 tier 1
    ((SELECT id FROM tasks WHERE note = 'Beérkezett ásványvíz betárolása (S-NORM-02)'), 1,
     (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-02'),
     NULL, NULL, NULL,
     (SELECT id FROM shelves WHERE code = 'S-NORM-02'), 1,
     NULL, 15, 0),
    -- Task 5: COMPLETED PICKING 30 flour from S-NORM-01 tier 1
    ((SELECT id FROM tasks WHERE note = 'DO-2026-0002 finomliszt kigyűjtés lezárva'), 1,
     (SELECT id FROM lots WHERE lot_number = 'LOT-FLOUR-2026-01'),
     (SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-NORM-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-FLOUR-2026-01') AND tier_level = 1),
     (SELECT id FROM shelves WHERE code = 'S-NORM-01'), 1, NULL, NULL,
     (SELECT id FROM delivery_order_lines WHERE delivery_order_id = (SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0002') AND line_no = 1),
     30, 30);

-- 11. Stock Reservations (ACTIVE reservations use far-future expires_at so demo tasks remain executable)
INSERT INTO stock_reservations (inventory_item_id, task_line_id, delivery_order_line_id, reservation_type, quantity, status, expires_at, created_by, created_at, closed_at)
VALUES
    -- Active PICKING reservation: 40 water on S-NORM-01
    ((SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-NORM-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-01') AND tier_level = 0),
     (SELECT id FROM task_lines WHERE task_id = (SELECT id FROM tasks WHERE note = 'DO-2026-0001 ásványvíz kigyűjtés (S-NORM-01)') AND line_no = 1),
     (SELECT id FROM delivery_order_lines WHERE delivery_order_id = (SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0001') AND line_no = 1),
     'PICKING', 40, 'ACTIVE', TIMESTAMP '2028-12-31 23:59:59',
     (SELECT id FROM users WHERE username = 'dispatcher'), CURRENT_TIMESTAMP, NULL),
    -- Active PICKING reservation: 20 milk on S-CHILL-01
    ((SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-CHILL-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-01') AND tier_level = 0),
     (SELECT id FROM task_lines WHERE task_id = (SELECT id FROM tasks WHERE note = 'DO-2026-0001 hűtött tej kigyűjtés (S-CHILL-01)') AND line_no = 1),
     (SELECT id FROM delivery_order_lines WHERE delivery_order_id = (SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0001') AND line_no = 2),
     'PICKING', 20, 'ACTIVE', TIMESTAMP '2028-12-31 23:59:59',
     (SELECT id FROM users WHERE username = 'dispatcher'), CURRENT_TIMESTAMP, NULL),
    -- Active TRANSFER reservation: 25 pasta on S-NORM-01
    ((SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-NORM-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-PASTA-2026-01') AND tier_level = 2),
     (SELECT id FROM task_lines WHERE task_id = (SELECT id FROM tasks WHERE note = 'Tészta áthelyezés tömbtárolóra (S-NORM-01 -> S-NORM-02)') AND line_no = 1),
     NULL,
     'TRANSFER', 25, 'ACTIVE', TIMESTAMP '2028-12-31 23:59:59',
     (SELECT id FROM users WHERE username = 'nagy.petra'), CURRENT_TIMESTAMP, NULL),
    -- Consumed PICKING reservation for completed Task 5
    ((SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-NORM-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-FLOUR-2026-01') AND tier_level = 1),
     (SELECT id FROM task_lines WHERE task_id = (SELECT id FROM tasks WHERE note = 'DO-2026-0002 finomliszt kigyűjtés lezárva') AND line_no = 1),
     (SELECT id FROM delivery_order_lines WHERE delivery_order_id = (SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0002') AND line_no = 1),
     'PICKING', 30, 'CONSUMED', TIMESTAMP '2026-12-05 18:00:00',
     (SELECT id FROM users WHERE username = 'nagy.petra'), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

-- 12. Historical Stock Movements (INBOUND, TRANSFER, PICKING, SCRAP)
INSERT INTO stock_movements (movement_type, lot_id, inventory_item_id, from_shelf_id, from_tier_level, to_shelf_id, to_tier_level, quantity, reason, task_id, delivery_order_id, performed_by, created_at)
VALUES
    ('INBOUND',
     (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-01'),
     (SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-NORM-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-01') AND tier_level = 0),
     NULL, NULL,
     (SELECT id FROM shelves WHERE code = 'S-NORM-01'), 0,
     200, 'Kezdeti beszállítói bevételezés', NULL, NULL,
     (SELECT id FROM users WHERE username = 'admin'), CURRENT_TIMESTAMP),
    ('INBOUND',
     (SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-01'),
     (SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-CHILL-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-01') AND tier_level = 0),
     NULL, NULL,
     (SELECT id FROM shelves WHERE code = 'S-CHILL-01'), 0,
     120, 'Hűtőláncos tej bevételezés', NULL, NULL,
     (SELECT id FROM users WHERE username = 'worker'), CURRENT_TIMESTAMP),
    ('INBOUND',
     (SELECT id FROM lots WHERE lot_number = 'LOT-CHEM-2026-01'),
     (SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-HAZ-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-CHEM-2026-01') AND tier_level = 0),
     NULL, NULL,
     (SELECT id FROM shelves WHERE code = 'S-HAZ-01'), 0,
     40, 'Veszélyes anyag ADR átvétel', NULL, NULL,
     (SELECT id FROM users WHERE username = 'toth.bence'), CURRENT_TIMESTAMP),
    ('TRANSFER',
     (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-02'),
     (SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-NORM-02') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-WATER-2026-02') AND tier_level = 0),
     (SELECT id FROM shelves WHERE code = 'S-NORM-01'), 0,
     (SELECT id FROM shelves WHERE code = 'S-NORM-02'), 0,
     150, 'Polc tehermentesítés földi tömbtárolóra', NULL, NULL,
     (SELECT id FROM users WHERE username = 'worker'), CURRENT_TIMESTAMP),
    ('PICKING',
     (SELECT id FROM lots WHERE lot_number = 'LOT-FLOUR-2026-01'),
     (SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-NORM-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-FLOUR-2026-01') AND tier_level = 1),
     (SELECT id FROM shelves WHERE code = 'S-NORM-01'), 1,
     NULL, NULL,
     30, 'DO-2026-0002 vevői komissiózás',
     (SELECT id FROM tasks WHERE note = 'DO-2026-0002 finomliszt kigyűjtés lezárva'),
     (SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0002'),
     (SELECT id FROM users WHERE username = 'kiss.laszlo'), CURRENT_TIMESTAMP),
    ('SCRAP',
     (SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-EXPIRED'),
     (SELECT id FROM inventory_items WHERE shelf_id = (SELECT id FROM shelves WHERE code = 'S-CHILL-01') AND lot_id = (SELECT id FROM lots WHERE lot_number = 'LOT-MILK-2026-EXPIRED') AND tier_level = 2),
     (SELECT id FROM shelves WHERE code = 'S-CHILL-01'), 2,
     NULL, NULL,
     5, 'Sérült csomagolás minőségellenőrzéskor selejtezve', NULL, NULL,
     (SELECT id FROM users WHERE username = 'dispatcher'), CURRENT_TIMESTAMP);

-- 13. Historical Audit Events
INSERT INTO audit_events (entity_type, entity_id, action, details, performed_by, created_at)
VALUES
    ('WAREHOUSE',      (SELECT id FROM warehouses WHERE code = 'WH-DEB-01'),        'CREATED',   'code=WH-DEB-01, name=Debrecen Központi Raktár', (SELECT id FROM users WHERE username = 'admin'),      CURRENT_TIMESTAMP),
    ('WAREHOUSE',      (SELECT id FROM warehouses WHERE code = 'WH-BP-02'),         'CREATED',   'code=WH-BP-02, name=Budapest Logisztikai Központ', (SELECT id FROM users WHERE username = 'varga.eszter'), CURRENT_TIMESTAMP),
    ('PRODUCT',        (SELECT id FROM products WHERE sku = 'SKU-WATER-01'),        'CREATED',   'sku=SKU-WATER-01, zone=NORMAL',                  (SELECT id FROM users WHERE username = 'admin'),      CURRENT_TIMESTAMP),
    ('DELIVERY_ORDER', (SELECT id FROM delivery_orders WHERE do_number = 'DO-2026-0001'), 'CREATED', 'doNumber=DO-2026-0001, customer=Alföld Élelmiszer Kft.', (SELECT id FROM users WHERE username = 'dispatcher'), CURRENT_TIMESTAMP),
    ('TASK',           (SELECT id FROM tasks WHERE note = 'DO-2026-0002 finomliszt kigyűjtés lezárva'), 'COMPLETED', 'taskType=PICKING, worker=kiss.laszlo', (SELECT id FROM users WHERE username = 'kiss.laszlo'), CURRENT_TIMESTAMP),
    ('AUTH',           (SELECT id FROM users WHERE username = 'admin'),             'LOGIN',     'username=admin, role=ADMIN',                     (SELECT id FROM users WHERE username = 'admin'),      CURRENT_TIMESTAMP);
