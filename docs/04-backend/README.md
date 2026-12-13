# 04 — Backend Architecture

- **Framework**: Java 21, Spring Boot `4.1.3`, `spring.jpa.open-in-view=false`, `spring.jpa.hibernate.ddl-auto=validate`.
- **Base Package**: `com.farmers2customers` (`backend/src/main/java/com/farmers2customers/`).

## Modules
`auth`, `user`, `store`, `serviceability`, `geo`, `catalog`, `inventory`, `cart`, `order`, `payment`, `delivery`, `notification`, `support`, `suggestion`, `analytics`, `mcp`, `common` (`audit`, `config`, `error`, `event`, `scheduler`, `security`).

## Security & Filtering
- `SecurityConfig`: Stateless JWT (`JwtAuthenticationFilter`), `RateLimitFilter` (per-IP buckets honoring `X-Forwarded-For` only from `TrustedProxyMatcher`), CORS allow-list with `allowCredentials=true`.
- `UserStatusInterceptor` (`WebConfig`): Verifies user is active on each authenticated request.
- `GlobalExceptionHandler`: Standardizes all errors into `ErrorResponse` (`code`, `message`, `details`, `timestamp`, `requestId`).

## Scheduled Jobs & Reliability
- `SchedulerJobs`: Uses MySQL `GET_LOCK` on a dedicated JDBC connection for `expireStockReservations`, `reapStaleDeliveryAssignments`, `redispatchStuckOrders`, `dispatchDueNotifications`, `retryFailedWebhooks`, and `reconcileStalePayments`.
- `DeliveryService.handleWebhook`: Uses `WebhookDedupService.markProcessingFailed` in `REQUIRES_NEW` so failed webhook states persist even when the outer transaction rolls back.
