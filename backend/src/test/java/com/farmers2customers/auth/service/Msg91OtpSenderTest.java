package com.farmers2customers.auth.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.farmers2customers.common.error.ApiException;

/** MSG91 adapter contract — request shape, mobile normalization, failure mapping. */
class Msg91OtpSenderTest {

    private static final String BASE = "https://control.msg91.com";

    private record Fixture(Msg91OtpSender sender, MockRestServiceServer server) {}

    private Fixture fixture() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient http = builder.baseUrl(BASE).build();
        return new Fixture(new Msg91OtpSender(http, "F2CAPP", "TPL12345", "OTP"), server);
    }

    @Test
    void sendOtp_postsFlowRequest_withTemplateAndOtpVariable() {
        Fixture f = fixture();
        f.server().expect(requestTo(BASE + "/api/v5/flow/"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.template_id").value("TPL12345"))
                .andExpect(jsonPath("$.sender").value("F2CAPP"))
                .andExpect(jsonPath("$.short_url").value("0"))
                .andExpect(jsonPath("$.recipients[0].mobiles").value("919876543210"))
                .andExpect(jsonPath("$.recipients[0].OTP").value("483920"))
                .andRespond(withSuccess());

        f.sender().sendOtp("+919876543210", "483920");
        f.server().verify();
    }

    @Test
    void sendOtp_providerError_throwsBadGatewayWithoutLeakingCode() {
        Fixture f = fixture();
        f.server().expect(requestTo(BASE + "/api/v5/flow/"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> f.sender().sendOtp("+919876543210", "483920"))
                .isInstanceOf(ApiException.class)
                .hasMessageNotContaining("483920");
        f.server().verify();
    }

    @Test
    void constructor_missingCredentials_failsFast() {
        assertThatThrownBy(() -> new Msg91OtpSender("", "F2CAPP", "TPL", "https://x", "OTP"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new Msg91OtpSender("key", "", "TPL", "https://x", "OTP"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new Msg91OtpSender("key", "F2CAPP", "", "https://x", "OTP"))
                .isInstanceOf(IllegalStateException.class);
    }
}
