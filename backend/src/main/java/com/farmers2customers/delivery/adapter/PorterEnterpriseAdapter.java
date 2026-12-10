package com.farmers2customers.delivery.adapter;

import org.springframework.stereotype.Component;

/** PORTER_ENTERPRISE carrier adapter — last resort in the waterfall. */
@Component
public class PorterEnterpriseAdapter extends ExternalProviderAdapter {

    public PorterEnterpriseAdapter() {
        super("PORTER_ENTERPRISE", "Porter Enterprise");
    }
}
