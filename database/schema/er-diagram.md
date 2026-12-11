# Multi-Outlet ER Diagram (Aligned with V0001–V0038)

Version 2.1 — updated through Flyway migration `V0038__event_outbox.sql`. Column-level detail lives in `backend/src/main/resources/db/migration/`.

Diagrams show keys and the columns that drive relationships.

## Identity, outlets, settings

```mermaid
erDiagram
  users ||--o{ user_roles : has
  roles ||--o{ user_roles : grants
  users ||--o{ addresses : owns
  users ||--o{ consent_records : consents
  users ||--o{ refresh_tokens : holds
  users ||--o{ store_users : "staff of"
  users ||--o{ audit_logs : "acts in"
  stores ||--o{ store_users : employs
  stores ||--o{ store_service_areas : covers
  stores ||--o{ delivery_zones : "GeoJSON polygons (V0028)"
  stores ||--o{ store_operating_hours : "overrides hours"
  stores ||--o{ store_holidays : closes
  stores ||--o{ delivery_slots : offers
  stores ||--o{ store_settings : configures

  users { bigint id PK
          varchar user_type "CUSTOMER|STAFF"
          varchar phone UK
          varchar email UK
          varchar password_hash "staff only"
          boolean marketing_consent
          varchar status }
  roles { bigint id PK
          varchar code UK }
  stores { bigint id PK
           varchar code UK "OUT-001"
           decimal latitude "NULL = pending/not serviceable"
           decimal longitude
           decimal delivery_radius_km
           varchar operating_status "V0029"
           boolean location_confirmed "V0034"
           bool accepting_orders }
  delivery_zones { bigint id PK
                   bigint store_id FK
                   varchar name
                   json boundary_json
                   boolean is_active }
  store_users { bigint store_id PK,FK
                bigint user_id PK,FK }
  store_settings { bigint store_id FK "NULL = global"
                   varchar setting_key
                   json setting_value }
  otp_challenges { bigint id PK
                   varchar phone
                   varchar code_hash
                   datetime expires_at }
  consent_records { bigint id PK
                    bigint user_id FK
                    varchar consent_type
                    boolean granted }
  brand_settings { bigint id PK
                   varchar brand_name
                   varchar gstin "pending"
                   varchar fssai_number "pending" }
  audit_logs { bigint id PK
               bigint actor_id
               varchar action
               bigint store_id
               json before_json "V0035"
               json after_json "V0035" }
  email_verification_tokens { bigint id PK
                              bigint user_id FK
                              varchar token_hash UK
                              datetime expires_at }
  event_outbox { bigint id PK
                 varchar event_id UK
                 varchar event_type
                 varchar aggregate_type
                 varchar aggregate_id
                 varchar status "PENDING|PROCESSING|PROCESSED|FAILED|DEAD" }
```

## Catalogue, pricing, inventory

```mermaid
erDiagram
  categories ||--o{ categories : parent
  categories ||--o{ products : contains
  tax_classes ||--o{ products : taxes
  products ||--o{ product_images : shows
  products ||--o{ product_variants : "sold as"
  stores ||--o{ store_products : sells
  products ||--o{ store_products : "listed at"
  stores ||--o{ store_product_prices : prices
  product_variants ||--o{ store_product_prices : "priced per outlet"
  stores ||--o{ store_inventory : stocks
  products ||--o{ store_inventory : "SHARED pool"
  product_variants ||--o{ store_inventory : "PER_VARIANT"
  store_inventory ||--o{ stock_movements : logs
  store_inventory ||--o{ stock_reservations : holds
  stores ||--o{ product_imports : "import target"

  products { bigint id PK
             varchar sku UK
             varchar base_unit
             varchar stock_tracking "SHARED|PER_VARIANT" }
  product_variants { bigint id PK
                     varchar sku UK
                     decimal unit_quantity
                     decimal base_unit_quantity }
  store_products { bigint store_id PK,FK
                   bigint product_id PK,FK
                   boolean available }
  store_product_prices { bigint store_id FK
                         bigint variant_id FK
                         decimal selling_price
                         datetime effective_to "NULL = current" }
  store_inventory { bigint store_id FK
                    bigint product_id FK
                    bigint variant_id FK "NULL for SHARED"
                    decimal quantity_on_hand
                    decimal quantity_reserved
                    decimal low_stock_threshold }
  stock_movements { bigint inventory_id FK
                    varchar movement_type
                    decimal quantity_delta
                    varchar reason
                    bigint performed_by FK }
  stock_reservations { bigint inventory_id FK
                       bigint order_id FK
                       decimal quantity
                       varchar status "ACTIVE|CONSUMED|RELEASED|EXPIRED"
                       datetime expires_at }
```

## Shopping, orders, payments, delivery

