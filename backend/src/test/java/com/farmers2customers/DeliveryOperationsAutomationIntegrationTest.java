package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.auth.service.LoggingOtpSender;
import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.entity.StoreInventory;
import com.farmers2customers.catalog.entity.StoreProduct;
import com.farmers2customers.catalog.entity.StoreProductPrice;
import com.farmers2customers.catalog.repository.CategoryRepository;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.repository.StoreInventoryRepository;
import com.farmers2customers.catalog.repository.StoreProductPriceRepository;
import com.farmers2customers.catalog.repository.StoreProductRepository;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.delivery.entity.DeliveryBooking;
import com.farmers2customers.delivery.entity.DeliveryProvider;
import com.farmers2customers.delivery.repository.DeliveryBookingRepository;
import com.farmers2customers.delivery.repository.DeliveryEventRepository;
import com.farmers2customers.delivery.repository.DeliveryProviderRepository;
import com.farmers2customers.delivery.service.DeliveryDispatchService;
import com.farmers2customers.delivery.service.DeliveryOperationsService;
import com.farmers2customers.delivery.service.DeliveryService;
import com.farmers2customers.notification.entity.Notification;
import com.farmers2customers.notification.repository.NotificationRepository;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.OrderOpsAlert;
import com.farmers2customers.order.repository.OrderOpsAlertRepository;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.service.AdminOrderService;
import com.farmers2customers.store.entity.DeliverySlot;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreOperatingHour;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.DeliverySlotRepository;
import com.farmers2customers.store.repository.StoreHolidayRepository;
import com.farmers2customers.store.repository.StoreOperatingHoursRepository;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.store.service.OutletScheduleService;
import com.farmers2customers.store.service.StoreManagementService;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Phase-4 delivery operations (DEL-21/22/26/27/28/29/30). Scheduler jobs are
 * exercised by direct service calls; the outbox relay is disabled so order
 * transitions never auto-dispatch — dispatch is invoked explicitly.
 */
@SpringBootTest(properties = {"f2c.security.rate-limit-enabled=false",
        "f2c.delivery.delay-grace-minutes=0",
        "f2c.events.outbox.enabled=false",
        "f2c.jobs.initial-delay-ms=3600000",
        "f2c.jobs.delivery-dispatch-delay-ms=3600000",
        "f2c.jobs.delivery-ops-delay-ms=3600000",
        "f2c.jobs.outlet-schedule-delay-ms=3600000",
        "f2c.jobs.order-ops-delay-ms=3600000",
        "f2c.jobs.inventory-automation-delay-ms=3600000"})
@AutoConfigureMockMvc
@Testcontainers
class DeliveryOperationsAutomationIntegrationTest {

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private StoreSettingRepository settingRepository;
    @Autowired private StoreUserRepository storeUserRepository;
    @Autowired private StoreProductRepository storeProductRepository;
    @Autowired private StoreProductPriceRepository priceRepository;
    @Autowired private StoreInventoryRepository inventoryRepository;
    @Autowired private StoreOperatingHoursRepository hoursRepository;
    @Autowired private StoreHolidayRepository holidayRepository;
    @Autowired private DeliverySlotRepository slotRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private OrderOpsAlertRepository alertRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private DeliveryProviderRepository providerRepository;
    @Autowired private DeliveryBookingRepository bookingRepository;
    @Autowired private DeliveryEventRepository eventRepository;
    @Autowired private OutletScheduleService outletScheduleService;
    @Autowired private StoreManagementService storeManagementService;
    @Autowired private DeliveryDispatchService dispatchService;
    @Autowired private DeliveryOperationsService operationsService;
    @Autowired private DeliveryService deliveryService;
    @Autowired private AdminOrderService adminOrderService;

    private static int counter = 0;
    private static int storeSeq = 0;
    private static final String H = "Authorization";

    // ---------- fixtures ----------

