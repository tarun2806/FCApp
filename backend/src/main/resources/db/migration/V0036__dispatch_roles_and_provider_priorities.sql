-- V0036: outlet-scoped RBAC roles + delivery dispatch waterfall priorities
--
-- 1. DISPATCHER and SUPPORT_AGENT are outlet-scoped staff roles: they may only
--    touch stores they are mapped to via store_users (enforced by
--    @outletGuard.canAccess). INSERT IGNORE keeps this idempotent.
INSERT IGNORE INTO roles (code, name, description) VALUES
('DISPATCHER','Dispatcher','Assigns and monitors outlet deliveries'),
('SUPPORT_AGENT','Support Agent','Handles customer support for assigned outlets');

-- 2. Deterministic dispatch waterfall order (lower priority value = tried
--    first): OWN_FLEET (10, seeded in V0014) -> SHIPROCKET_QUICK -> SHADOWFAX
--    -> PORTER_ENTERPRISE. Providers stay disabled until contracted; the
--    waterfall only considers is_active = 1 rows.
UPDATE delivery_providers SET priority = 20 WHERE code = 'SHIPROCKET_QUICK';
UPDATE delivery_providers SET priority = 30 WHERE code = 'SHADOWFAX';
UPDATE delivery_providers SET priority = 40 WHERE code = 'PORTER_ENTERPRISE';
