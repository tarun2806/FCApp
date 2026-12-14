package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.auth.service.LoggingOtpSender;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Manually-managed catalogue: auto SKU, flexible units, per-outlet pricing
 * independence, cost/competitor fields, effective-dated price history,
 * and the cross-outlet price-comparison endpoint.
 */
@SpringBootTest(properties = "f2c.security.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Testcontainers
class CataloguePricingIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LoggingOtpSender otpSender;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;

    private static int counter = 0;

    private String staffToken(String role) throws Exception {
        String email = "cat" + (++counter) + "@test.local";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Passw0rd!"), "Cat Staff", role);
        MvcResult r = mvc.perform(post("/api/v1/auth/staff/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}"))
                .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private long createStore(String token, String code) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/admin/stores")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"S " + code + "\",\"city\":\"Bengaluru\","
                                + "\"state\":\"Karnataka\",\"deliveryRadiusKm\":5.0}"))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private long createProduct(String token, String body) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        return objectMapper.readTree(r.getResponse().getContentAsString()).get("id").asLong();
    }

    private long firstCategoryId() throws Exception {
        MvcResult cats = mvc.perform(get("/api/v1/categories")).andReturn();
        return objectMapper.readTree(cats.getResponse().getContentAsString()).get(0).get("id").asLong();
    }

    @Test
    void productCreation_autoSku_andDuplicateSkuRejected() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long categoryId = firstCategoryId();

        // SKU omitted -> auto-generated
        MvcResult created = mvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"name\":\"Auto SKU Tomato " + counter
                                + "\",\"baseUnit\":\"KG\",\"nameKn\":\"ಟೊಮ್ಯಾಟೊ\",\"active\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").isNotEmpty())
                .andExpect(jsonPath("$.nameKn").value("ಟೊಮ್ಯಾಟೊ"))
                .andReturn();
        String sku = objectMapper.readTree(created.getResponse().getContentAsString()).get("sku").asText();
        assertThat(sku).startsWith("PRD-");

        // explicit duplicate SKU -> 409
        mvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"sku\":\"" + sku
                                + "\",\"name\":\"Dup " + counter + "\",\"baseUnit\":\"KG\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void variants_flexibleUnits_andAutoSku() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long categoryId = firstCategoryId();
        long productId = createProduct(admin,
                "{\"categoryId\":" + categoryId + ",\"name\":\"Variant Units " + counter
                        + "\",\"baseUnit\":\"ML\",\"active\":true}");

        // 500 ml and 1 L variants, SKU auto-generated
        mvc.perform(post("/api/v1/admin/products/" + productId + "/variants")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"500 ml\",\"unit\":\"ML\",\"unitQuantity\":500,"
                                + "\"baseUnitQuantity\":500}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").isNotEmpty());
        mvc.perform(post("/api/v1/admin/products/" + productId + "/variants")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"1 L\",\"unit\":\"L\",\"unitQuantity\":1,"
                                + "\"baseUnitQuantity\":1000}"))
                .andExpect(status().isCreated());

        MvcResult vars = mvc.perform(get("/api/v1/admin/products/" + productId)
                        .header("Authorization", "Bearer " + admin)).andReturn();
        JsonNode variants = objectMapper.readTree(vars.getResponse().getContentAsString()).get("variants");
        assertThat(variants).hasSize(2);
        assertThat(variants.get(0).get("sku").asText()).isNotBlank();
        assertThat(variants.get(0).get("sku").asText()).isNotEqualTo(variants.get(1).get("sku").asText());
    }

    @Test
    void outletPricing_independentPerStore_withCostAndHistory() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long categoryId = firstCategoryId();
        long productId = createProduct(admin,
                "{\"categoryId\":" + categoryId + ",\"name\":\"Price Independence " + counter
                        + "\",\"baseUnit\":\"KG\",\"active\":true}");
        long storeA = createStore(admin, "PA-" + counter);
        long storeB = createStore(admin, "PB-" + counter);

        // offer at both outlets
        for (long sid : new long[]{storeA, storeB}) {
            mvc.perform(put("/api/v1/admin/stores/" + sid + "/products/" + productId + "/availability")
                            .header("Authorization", "Bearer " + admin)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"available\":true}"))
                    .andExpect(status().isOk());
        }

        // product-level (variantId=0) price: A=40 cost=30 competitor=38, B=35 cost=28 competitor=36
        mvc.perform(put("/api/v1/admin/stores/" + storeA + "/variants/0/price?productId=" + productId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + productId + ",\"sellingPrice\":40.00,"
                                + "\"costPrice\":30.00,\"competitorPrice\":38.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sellingPrice").value(40.00))
                .andExpect(jsonPath("$.costPrice").value(30.00))
                .andExpect(jsonPath("$.competitorPrice").value(38.00));
        mvc.perform(put("/api/v1/admin/stores/" + storeB + "/variants/0/price?productId=" + productId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + productId + ",\"sellingPrice\":35.00,"
                                + "\"costPrice\":28.00,\"competitorPrice\":36.00}"))
                .andExpect(status().isOk());

        // reprice store A -> effective-dated history (old row closed, not deleted)
        mvc.perform(put("/api/v1/admin/stores/" + storeA + "/variants/0/price?productId=" + productId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + productId + ",\"sellingPrice\":42.00}"))
                .andExpect(status().isOk());

        // public outlet catalogue resolves each outlet's own price
        mvc.perform(get("/api/v1/stores/" + storeA + "/products")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.productId==" + productId + ")].variants[0].unitPrice")
                        .value(org.hamcrest.Matchers.hasItem(42.00)));
        mvc.perform(get("/api/v1/stores/" + storeB + "/products")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.productId==" + productId + ")].variants[0].unitPrice")
                        .value(org.hamcrest.Matchers.hasItem(35.00)));

        // cross-outlet price comparison shows both outlets + margin
        mvc.perform(get("/api/v1/admin/products/" + productId + "/price-comparison")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.storeId==" + storeA + ")].sellingPrice").value(org.hamcrest.Matchers.hasItem(42.00)))
                .andExpect(jsonPath("$[?(@.storeId==" + storeB + ")].sellingPrice").value(org.hamcrest.Matchers.hasItem(35.00)))
                .andExpect(jsonPath("$[?(@.storeId==" + storeA + ")].grossMarginPercent").isNotEmpty());
    }

    @Test
    void priceValidation_rejectsNegative_andMissingSellingPrice() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long categoryId = firstCategoryId();
        long productId = createProduct(admin,
                "{\"categoryId\":" + categoryId + ",\"name\":\"Price Validation " + counter
                        + "\",\"baseUnit\":\"KG\",\"active\":true}");
        long storeId = createStore(admin, "PV-" + counter);

        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/variants/0/price?productId=" + productId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + productId + ",\"sellingPrice\":-5}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/variants/0/price?productId=" + productId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + productId + ",\"costPrice\":10}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void categoryHierarchy_subcategoriesVisibleInTree() throws Exception {
        MvcResult r = mvc.perform(get("/api/v1/categories")).andExpect(status().isOk()).andReturn();
        JsonNode roots = objectMapper.readTree(r.getResponse().getContentAsString());
        java.util.Map<String, JsonNode> bySlug = new java.util.HashMap<>();
        roots.forEach(c -> bySlug.put(c.get("slug").asText(), c));
        assertThat(bySlug).containsKeys("fruits", "vegetables", "dairy-products",
                "leafy-vegetables", "flowers", "sprouts", "masala-items");
        assertThat(bySlug.get("masala-items").get("name").asText()).isEqualTo("Masala and Spices");
        assertThat(bySlug.get("fruits").get("children")).hasSizeGreaterThanOrEqualTo(4);
        assertThat(bySlug.get("vegetables").get("children")).hasSizeGreaterThanOrEqualTo(7);
        java.util.Set<String> vegSubs = new java.util.HashSet<>();
        bySlug.get("vegetables").get("children").forEach(c -> vegSubs.add(c.get("slug").asText()));
        assertThat(vegSubs).contains("root-vegetables", "gourds", "green-vegetables",
                "beans-and-legumes", "corn-and-maize", "mushrooms", "ready-to-use-vegetables");
    }

    @Test
    void richProductMetadata_create_clearWithEmptyString_preserveOmitted_andRejectInvalidHighlights() throws Exception {
        String admin = staffToken("SUPER_ADMIN");
        long categoryId = firstCategoryId();
        long storeId = createStore(admin, "META-" + counter);

        String createPayload = """
                {
                  "categoryId": %d,
                  "name": "Organic Tomato %d",
                  "baseUnit": "KG",
                  "active": true,
                  "brand": "F2C Farms",
                  "productType": "Organic Vegetable",
                  "originCountry": "India",
                  "dietaryPreference": "Vegan",
                  "shelfLife": "4 days",
                  "storageType": "Cool & dry",
                  "storageInstructions": "Keep unwashed",
                  "usageInstructions": "Rinse before use",
                  "ingredients": "100%% Tomato",
                  "nutritionalInfo": "18 kcal/100g",
                  "healthBenefits": "Lycopene",
                  "badgeText": "Farm Fresh",
                  "highlightsJson": "{\\"freshness\\":\\"24h harvest\\",\\"goodFor\\":\\"Salads\\"}"
                }
                """.formatted(categoryId, counter);

        MvcResult createdRes = mvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode created = objectMapper.readTree(createdRes.getResponse().getContentAsString());
        long productId = created.get("id").asLong();
        String slug = created.get("slug").asText();

        // Make available at store so public /products/{slug} resolves
        mvc.perform(put("/api/v1/admin/stores/" + storeId + "/variants/0/price?productId=" + productId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + productId + ",\"sellingPrice\":40.00}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/products/" + slug).param("storeId", String.valueOf(storeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.brand").value("F2C Farms"))
                .andExpect(jsonPath("$.badgeText").value("Farm Fresh"))
                .andExpect(jsonPath("$.highlights.freshness").value("24h harvest"));

        // Omitting metadata fields (null) preserves existing values
        mvc.perform(put("/api/v1/admin/products/" + productId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"name\":\"Organic Tomato " + counter + "\",\"baseUnit\":\"KG\",\"active\":true}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/products/" + slug).param("storeId", String.valueOf(storeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.brand").value("F2C Farms"));

        // Sending empty strings explicitly clears all rich metadata fields to null
        String clearPayload = """
                {
                  "categoryId": %d,
                  "name": "Organic Tomato %d",
                  "baseUnit": "KG",
                  "active": true,
                  "brand": "",
                  "productType": "",
                  "originCountry": "",
                  "dietaryPreference": "",
                  "shelfLife": "",
                  "storageType": "",
                  "storageInstructions": "",
                  "usageInstructions": "",
                  "ingredients": "",
                  "nutritionalInfo": "",
                  "healthBenefits": "",
                  "badgeText": "",
                  "highlightsJson": ""
                }
                """.formatted(categoryId, counter);
        mvc.perform(put("/api/v1/admin/products/" + productId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clearPayload))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/products/" + slug).param("storeId", String.valueOf(storeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.brand").doesNotExist())
                .andExpect(jsonPath("$.badgeText").doesNotExist())
                .andExpect(jsonPath("$.nutritionalInfo").doesNotExist())
                .andExpect(jsonPath("$.highlights").isEmpty());

        // Rejects malformed JSON, non-string values, and unknown highlight keys
        mvc.perform(put("/api/v1/admin/products/" + productId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"name\":\"Organic Tomato\",\"baseUnit\":\"KG\",\"highlightsJson\":\"{bad\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/admin/products/" + productId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"name\":\"Organic Tomato\",\"baseUnit\":\"KG\",\"highlightsJson\":\"{\\\"freshness\\\":123}\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/admin/products/" + productId)
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\":" + categoryId + ",\"name\":\"Organic Tomato\",\"baseUnit\":\"KG\",\"highlightsJson\":\"{\\\"badKey\\\":\\\"x\\\"}\"}"))
                .andExpect(status().isBadRequest());
    }
}