    private String customerToken(String phone) throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\"}")).andExpect(status().isOk());
        String code = otpSender.lastCodeFor(phone);
        MvcResult r = mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private User outletStaff(Long storeId) {
        String email = "delops" + (++counter) + "@test.local";
        User u = userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"),
                "Outlet Staff", "OUTLET_MANAGER");
        storeUserRepository.save(new StoreUser(storeId, u.getId(), true));
        return u;
    }

    private Store activeStore(String code) {
        double la = 12.9000 + (++storeSeq) * 0.01;
        double ln = 77.6000 + storeSeq * 0.01;
        Store s = Store.create(code, "Outlet " + code, "Bengaluru");
        s.setLatitude(BigDecimal.valueOf(la));
        s.setLongitude(BigDecimal.valueOf(ln));
        s.setLocationConfirmed(true);
        s.setStatus(Store.Status.ACTIVE);
        s.setAcceptsOrders(true);
        Store saved = storeRepository.save(s);
        settingRepository.save(StoreSetting.of(saved.getId(), "delivery_radius_km", "10"));
        settingRepository.save(StoreSetting.of(saved.getId(), "delivery_fee", "30"));
        return saved;
    }

    private long offerVariant(Store store) {
        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "dop" + (++counter);
        Product p = Product.create("SKU-" + tag, "slug-" + tag, "Item " + tag, catId, "KG");
        p.setTrackByVariant(true);
        productRepository.save(p);
        ProductVariant v = variantRepository.save(ProductVariant.create(p.getId(), "1 kg", "VS-" + tag));
        v.setUnit("KG");
        v.setUnitQuantity(BigDecimal.ONE);
        v.setBaseUnitQuantity(BigDecimal.ONE);
        variantRepository.save(v);
        StoreProduct sp = StoreProduct.of(store.getId(), p.getId(), v.getId());
        sp.setOffered(true);
        sp.setAvailabilityStatus("IN_STOCK");
        storeProductRepository.save(sp);
        priceRepository.save(StoreProductPrice.of(store.getId(), p.getId(), v.getId(),
                new BigDecimal("50.00"), null, LocalDate.now().minusDays(1), null));
        StoreInventory inv = StoreInventory.of(store.getId(), p.getId(), v.getId());
        inv.setQuantityOnHand(new BigDecimal("10"));
        inv.setLowStockThreshold(BigDecimal.ONE);
        inventoryRepository.save(inv);
        return v.getId();
    }

    private long createAddress(String token, String phone, Store s) throws Exception {
        String mobile = phone.replaceAll("\\D", "");
        if (mobile.length() > 10) mobile = mobile.substring(mobile.length() - 10);
        MvcResult r = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\"" + mobile
                                + "\",\"line1\":\"1 St\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                                + "\"pincode\":\"560102\",\"latitude\":" + s.getLatitude()
                                + ",\"longitude\":" + s.getLongitude() + "}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    /** Places a COD order for an explicit store/variant; returns the persisted Order. */
    private Order placeOrder(String phone, Store s, long variantId, Long slotId) throws Exception {
        String token = customerToken(phone);
        long addressId = createAddress(token, phone, s);
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());
        String body = "{\"addressId\":" + addressId + ",\"paymentMethod\":\"COD\""
                + (slotId == null ? ",\"deliveryMode\":\"ON_DEMAND\""
                        : ",\"deliveryMode\":\"SCHEDULED\",\"slotId\":" + slotId) + "}";
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "dop-" + (++counter))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        return orderRepository.findAll().stream()
                .filter(o -> o.getStoreId().equals(s.getId()))
                .max(java.util.Comparator.comparing(Order::getId)).orElseThrow();
    }

    private Order placeCodOrder(String phone) throws Exception {
        Store s = activeStore("DOP-" + (++counter));
        long variantId = offerVariant(s);
        return placeOrder(phone, s, variantId, null);
    }

    private DeliveryBooking bookingFor(Order o, Long providerId, String status) {
        DeliveryBooking b = DeliveryBooking.of(o.getId(), providerId, o.getStoreId(),
                o.getAddressSnapshot(), BigDecimal.ZERO);
        b.setStatus(status);
        return bookingRepository.save(b);
    }

    private DeliveryProvider ownFleet() {
        return providerRepository.findByCode("OWN_FLEET").orElseThrow();
    }

    private DeliveryProvider shiprocket() {
        return providerRepository.findByCode("SHIPROCKET_QUICK").orElseThrow();
    }

    private void enableOwnFleet(String configJson) {
        DeliveryProvider p = ownFleet();
        p.setActive(true);
        if (configJson != null) {
            p.setConfigJson(configJson);
        }
        providerRepository.save(p);
    }

    private void transitionToPacked(Order o, Long staffUserId) {
        adminOrderService.transition(o.getStoreId(), o.getId(), "CONFIRMED", null, staffUserId);
        adminOrderService.transition(o.getStoreId(), o.getId(), "PICKING", null, staffUserId);
        adminOrderService.transition(o.getStoreId(), o.getId(), "PACKED", null, staffUserId);
    }

    private List<Notification> notificationsFor(Long userId) {
        return notificationRepository
                .findByUserIdOrderByCreatedAtDesc(userId, Pageable.ofSize(50)).getContent();
    }

    private int todayDow() {
        return LocalDate.now(KOLKATA).getDayOfWeek().getValue() % 7;
    }

    /** Hours row guaranteed "open now" — avoids overnight wrap and the 23:59 edge. */
    private StoreOperatingHour openNowHour(Long storeId) {
        LocalTime t = LocalTime.now(KOLKATA);
        LocalTime open, close;
        if (t.isBefore(LocalTime.of(1, 0))) {
            open = LocalTime.MIDNIGHT;
            close = t.plusHours(1);
        } else if (t.isAfter(LocalTime.of(22, 0))) {
            open = t.minusHours(1);
            close = LocalTime.of(23, 59, 59);
        } else {
            open = t.minusHours(1);
            close = t.plusHours(1);
        }
        return StoreOperatingHour.of(storeId, todayDow(), open, close, false);
    }


    // ---------- DEL-21: scheduled open/close ----------

    @Test
    void scheduleSweep_opensOptedInOutletAtOpenHours() {
        Store s = activeStore("SCH-" + (++counter));
        s.setAcceptsOrders(false);
        s.setOperatingSource(null);
        storeRepository.save(s);
        settingRepository.save(StoreSetting.of(s.getId(), "auto_schedule", "true"));
        hoursRepository.save(openNowHour(s.getId()));
        User staff = outletStaff(s.getId());

        int changed = outletScheduleService.sweepOperatingSchedule();

        assertThat(changed).isGreaterThanOrEqualTo(1);
        Store after = storeRepository.findById(s.getId()).orElseThrow();
        assertThat(after.isAcceptsOrders()).isTrue();
        assertThat(after.getOperatingSource()).isEqualTo("SCHEDULE");
        assertThat(after.getOfflineReason()).isNull();
        assertThat(notificationsFor(staff.getId()))
                .anySatisfy(n -> assertThat(n.getType()).isEqualTo("STORE_OPEN"));
    }

    @Test
    void scheduleSweep_closesOptedInOutletOutsideHours() {
        Store s = activeStore("SCH-" + (++counter));
        settingRepository.save(StoreSetting.of(s.getId(), "auto_schedule", "true"));
        hoursRepository.save(StoreOperatingHour.of(s.getId(), todayDow(), LocalTime.of(9, 0), LocalTime.of(17, 0), true)); // closed all day
        User staff = outletStaff(s.getId());

        outletScheduleService.sweepOperatingSchedule();

        Store after = storeRepository.findById(s.getId()).orElseThrow();
        assertThat(after.isAcceptsOrders()).isFalse();
        assertThat(after.getOperatingSource()).isEqualTo("SCHEDULE");
        assertThat(after.getOfflineReason()).isEqualTo("Outside scheduled operating hours");
        assertThat(notificationsFor(staff.getId()))
                .anySatisfy(n -> assertThat(n.getType()).isEqualTo("STORE_SCHEDULE_CLOSED"));
    }

    @Test
    void scheduleSweep_respectsManualOverrideAndNonOptedStores() {
        // Manual offline override during open hours — schedule must not reopen.
        Store manual = activeStore("SCH-" + (++counter));
        manual.setAcceptsOrders(false);
        manual.setOperatingSource("MANUAL");
        manual.setOperatingChangedAt(Instant.now());
        manual.setOfflineReason("Staff emergency closure");
        storeRepository.save(manual);
        settingRepository.save(StoreSetting.of(manual.getId(), "auto_schedule", "true"));
        hoursRepository.save(StoreOperatingHour.of(manual.getId(), todayDow(), LocalTime.of(0, 0), LocalTime.of(23, 59), false));

        // Not opted in — schedule must not close even though today is a closed day.
        Store plain = activeStore("SCH-" + (++counter));
        hoursRepository.save(StoreOperatingHour.of(plain.getId(), todayDow(), LocalTime.of(9, 0), LocalTime.of(17, 0), true));

        outletScheduleService.sweepOperatingSchedule();

        assertThat(storeRepository.findById(manual.getId()).orElseThrow().isAcceptsOrders())
                .isFalse();
        assertThat(storeRepository.findById(plain.getId()).orElseThrow().isAcceptsOrders())
                .isTrue();
    }

    // ---------- DEL-22: offline alert ----------

    @Test
    void manualOfflineTransition_alertsOutletStaff() {
        Store s = activeStore("OFF-" + (++counter));
        User staff = outletStaff(s.getId());

        storeManagementService.setStatus(s.getId(), null, false, "Refurbishment", null, staff.getId());

        Store after = storeRepository.findById(s.getId()).orElseThrow();
        assertThat(after.isAcceptsOrders()).isFalse();
        assertThat(after.getOperatingSource()).isEqualTo("MANUAL");
        assertThat(notificationsFor(staff.getId()))
                .anySatisfy(n -> assertThat(n.getType()).isEqualTo("STORE_OFFLINE"));
    }

    // ---------- DEL-26: assignment notifications ----------

    @Test
    void riderAssignment_notifiesCustomerAndStaffExactlyOnce() throws Exception {
        Order o = placeCodOrder("+919750000201");
        User staff = outletStaff(o.getStoreId());
        DeliveryBooking b = bookingFor(o, ownFleet().getId(), "OUT_FOR_DELIVERY");

        operationsService.notifyRiderAssigned(b);
        operationsService.notifyRiderAssigned(b); // duplicate application — deduped

        assertThat(notificationsFor(o.getUserId()))
                .filteredOn(n -> "DELIVERY_UPDATE".equals(n.getType())).hasSize(1);
        assertThat(notificationsFor(staff.getId()))
                .filteredOn(n -> "DELIVERY_ASSIGNED".equals(n.getType())).hasSize(1);
        assertThat(eventRepository.existsByBookingIdAndEventTypeAndStatus(
                b.getId(), "ASSIGNMENT_NOTIFY", "OUT_FOR_DELIVERY")).isTrue();
    }

    // ---------- DEL-27: delay escalation ----------

    @Test
    void etaBreach_raisesDeliveryDelayAlertOnce() throws Exception {
        Order o = placeCodOrder("+919750000202");
        User staff = outletStaff(o.getStoreId());
        DeliveryBooking b = bookingFor(o, ownFleet().getId(), "OUT_FOR_DELIVERY");
        b.setEtaAt(Instant.now().minusSeconds(3600)); // grace = 0 in tests
        bookingRepository.save(b);

        int first = operationsService.sweepDeliveryDelays();
        assertThat(first).isGreaterThanOrEqualTo(1);
        assertThat(alertRepository.existsByOrderIdAndKind(o.getId(), OrderOpsAlert.KIND_DELIVERY_DELAY))
                .isTrue();
        assertThat(notificationsFor(staff.getId()))
                .anySatisfy(n -> assertThat(n.getType()).isEqualTo("DELIVERY_DELAY"));
        assertThat(notificationsFor(o.getUserId()))
                .anySatisfy(n -> assertThat(n.getType()).isEqualTo("DELIVERY_DELAY"));

        assertThat(operationsService.sweepDeliveryDelays()).isZero();
    }

    @Test
    void bookingWithinEta_doesNotAlert() throws Exception {
        Order o = placeCodOrder("+919750000203");
        DeliveryBooking b = bookingFor(o, ownFleet().getId(), "OUT_FOR_DELIVERY");
        b.setEtaAt(Instant.now().plusSeconds(3600));
        bookingRepository.save(b);

        operationsService.sweepDeliveryDelays();
        assertThat(alertRepository.existsByOrderIdAndKind(o.getId(), OrderOpsAlert.KIND_DELIVERY_DELAY))
                .isFalse();
    }

    // ---------- DEL-28: proof of delivery ----------

    @Test
    void proofOfDelivery_recordsArtefact() throws Exception {
        Order o = placeCodOrder("+919750000204");
        User staff = outletStaff(o.getStoreId());
        DeliveryBooking b = bookingFor(o, ownFleet().getId(), "OUT_FOR_DELIVERY");

        var dto = deliveryService.recordProof(o.getStoreId(), o.getId(), "otp", " 4321 ",
                "handed to guard", staff.getId());

        assertThat(dto.podMethod()).isEqualTo("OTP");
        assertThat(dto.podReference()).isEqualTo("4321");
        DeliveryBooking after = bookingRepository.findById(b.getId()).orElseThrow();
        assertThat(after.getPodCapturedAt()).isNotNull();
        assertThat(eventRepository.findByBookingIdOrderByOccurredAtAsc(b.getId()))
                .anySatisfy(e -> assertThat(e.getEventType()).isEqualTo("PROOF_OF_DELIVERY"));
    }

    @Test
    void proofOfDelivery_requiresReferenceUnlessNone() throws Exception {
        Order o = placeCodOrder("+919750000205");
        bookingFor(o, ownFleet().getId(), "OUT_FOR_DELIVERY");

        assertThatThrownBy(() -> deliveryService.recordProof(
                o.getStoreId(), o.getId(), "PHOTO", null, null, 1L))
                .isInstanceOf(ApiException.class);
        // NONE is a valid explicit "no artefact" acknowledgement.
        var dto = deliveryService.recordProof(o.getStoreId(), o.getId(), "NONE", null, null, 1L);
        assertThat(dto.podMethod()).isEqualTo("NONE");
        assertThat(dto.podReference()).isNull();
    }

    // ---------- DEL-29: failed-delivery handling ----------

    @Test
    void failedDelivery_alertsOnceAndResolves() throws Exception {
        Order o = placeCodOrder("+919750000206");
        User staff = outletStaff(o.getStoreId());
        DeliveryBooking b = bookingFor(o, ownFleet().getId(), "FAILED");

        operationsService.handleDeliveryFailure(b, "Rider unreachable");
        operationsService.handleDeliveryFailure(b, "Rider unreachable"); // deduped

        assertThat(alertRepository.existsByOrderIdAndKind(o.getId(), OrderOpsAlert.KIND_DELIVERY_FAILED))
                .isTrue();
        assertThat(notificationsFor(staff.getId()))
                .anySatisfy(n -> assertThat(n.getType()).isEqualTo("DELIVERY_FAILED"));
        assertThat(notificationsFor(o.getUserId()))
                .anySatisfy(n -> assertThat(n.getType()).isEqualTo("DELIVERY_FAILED"));

        var resolved = deliveryService.resolveFailure(o.getStoreId(), o.getId(),
                "return_to_outlet", "Customer asked for refund instead", staff.getId());
        assertThat(resolved.failureResolution()).isEqualTo("RETURN_TO_OUTLET");
        assertThat(bookingRepository.findById(b.getId()).orElseThrow().getResolvedBy())
                .isEqualTo(staff.getId());

        // Resolution is one-shot.
        assertThatThrownBy(() -> deliveryService.resolveFailure(o.getStoreId(), o.getId(),
                "RESCHEDULE", null, staff.getId()))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rescheduleResolution_cascadesToNextProvider() throws Exception {
        enableOwnFleet("{\"deliveryFee\":25,\"etaMinutes\":30}");
        Order o = placeCodOrder("+919750000207");
        User staff = outletStaff(o.getStoreId());
        // Order must be dispatchable for the waterfall re-entry.
        transitionToPacked(o, staff.getId());
        // Prior attempt failed on the external carrier — stays on record.
        DeliveryBooking failed = bookingFor(o, shiprocket().getId(), "FAILED");

        var resolved = deliveryService.resolveFailure(o.getStoreId(), o.getId(),
                "RESCHEDULE", "Retrying on own fleet", staff.getId());

        assertThat(resolved.failureResolution()).isEqualTo("RESCHEDULE");
        List<DeliveryBooking> bookings = bookingRepository.findByOrderIdOrderByIdDesc(o.getId());
        assertThat(bookings).hasSize(2);
        DeliveryBooking live = bookings.stream()
                .filter(x -> !x.getId().equals(failed.getId())).findFirst().orElseThrow();
        assertThat(live.getProviderId()).isEqualTo(ownFleet().getId());
        assertThat(live.getStatus()).isEqualTo("BOOKED");
    }

    // ---------- DEL-30: capacity controls ----------

    @Test
    void storeCapacity_defersDispatchUntilBookingFrees() throws Exception {
        enableOwnFleet("{\"deliveryFee\":25,\"etaMinutes\":30}");
        Store s = activeStore("CAP-" + (++counter));
        long variantId = offerVariant(s);
        settingRepository.save(StoreSetting.of(s.getId(), "delivery_max_concurrent", "1"));
        User staff = outletStaff(s.getId());

        Order a = placeOrder("+919750000208", s, variantId, null);
        transitionToPacked(a, staff.getId());
        assertThat(dispatchService.dispatchForOrder(a.getId())).isTrue();

        Order b = placeOrder("+919750000209", s, variantId, null);
        transitionToPacked(b, staff.getId());
        // Outlet at capacity — deferred, no booking created.
        assertThat(dispatchService.dispatchForOrder(b.getId())).isFalse();
        assertThat(bookingRepository.findByOrderIdOrderByIdDesc(b.getId())).isEmpty();

        // Free the slot, then the sweep path can dispatch.
        bookingRepository.findByOrderIdOrderByIdDesc(a.getId()).stream()
                .findFirst().ifPresent(x -> { x.setStatus("DELIVERED"); bookingRepository.save(x); });
        assertThat(dispatchService.dispatchForOrder(b.getId())).isTrue();
        assertThat(bookingRepository.findByOrderIdOrderByIdDesc(b.getId()))
                .anySatisfy(x -> assertThat(x.getStatus()).isEqualTo("BOOKED"));
    }

    @Test
    void providerCapacity_skipsSaturatedProvider() throws Exception {
        // Provider caps count live bookings provider-wide — earlier tests leave
        // some behind, so terminalize them before measuring this test's flow.
        bookingRepository.findAll().stream()
                .filter(b -> com.farmers2customers.delivery.service.DeliveryCapacityService
                        .LIVE_BOOKING_STATUSES.contains(b.getStatus()))
                .forEach(b -> { b.setStatus("DELIVERED"); bookingRepository.save(b); });
        enableOwnFleet("{\"deliveryFee\":25,\"etaMinutes\":30,\"maxConcurrent\":1}");
        Store s1 = activeStore("CAP-" + (++counter));
        Store s2 = activeStore("CAP-" + (++counter));
        long v1 = offerVariant(s1);
        long v2 = offerVariant(s2);
        User staff = outletStaff(s1.getId());
        User staff2 = outletStaff(s2.getId());

        Order a = placeOrder("+919750000210", s1, v1, null);
        transitionToPacked(a, staff.getId());
        assertThat(dispatchService.dispatchForOrder(a.getId())).isTrue();

        Order b = placeOrder("+919750000211", s2, v2, null);
        transitionToPacked(b, staff2.getId());
        // Provider saturated — deferred without marking providers attempted.
        assertThat(dispatchService.dispatchForOrder(b.getId())).isFalse();
        assertThat(bookingRepository.findByOrderIdOrderByIdDesc(b.getId())).isEmpty();
    }

    @Test
    void slotCapacity_blocksCheckoutWhenFull() throws Exception {
        Store s = activeStore("SLC-" + (++counter));
        long variantId = offerVariant(s);
        DeliverySlot slot = new DeliverySlot();
        slot.setStoreId(s.getId());
        slot.setSlotName("Evening");
        slot.setStartTime(LocalTime.of(18, 0));
        slot.setEndTime(LocalTime.of(20, 0));
        slot.setCapacity(1);
        slot = slotRepository.save(slot);

        placeOrder("+919750000212", s, variantId, slot.getId());

        // Second customer, same slot — capacity exhausted → checkout rejected.
        String token = customerToken("+919750000213");
        long addressId = createAddress(token, "+919750000213", s);
        mvc.perform(put("/api/v1/cart/context").header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"addressId\":" + addressId + "}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/cart/items/" + variantId).header(H, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/checkout/place").header(H, "Bearer " + token)
                        .header("Idempotency-Key", "dop-slot-" + (++counter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + addressId + ",\"paymentMethod\":\"COD\","
                                + "\"deliveryMode\":\"SCHEDULED\",\"slotId\":" + slot.getId() + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void slotCapacity_allowsOrderBelowCap() throws Exception {
        Store s = activeStore("SLC-" + (++counter));
        long variantId = offerVariant(s);
        DeliverySlot slot = new DeliverySlot();
        slot.setStoreId(s.getId());
        slot.setSlotName("Morning");
        slot.setStartTime(LocalTime.of(8, 0));
        slot.setEndTime(LocalTime.of(10, 0));
        slot.setCapacity(2);
        slot = slotRepository.save(slot);

        placeOrder("+919750000214", s, variantId, slot.getId());
        // capacity 2 — a second order still fits.
        Order second = placeOrder("+919750000215", s, variantId, slot.getId());
        assertThat(second.getDeliverySlotId()).isEqualTo(slot.getId());
    }
}
