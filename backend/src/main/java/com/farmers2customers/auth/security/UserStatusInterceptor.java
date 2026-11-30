package com.farmers2customers.auth.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.user.service.UserAccountServiceImpl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Per-request account-status enforcement (SECURITY_ARCHITECTURE §1.3): a
 * valid JWT is not sufficient if the account has since been disabled. Runs
 * after JWT authentication for every authenticated request.
 */
@Component
public class UserStatusInterceptor implements HandlerInterceptor {

    private final UserAccountServiceImpl userAccountService;

    public UserStatusInterceptor(UserAccountServiceImpl userAccountService) {
        this.userAccountService = userAccountService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppUserPrincipal principal) {
            userAccountService.requireActive(principal.userId());
        }
        return true;
    }
}
