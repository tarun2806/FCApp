-- Reference data: system roles.
INSERT INTO roles (code, name, description) VALUES
('SUPER_ADMIN','Super Admin','Full platform administration'),
('BUSINESS_OWNER','Business Owner','Owns the business; manages outlets and catalogue'),
('OUTLET_MANAGER','Outlet Manager','Manages a single outlet's operations'),
('ORDER_STAFF','Order Staff','Processes orders'),
('INVENTORY_STAFF','Inventory Staff','Manages stock and availability'),
('SUPPORT_STAFF','Support Staff','Handles customer support'),
('FINANCE_STAFF','Finance Staff','Handles payments, refunds and reconciliation'),
('CUSTOMER','Customer','End customer')
ON DUPLICATE KEY UPDATE name = VALUES(name), description = VALUES(description);
