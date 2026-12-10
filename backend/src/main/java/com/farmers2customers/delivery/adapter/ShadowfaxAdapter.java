package com.farmers2customers.delivery.adapter;

import org.springframework.stereotype.Component;

/** SHADOWFAX carrier adapter — waterfall priority after SHIPROCKET_QUICK. */
@Component
public class ShadowfaxAdapter extends ExternalProviderAdapter {

    public ShadowfaxAdapter() {
        super("SHADOWFAX", "Shadowfax");
    }
}
