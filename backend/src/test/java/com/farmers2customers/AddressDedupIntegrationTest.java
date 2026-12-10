package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.auth.service.LoggingOtpSender;
import com.farmers2customers.cart.entity.Cart;
import com.farmers2customers.cart.repository.CartRepository;
import com.farmers2customers.user.repository.UserRepository;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Saved-address duplicate prevention, ownership, delete safety and admin dedupe. */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class AddressDedupIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private CartRepository cartRepository;
    @Autowired private javax.sql.DataSource dataSource;

    private static int counter = 0;
    private static final String H = "Authorization";

    private String customerToken(String phone) throws Exception {
        mvc.perform(post("/api/v1/auth/otp/request").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\"}")).andExpect(status().isOk());
        String code = otpSender.lastCodeFor(phone);
        MvcResult r = mvc.perform(post("/api/v1/auth/otp/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String staffToken(String role) throws Exception {
        String email = "dedup" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Staff", role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private long userIdFor(String phone) {
        return userRepository.findByPhone(phone).orElseThrow().getId();
    }

    private JsonNode postAddress(String token, String body) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/addresses").header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    private String addrBody(String line1, String area, String pincode, String lat, String lng) {
        return "{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\"9999999999\","
                + "\"line1\":\"" + line1 + "\",\"area\":\"" + area + "\",\"city\":\"Bengaluru\","
                + "\"state\":\"Karnataka\",\"pincode\":\"" + pincode + "\""
                + (lat != null ? ",\"latitude\":" + lat + ",\"longitude\":" + lng : "") + "}";
    }

    private int addressCount(String token) throws Exception {
        MvcResult r = mvc.perform(get("/api/v1/addresses").header(H, "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("content").size();
    }

    @Test
    void duplicateSubmissions_returnExistingAddress() throws Exception {
        String token = customerToken("+919810000001");
        JsonNode first = postAddress(token, addrBody("12 Main Road", "Indiranagar", "560038", null, null));
        assertThat(first.get("matchedExisting").asBoolean()).isFalse();

        JsonNode second = postAddress(token, addrBody("12 Main Road", "Indiranagar", "560038", null, null));
        assertThat(second.get("id").asLong()).isEqualTo(first.get("id").asLong());
        assertThat(second.get("matchedExisting").asBoolean()).isTrue();
        assertThat(addressCount(token)).isEqualTo(1);

        // formatting variants — case, repeated spaces, punctuation
        JsonNode third = postAddress(token,
                "{\"label\":\"Work\",\"contactName\":\"T\",\"contactPhone\":\"9999999999\","
                        + "\"line1\":\"  12   MAIN road!! \",\"area\":\"indiranagar\",\"city\":\"bengaluru\","
                        + "\"state\":\"Karnataka\",\"pincode\":\"560038\"}");
        assertThat(third.get("id").asLong()).isEqualTo(first.get("id").asLong());
        assertThat(third.get("matchedExisting").asBoolean()).isTrue();
        assertThat(addressCount(token)).isEqualTo(1);
    }

    @Test
    void sameLocalityDifferentAddress_isAllowed() throws Exception {
        String token = customerToken("+919810000002");
        postAddress(token, addrBody("12 Main Road", "Indiranagar", "560038", null, null));
        JsonNode other = postAddress(token, addrBody("45 Church Street", "Indiranagar", "560038", null, null));
        assertThat(other.get("matchedExisting").asBoolean()).isFalse();
        assertThat(addressCount(token)).isEqualTo(2);
    }

    @Test
    void coordinatesCanVetoTextMatch() throws Exception {
        String token = customerToken("+919810000003");
        JsonNode a = postAddress(token, addrBody("1 Station Road", "MG Road", "560001", "12.970000", "77.590000"));
        JsonNode b = postAddress(token, addrBody("1 Station Road", "MG Road", "560001", "12.970000", "77.670000"));
        assertThat(b.get("matchedExisting").asBoolean()).isFalse();
        assertThat(b.get("id").asLong()).isNotEqualTo(a.get("id").asLong());
        assertThat(addressCount(token)).isEqualTo(2);
    }

    @Test
    void coordinatesAssistNearMatch() throws Exception {
        String token = customerToken("+919810000004");
        JsonNode a = postAddress(token,
                "{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\"9999999999\","
                        + "\"line1\":\"22 Residency Road\",\"line2\":\"\",\"landmark\":\"Near park\","
                        + "\"area\":\"Ashok Nagar\",\"city\":\"Bengaluru\",\"state\":\"KA\","
                        + "\"pincode\":\"560025\",\"latitude\":12.9750,\"longitude\":77.6010}");
        JsonNode b = postAddress(token,
                "{\"label\":\"Home\",\"contactName\":\"T\",\"contactPhone\":\"9999999999\","
                        + "\"line1\":\"22 Residency Road\",\"line2\":null,\"landmark\":\"Opposite mall\","
                        + "\"area\":\"Ashok Nagar\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\","
                        + "\"pincode\":\"560025\",\"latitude\":12.97501,\"longitude\":77.60101}");
        assertThat(b.get("matchedExisting").asBoolean()).isTrue();
        assertThat(b.get("id").asLong()).isEqualTo(a.get("id").asLong());
        assertThat(addressCount(token)).isEqualTo(1);
    }

    @Test
    void concurrentSubmissions_createSingleAddress() throws Exception {
        String token = customerToken("+919810000005");
        String body = addrBody("9 Race Course Road", "Ashok Nagar", "560001", null, null);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<JsonNode>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                futures.add(pool.submit((Callable<JsonNode>) () -> postAddress(token, body)));
            }
            long id = -1;
            for (Future<JsonNode> f : futures) {
                JsonNode r = f.get();
                if (id == -1) id = r.get("id").asLong();
                assertThat(r.get("id").asLong()).isEqualTo(id);
            }
        } finally {
            pool.shutdown();
        }
        assertThat(addressCount(token)).isEqualTo(1);
    }

    @Test
    void updateToDuplicate_conflicts() throws Exception {
        String token = customerToken("+919810000006");
        JsonNode a = postAddress(token, addrBody("5 Linking Road", "Bandra", "400050", null, null));
        JsonNode b = postAddress(token, addrBody("7 Hill Road", "Bandra", "400050", null, null));
        assertThat(b.get("matchedExisting").asBoolean()).isFalse();

        mvc.perform(put("/api/v1/addresses/" + b.get("id").asLong()).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addrBody("5 Linking Road", "Bandra", "400050", null, null)))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/v1/addresses/" + b.get("id").asLong()).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addrBody("9 Carter Road", "Bandra", "400050", null, null)))
                .andExpect(status().isOk());
        assertThat(a.get("id").asLong()).isNotEqualTo(b.get("id").asLong());
    }

    @Test
    void delete_repointsCarts_andKeepsOthers() throws Exception {
        String token = customerToken("+919810000007");
        JsonNode a = postAddress(token, addrBody("3 Brigade Road", "Ashok Nagar", "560025", null, null));
        JsonNode b = postAddress(token, addrBody("8 Lavelle Road", "Ashok Nagar", "560025", null, null));
        long userId = userIdFor("+919810000007");

        Cart cart = Cart.forUser(userId);
        cart.setAddressId(a.get("id").asLong());
        cartRepository.save(cart);

        mvc.perform(delete("/api/v1/addresses/" + a.get("id").asLong()).header(H, "Bearer " + token))
                .andExpect(status().isNoContent());

        assertThat(cartRepository.findByUserId(userId).orElseThrow().getAddressId()).isNull();
        assertThat(addressCount(token)).isEqualTo(1);
        mvc.perform(get("/api/v1/addresses/" + b.get("id").asLong()).header(H, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void ownership_isolated() throws Exception {
        String t1 = customerToken("+919810000008");
        String t2 = customerToken("+919810000009");
        JsonNode a = postAddress(t1, addrBody("10 Church Street", "Indiranagar", "560038", null, null));

        mvc.perform(get("/api/v1/addresses/" + a.get("id").asLong()).header(H, "Bearer " + t2))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/addresses/" + a.get("id").asLong()).header(H, "Bearer " + t2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addrBody("11 Church Street", "Indiranagar", "560038", null, null)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/addresses/" + a.get("id").asLong()).header(H, "Bearer " + t2))
                .andExpect(status().isNotFound());
        assertThat(addressCount(t1)).isEqualTo(1);
    }

    @Test
    void adminDedupe_permissionsAndCleanData() throws Exception {
        String token = customerToken("+919810000010");
        long userId = userIdFor("+919810000010");
        postAddress(token, addrBody("1 Test Avenue", "Koramangala", "560034", null, null));

        String admin = staffToken("SUPER_ADMIN");
        String staff = staffToken("ORDER_STAFF");

        mvc.perform(post("/api/v1/admin/users/" + userId + "/addresses/dedupe?dryRun=true")
                        .header(H, "Bearer " + staff))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/users/" + userId + "/addresses/dedupe?dryRun=true")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dryRun").value(true))
                .andExpect(jsonPath("$.duplicateGroups").value(0));
        mvc.perform(post("/api/v1/admin/users/" + userId + "/addresses/dedupe?dryRun=false")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dryRun").value(false));
        assertThat(addressCount(token)).isEqualTo(1);
    }

    @Test
    void adminDedupe_consolidatesLegacyDuplicates() throws Exception {
        String token = customerToken("+919810000011");
        long userId = userIdFor("+919810000011");
        // Legacy duplicates predate the create-time guard — insert rows directly.
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String ins = "INSERT INTO addresses (user_id, label, contact_name, contact_phone, line1, line2, "
                + "landmark, area, city, state, pincode, is_default, created_at, updated_at) "
                + "VALUES (?, 'Home', 'T', '9999999999', ?, NULL, NULL, 'Koramangala', "
                + "'Bengaluru', 'Karnataka', '560095', ?, NOW(6), NOW(6))";
        jdbc.update(ins, userId, "77 Legacy Lane", true);
        jdbc.update(ins, userId, "77 Legacy Lane", false);
        jdbc.update(ins, userId, "78 Other Street", false);

        String admin = staffToken("SUPER_ADMIN");
        // dry run reports the pair but changes nothing
        mvc.perform(post("/api/v1/admin/users/" + userId + "/addresses/dedupe?dryRun=true")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicateGroups").value(1))
                .andExpect(jsonPath("$.duplicatesRemoved").value(1));
        assertThat(addressCount(token)).isEqualTo(3);

        // execute consolidates; the default row survives as keeper
        mvc.perform(post("/api/v1/admin/users/" + userId + "/addresses/dedupe?dryRun=false")
                        .header(H, "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicateGroups").value(1));
        assertThat(addressCount(token)).isEqualTo(2);

        MvcResult r = mvc.perform(get("/api/v1/addresses").header(H, "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        JsonNode list = objectMapper.readTree(r.getResponse().getContentAsString()).get("content");
        assertThat(list.size()).isEqualTo(2);
        boolean hasDefault = false;
        for (JsonNode n : list) hasDefault |= n.get("isDefault").asBoolean();
        assertThat(hasDefault).isTrue();
    }

    @Test
    void duplicateLabels_areAutoNumberedPerUser() throws Exception {
        String token = customerToken("+919810000012");
        JsonNode a = postAddress(token, addrBody("1 Alpha Street", "Koramangala", "560095", null, null));
        JsonNode b = postAddress(token, addrBody("2 Beta Street", "Whitefield", "560066", null, null));
        JsonNode c = postAddress(token, addrBody("3 Gamma Street", "HSR Layout", "560102", null, null));
        assertThat(a.get("label").asText()).isEqualTo("Home");
        assertThat(b.get("label").asText()).isEqualTo("Home 2");
        assertThat(c.get("label").asText()).isEqualTo("Home 3");

        // renaming another address to an existing label auto-numbers too;
        // the edited row's own label ("Home 2") is excluded, so "home 2" is
        // the first free suffix and the result stays unique per user
        String rename = "{\"label\":\"home\",\"contactName\":\"T\",\"contactPhone\":\"9999999999\","
                + "\"line1\":\"2 Beta Street\",\"area\":\"Whitefield\",\"city\":\"Bengaluru\","
                + "\"state\":\"Karnataka\",\"pincode\":\"560066\"}";
        mvc.perform(put("/api/v1/addresses/" + b.get("id").asLong()).header(H, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(rename))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.label").value("home 2"));

        // a different customer may reuse the same label independently
        String other = customerToken("+919810000013");
        JsonNode d = postAddress(other, addrBody("9 Delta Street", "Jayanagar", "560041", null, null));
        assertThat(d.get("label").asText()).isEqualTo("Home");
    }
}
