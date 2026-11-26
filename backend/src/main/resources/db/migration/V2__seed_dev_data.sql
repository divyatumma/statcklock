-- Development seed data - DO NOT use in production
-- Admin password is 'admin123' BCrypt-hashed
-- User password is 'user123' BCrypt-hashed

INSERT INTO users (username, email, password_hash, role) VALUES
    ('admin', 'admin@stocklock.dev', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'ADMIN'),
    ('testuser', 'user@stocklock.dev', '$2a$10$8KzPH.xtsBcKxrFXNjQJ0eO7SLEj5PJD2.KL0qXaI0sN9.0LVS.S6', 'USER')
ON CONFLICT (username) DO NOTHING;

INSERT INTO products (sku, name, description, price, image_url, active) VALUES
    ('SKU-LAPTOP-001', 'ThinkPad X1 Carbon', 'Premium ultrabook with 14" display, Intel i7, 16GB RAM', 1299.99, 'https://placehold.co/400x300/1a1a2e/e0e0e0?text=ThinkPad+X1', true),
    ('SKU-PHONE-001', 'Pixel 9 Pro', 'Google flagship phone with advanced AI features', 999.00, 'https://placehold.co/400x300/1a1a2e/e0e0e0?text=Pixel+9+Pro', true),
    ('SKU-HEADPHONES-001', 'Sony WH-1000XM5', 'Industry-leading noise cancelling headphones', 349.99, 'https://placehold.co/400x300/1a1a2e/e0e0e0?text=Sony+XM5', true),
    ('SKU-MONITOR-001', 'LG UltraFine 5K', '27" 5K IPS display with Thunderbolt 3', 1299.00, 'https://placehold.co/400x300/1a1a2e/e0e0e0?text=LG+5K', true),
    ('SKU-KEYBOARD-001', 'Keychron Q1 Pro', 'Wireless mechanical keyboard with hot-swap', 199.00, 'https://placehold.co/400x300/1a1a2e/e0e0e0?text=Keychron+Q1', true),
    ('SKU-TABLET-001', 'iPad Pro M4', '13" Liquid Retina XDR, M4 chip', 1099.00, 'https://placehold.co/400x300/1a1a2e/e0e0e0?text=iPad+Pro', true),
    ('SKU-MOUSE-001', 'Logitech MX Master 3S', 'Advanced wireless mouse for productivity', 99.99, 'https://placehold.co/400x300/1a1a2e/e0e0e0?text=MX+Master', true),
    ('SKU-SSD-001', 'Samsung 990 Pro 2TB', 'PCIe 4.0 NVMe M.2 SSD', 179.99, 'https://placehold.co/400x300/1a1a2e/e0e0e0?text=990+Pro', true)
ON CONFLICT (sku) DO NOTHING;

-- Initialize inventory for all products
INSERT INTO inventory (product_id, total_quantity, available_quantity, reserved_quantity, sold_quantity)
SELECT id, 
    CASE 
        WHEN sku = 'SKU-LAPTOP-001' THEN 25
        WHEN sku = 'SKU-PHONE-001' THEN 50
        WHEN sku = 'SKU-HEADPHONES-001' THEN 100
        WHEN sku = 'SKU-MONITOR-001' THEN 15
        WHEN sku = 'SKU-KEYBOARD-001' THEN 75
        WHEN sku = 'SKU-TABLET-001' THEN 30
        WHEN sku = 'SKU-MOUSE-001' THEN 200
        WHEN sku = 'SKU-SSD-001' THEN 150
    END,
    CASE 
        WHEN sku = 'SKU-LAPTOP-001' THEN 25
        WHEN sku = 'SKU-PHONE-001' THEN 50
        WHEN sku = 'SKU-HEADPHONES-001' THEN 100
        WHEN sku = 'SKU-MONITOR-001' THEN 15
        WHEN sku = 'SKU-KEYBOARD-001' THEN 75
        WHEN sku = 'SKU-TABLET-001' THEN 30
        WHEN sku = 'SKU-MOUSE-001' THEN 200
        WHEN sku = 'SKU-SSD-001' THEN 150
    END,
    0, 0
FROM products
ON CONFLICT (product_id) DO NOTHING;