```mermaid
erDiagram
  users ||--|| carts : has
  carts ||--o{ cart_items : contains
  carts ||--o{ cart_migrations : "preview/confirm"
  cart_migrations ||--o{ cart_migration_items : details
  users ||--|| wishlists : has
  wishlists ||--o{ wishlist_items : contains
  users ||--o{ orders : places
  stores ||--o{ orders : fulfils
  orders ||--o{ order_items : contains
  orders ||--o{ order_status_history : tracks
  orders ||--o{ stock_reservations : reserves
  coupons ||--o{ coupon_redemptions : redeemed
  orders ||--o| coupon_redemptions : uses
  orders ||--o{ payments : "paid by"
  payments ||--o{ payment_transactions : records
  orders ||--o{ refunds : refunds
  orders ||--o{ delivery_bookings : "delivered by"
  delivery_providers ||--o{ delivery_bookings : handles
  delivery_bookings ||--o{ delivery_events : emits
  orders ||--o{ support_tickets : about
  orders ||--o| order_delivery_feedback : "rated via (V0027)"
  support_tickets ||--o{ support_ticket_messages : thread
  support_tickets ||--o{ support_ticket_status_history : "status history (V0031)"
  users ||--o{ product_suggestions : "suggests (V0021)"
  users ||--o{ notifications : receives
  users ||--o{ device_tokens : registers
  users ||--o{ reviews : writes
  users ||--o{ consent_records : grants

  carts { bigint id PK
          bigint user_id UK,FK "NULL for guest carts (V0032)"
          varchar guest_token UK "V0032"
          bigint store_id FK "browsing outlet"
          bigint address_id FK }
  cart_items { bigint id PK
               bigint cart_id FK
               bigint variant_id FK
               decimal quantity }
  cart_migrations { bigint id PK
                    bigint cart_id FK
                    bigint from_store_id FK
                    bigint to_store_id FK
                    varchar status "PREVIEWED|CONFIRMED|CANCELLED|EXPIRED|SUPERSEDED"
                    json preview_json
                    varchar idempotency_key }
  cart_migration_items { bigint id PK
                         bigint migration_id FK
                         bigint variant_id FK
                         varchar action "RETAINED|UNAVAILABLE|QTY_REDUCED|REPRICED|REMOVED"
                         decimal old_unit_price
                         decimal new_unit_price }
  orders { bigint id PK
           varchar order_number UK
           bigint store_id FK "assigned outlet — exactly one"
           varchar status
           varchar payment_method "ONLINE|COD"
           decimal grand_total
           varchar idempotency_key }
  order_items { bigint order_id FK
                varchar product_name "snapshot"
                varchar variant_name "snapshot"
                decimal unit_price "snapshot"
                decimal discount_amount "snapshot"
                decimal quantity
                decimal packed_quantity
                varchar fulfilment_status }
  payments { bigint order_id FK
             varchar gateway_order_id UK
             varchar status }
  webhook_events { varchar source
                   varchar event_id "UK with source" }
  delivery_bookings { bigint order_id FK
                      bigint store_id FK
                      varchar provider_booking_id
                      varchar status }
  support_ticket_messages { bigint ticket_id FK
                            bigint sender_id FK
                            text body }
```

## Order status machine

```mermaid
stateDiagram-v2
  [*] --> PENDING_PAYMENT : online
  [*] --> CONFIRMED : COD
  PENDING_PAYMENT --> CONFIRMED : payment verified
  PENDING_PAYMENT --> PAYMENT_FAILED
  CONFIRMED --> PREPARING
  CONFIRMED --> REJECTED : outlet cannot fulfil
  PREPARING --> PACKED
  PACKED --> DELIVERY_REQUESTED
  DELIVERY_REQUESTED --> RIDER_ASSIGNED
  RIDER_ASSIGNED --> PICKED_UP
  PICKED_UP --> DELIVERED
  PICKED_UP --> DELIVERY_FAILED
  DELIVERY_FAILED --> RETURNED_TO_OUTLET
  DELIVERED --> COMPLETED
  CONFIRMED --> CANCELLED
  PREPARING --> CANCELLED
  PACKED --> CANCELLED
  CANCELLED --> REFUND_INITIATED : if paid online
  REJECTED --> REFUND_INITIATED
  RETURNED_TO_OUTLET --> REFUND_INITIATED
  REFUND_INITIATED --> REFUNDED
```

## Cart migration state machine

```mermaid
stateDiagram-v2
  [*] --> PREVIEWED : preview generated
  PREVIEWED --> CONFIRMED : customer confirms (idempotent)
  PREVIEWED --> CANCELLED : customer cancels / cart edited
  PREVIEWED --> EXPIRED : TTL elapsed
  PREVIEWED --> SUPERSEDED : newer preview replaces it
```
