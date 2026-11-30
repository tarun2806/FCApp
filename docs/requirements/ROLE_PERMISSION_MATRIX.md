# Farmers2Customers — Role & Permission Matrix

**Version:** 1.0 · **Status:** Draft for approval
Enforcement is **backend-only** (Spring Security + `store_users` outlet scoping). Frontend navigation restrictions are cosmetic.

**Legend:** ✅ allowed · ❌ denied · 🟡 conditional (see notes) · — not applicable

Roles: `SUPER_ADMIN`, `BUSINESS_OWNER`, `OUTLET_MANAGER`, `INVENTORY_STAFF`, `ORDER_STAFF`, `SUPPORT_STAFF`, `FINANCE_STAFF`, `CUSTOMER`.

"Outlet scope" = data restricted to outlets in the user's `store_users` assignments. `SUPER_ADMIN` and `BUSINESS_OWNER` have all-outlet scope implicitly.

---

## 1. Customer-facing permissions

| Capability | CUSTOMER |
|---|---|
| Browse catalogue, discovery, cart, checkout, own orders, addresses, wishlist, support tickets, notifications | ✅ (own data only) |
| Admin endpoints (`/admin/**`) | ❌ |
| Other customers' data | ❌ |

## 2. Staff permission matrix

| Permission area | SUPER_ADMIN | BUSINESS_OWNER | OUTLET_MANAGER | INVENTORY_STAFF | ORDER_STAFF | SUPPORT_STAFF | FINANCE_STAFF |
|---|---|---|---|---|---|---|---|
| **Dashboard / reports** ||||||||
| Combined cross-outlet analytics | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | 🟡 payments only |
| Own-outlet reports | ✅ | ✅ | ✅ | 🟡 inventory reports | 🟡 order reports | ❌ | ❌ |
| **Catalogue** ||||||||
| Create/edit categories & products (central) | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Manage product images/variants | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Bulk import products | ✅ | ✅ | ❌ | 🟡 own outlet stock cols only | ❌ | ❌ | ❌ |
| **Outlet catalogue & pricing** ||||||||
| Set outlet availability flags | ✅ | ✅ | ✅ own outlet | ✅ own outlet | ❌ | ❌ | ❌ |
| Set outlet prices | ✅ | ✅ | ✅ own outlet | ❌ | ❌ | ❌ | ❌ |
| **Inventory** ||||||||
| View stock levels/movements | ✅ | ✅ | ✅ own outlet | ✅ own outlet | 🟡 read-only | ❌ | ❌ |
| Manual stock adjustments | ✅ | ✅ | ✅ own outlet | ✅ own outlet | ❌ | ❌ | ❌ |
| Low-stock alerts | ✅ | ✅ | ✅ | ✅ | ❌ | ❌ | ❌ |
| **Orders** ||||||||
| View orders | ✅ all | ✅ all | ✅ own outlet | 🟡 read-only | ✅ own outlet | ✅ (for tickets) | 🟡 payment status |
| Advance order status (prepare→pack→dispatch) | ✅ | ✅ | ✅ own outlet | ❌ | ✅ own outlet | ❌ | ❌ |
| Cancel orders | ✅ | ✅ | ✅ own outlet | ❌ | 🟡 request only | 🟡 request only | ❌ |
| Per-item fulfilment status / packed qty | ✅ | ✅ | ✅ | ❌ | ✅ | ❌ | ❌ |
| **Payments & refunds** ||||||||
| View payments/transactions | ✅ | ✅ | 🟡 COD totals only | ❌ | ❌ | ❌ | ✅ |
| Initiate refunds | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ✅ |
| Payment provider config | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | 🟡 view config |
| COD reconciliation | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ✅ |
| **Delivery** ||||||||
| Configure providers | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Book/cancel deliveries | ✅ | ✅ | ✅ own outlet | ❌ | 🟡 trigger only | ❌ | ❌ |
| **Customers** ||||||||
| View customer profiles/orders | ✅ | ✅ | 🟡 order context only | ❌ | 🟡 order context only | ✅ (support scope) | 🟡 payment context |
| Edit customer accounts | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Account deletion requests | ✅ | ✅ | ❌ | ❌ | ❌ | 🟡 process | ❌ |
| **Support** ||||||||
| Manage tickets | ✅ | ✅ | 🟡 own outlet orders | ❌ | ❌ | ✅ | ❌ |
| **Administration** ||||||||
| Manage staff accounts/roles | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Manage outlets (create/edit) | ✅ | ✅ | 🟡 own outlet settings | ❌ | ❌ | ❌ | ❌ |
| Operating hours/holidays | ✅ | ✅ | ✅ own outlet | ❌ | ❌ | ❌ | ❌ |
| Business settings (min order, delivery charges, COD rules, reservation TTL) | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Brand identity settings | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |
| Audit logs | ✅ | ✅ | 🟡 own outlet | ❌ | ❌ | ❌ | ❌ |
| Delivery provider enable/config | ✅ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |

## 3. Outlet scoping rules (critical)

1. Every `/admin/stores/{storeId}/**` endpoint must verify `store_users(user_id, store_id)` membership **in the backend** before executing.
2. `SUPER_ADMIN` and `BUSINESS_OWNER` bypass outlet checks (all outlets).
3. A staff member may hold multiple outlet assignments (`store_users` is many-to-many); requests must specify or be filtered to an authorised outlet.
4. List endpoints must filter by the caller's authorised outlets — never return another outlet's rows.
5. Denial returns 403 (authenticated) or 401 (unauthenticated); never leak existence of other outlets' data.
6. Frontend route guards hide unauthorised UI but are **not** a security boundary.

## 4. Permission implementation notes

- Roles are stored in `user_roles`/`roles`; outlet assignments in `store_users`.
- JWT carries user identity + roles; **outlet scope is re-checked against `store_users` per request** (or via short-lived cached membership) so revoked assignments take effect promptly.
- Fine-grained permissions may later be added as `role_permissions` rows; the matrix above is the launch baseline.
- Bootstrap: first `SUPER_ADMIN` created from environment variables at first start (FR-AUTH-006).
