package com.farmers2customers.probe;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;

/**
 * Test-only probe endpoints used by AuthFlowIntegrationTest to verify token
 * acceptance, role enforcement and per-request account-status checks.
 * Lives in the test classpath so it is never packaged into production.
 */
@RestController
@RequestMapping("/api/v1/probe")
public class ProbeController {

    @GetMapping("/ping")
    public Map<String, Object> ping(@AuthenticationPrincipal AppUserPrincipal principal) {
        return Map.of("userType", principal.userType());
    }

    @GetMapping("/admin")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','ADMIN','OUTLET_MANAGER')")
    public Map<String, Object> admin() {
        return Map.of("ok", true);
    }
}
