package com.farmers2customers.user.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.farmers2customers.user.service.UserAccountServiceImpl;

/**
 * One-time bootstrap of the first SUPER_ADMIN from environment variables
 * (SECURITY_ARCHITECTURE §1.2). No default credentials exist in code or
 * migrations; if the env vars are absent this runner does nothing.
 */
@Component
public class BootstrapAdminRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminRunner.class);

    private final UserAccountServiceImpl userService;
    private final PasswordEncoder passwordEncoder;

    @Value("${F2C_BOOTSTRAP_ADMIN_EMAIL:}")
    private String adminEmail;

    @Value("${F2C_BOOTSTRAP_ADMIN_PASSWORD:}")
    private String adminPassword;

    @Value("${F2C_BOOTSTRAP_ADMIN_NAME:Site Administrator}")
    private String adminName;

    public BootstrapAdminRunner(UserAccountServiceImpl userService, PasswordEncoder passwordEncoder) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            return;
        }
        if (userService.existsUserWithRole("SUPER_ADMIN")) {
            return;
        }
        userService.createStaffUser(adminEmail, passwordEncoder.encode(adminPassword), adminName, "SUPER_ADMIN");
        log.warn("Bootstrapped initial SUPER_ADMIN account from environment configuration");
    }
}
