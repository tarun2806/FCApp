package com.farmers2customers.delivery.adapter;

import org.springframework.stereotype.Component;

/** SHIPROCKET_QUICK carrier adapter — waterfall priority after OWN_FLEET. */
@Component
public class ShiproocketQuickAdapter extends ExternalProviderAdapter {

    public ShiproocketQuickAdapter() {
        super("SHIPROCKET_QUICK", "Shiprocket Quick");
    }
}
