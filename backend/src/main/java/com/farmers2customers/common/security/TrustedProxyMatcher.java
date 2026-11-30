package com.farmers2customers.common.security;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

/**
 * Decides whether the direct peer address may supply
 * {@code X-Forwarded-For}. Trusted proxies must be configured explicitly
 * ({@code f2c.security.trusted-proxies}) — an empty list means the header is
 * never honored and the peer address is used, so clients cannot spoof their
 * rate-limit/audit identity.
 *
 * Entries may be exact IPs ({@code "10.0.0.5"}), IPv6 literals, or CIDR
 * ranges ({@code "10.0.0.0/8"}, {@code "2001:db8::/32"}).
 */
public final class TrustedProxyMatcher {

    private TrustedProxyMatcher() {}

    public static boolean isTrusted(String remoteAddr, List<String> trustedProxies) {
        if (remoteAddr == null || trustedProxies == null || trustedProxies.isEmpty()) {
            return false;
        }
        for (String entry : trustedProxies) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            String trimmed = entry.trim();
            if ("*".equals(trimmed)) {
                return true;
            }
            int slash = trimmed.indexOf('/');
            if (slash >= 0) {
                if (matchesCidr(remoteAddr, trimmed.substring(0, slash), trimmed.substring(slash + 1))) {
                    return true;
                }
            } else if (remoteAddr.equals(trimmed)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesCidr(String remoteAddr, String network, String prefixStr) {
        try {
            int prefix = Integer.parseInt(prefixStr.trim());
            byte[] remote = InetAddress.getByName(remoteAddr).getAddress();
            byte[] net = InetAddress.getByName(network).getAddress();
            if (remote.length != net.length || prefix < 0 || prefix > remote.length * 8) {
                return false;
            }
            int fullBytes = prefix / 8;
            int remainingBits = prefix % 8;
            for (int i = 0; i < fullBytes; i++) {
                if (remote[i] != net[i]) {
                    return false;
                }
            }
            if (remainingBits > 0) {
                int mask = 0xFF << (8 - remainingBits) & 0xFF;
                return (remote[fullBytes] & mask) == (net[fullBytes] & mask);
            }
            return true;
        } catch (UnknownHostException | NumberFormatException e) {
            return false;
        }
    }
}
