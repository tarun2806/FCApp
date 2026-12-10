package com.farmers2customers.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.auth.service.RedisRefreshRotationReplayStore;
import com.farmers2customers.auth.service.TokenService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Refresh-rotation durability across a backend restart.
 *
 * Scope note: this is NOT a real process restart — the Spring context stays
 * up. What it proves is the part that actually differs across a restart: the
 * rotation replay record lives in external Redis (rate-limit-backend=redis),
 * so a fresh {@link RedisRefreshRotationReplayStore} instance — standing in
 * for a restarted application's store bean — still resolves the committed
 * successor, and the full HTTP refresh path replays it. The DB-persisted
 * refresh tokens themselves are already covered by every other auth test.
 *
 * Redis is a real Testcontainers instance; the test classpath excludes Redis
 * autoconfiguration (shared-dev-Redis isolation), so the connection factory
 * and template are declared manually below.
 */
@SpringBootTest(properties = {"f2c.security.rate-limit-enabled=false",
        "f2c.security.rate-limit-backend=redis",
        "f2c.security.refresh-rotation-grace=3s"})
@AutoConfigureMockMvc
@Testcontainers
@Import(RefreshReplayDurabilityIntegrationTest.RedisConfig.class)
class RefreshReplayDurabilityIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProps(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    /** Manual Redis wiring — DataRedisAutoConfiguration is excluded test-wide. */
    @TestConfiguration
    static class RedisConfig {
        @Bean(destroyMethod = "destroy")
        LettuceConnectionFactory redisConnectionFactory() {
            return new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        }

        @Bean
        StringRedisTemplate stringRedisTemplate(LettuceConnectionFactory factory) {
            return new StringRedisTemplate(factory);
        }
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private StringRedisTemplate redis;
    @Autowired private TokenService tokenService;

    private JsonNode staffLoginTokens(String email) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/staff/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Str0ng!Passw0rd\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode refreshOverHttp(String refreshToken) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void committedRotationSurvivesRestart_viaRedisReplayStore() throws Exception {
        String email = "durable@f2c.test";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Str0ng!Passw0rd"),
                "Durable Staff", "SUPER_ADMIN");
        String presented = staffLoginTokens(email).get("refreshToken").asText();

        // Rotation commits; the client never receives the successor (lost
        // response). The server-side state is exactly a committed rotation.
        JsonNode rotated = refreshOverHttp(presented);
        String successor = rotated.get("refreshToken").asText();
        assertThat(successor).isNotEqualTo(presented);

        // "Restart": a brand-new replay-store bean over the same Redis. If the
        // replay record were process-local it would be gone here.
        RedisRefreshRotationReplayStore restartedStore =
                new RedisRefreshRotationReplayStore(redis);
        var replay = restartedStore.get(TokenService.sha256Hex(presented));
        assertThat(replay).as("replay record must be durable in Redis").isPresent();
        assertThat(replay.get().rawRefreshToken()).isEqualTo(successor);

        // Retrying the original token inside the grace window replays the
        // committed successor through the real HTTP path.
        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + presented + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").value(successor));

        // The family remains valid — the successor rotates normally.
        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + successor + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void reuseOutsideGrace_stillRevokesFamily() throws Exception {
        String email = "reuse-durable@f2c.test";
        userAccountService.createStaffUser(email, passwordEncoder.encode("Str0ng!Passw0rd"),
                "Reuse Staff", "SUPER_ADMIN");
        String presented = staffLoginTokens(email).get("refreshToken").asText();

        String successor = refreshOverHttp(presented).get("refreshToken").asText();
        String newest = refreshOverHttp(successor).get("refreshToken").asText();

        // Wait out the 3s grace window, then replay the long-rotated token —
        // genuine reuse must still trigger family revocation.
        Thread.sleep(3_500);

        mvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + presented + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REUSE"));

        // Family is dead — even the newest token no longer refreshes.
        assertThatThrownBy(() -> tokenService.refresh(newest, "test", "127.0.0.1"))
                .isInstanceOf(ApiException.class);
    }
}
