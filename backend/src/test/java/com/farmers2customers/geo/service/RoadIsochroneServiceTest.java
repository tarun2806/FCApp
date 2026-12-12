package com.farmers2customers.geo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class RoadIsochroneServiceTest {

    @Test
    void fallsBackToCircleWhenRoutingUrlIsBlank() {
        RoadIsochroneService svc = new RoadIsochroneService("");
        var res = svc.compute(12.9116, 77.6474, 3.0);
        assertEquals(3.0, res.radiusKm());
        assertEquals("STRAIGHT_LINE_FALLBACK", res.mode());
        assertEquals(32, res.points().size());
        assertFalse(res.points().isEmpty());
    }
}
