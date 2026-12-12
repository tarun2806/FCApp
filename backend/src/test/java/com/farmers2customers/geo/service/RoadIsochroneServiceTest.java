package com.farmers2customers.geo.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.farmers2customers.geo.service.RoadIsochroneService.Point;

class RoadIsochroneServiceTest {

    private static RoadIsochroneService mockedService(MockRestServiceServer[] outServer) {
        RestClient.Builder builder = RestClient.builder();
        outServer[0] = MockRestServiceServer.bindTo(builder).build();
        return new RoadIsochroneService("http://osrm.local", builder.build());
    }

    @Test
    void fallsBackToCircleWhenRoutingUrlIsBlank() {
        RoadIsochroneService svc = new RoadIsochroneService("");
        var res = svc.compute(12.9116, 77.6474, 3.0);
        assertEquals(3.0, res.radiusKm());
        assertEquals("STRAIGHT_LINE_FALLBACK", res.mode());
        assertEquals(32, res.points().size());
        assertValidPolygon(res.points());
    }

    @Test
    void validOsrmResponseReturnsRoadNetworkPolygon() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        RoadIsochroneService svc = mockedService(holder);

        List<Double> row = new ArrayList<>();
        row.add(0.0);
        for (int b = 0; b < 16; b++) {
            row.add(1100.0);
            row.add(1800.0);
            row.add(2500.0);
            row.add(3100.0);
            row.add(3800.0);
        }
        String json = "{\"code\":\"Ok\",\"distances\":[" + row + "]}";
        holder[0].expect(requestTo(Matchers.startsWith("http://osrm.local/table/v1/driving/")))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        var res = svc.compute(12.9116, 77.6474, 3.0);
        assertEquals("ROAD_NETWORK", res.mode());
        assertEquals(16, res.points().size());
        assertValidPolygon(res.points());
        holder[0].verify();
    }

    @Test
    void fallsBackOn4xx5xxAndTimeoutAndInvalidJson() {
        for (int scenario = 0; scenario < 4; scenario++) {
            MockRestServiceServer[] holder = new MockRestServiceServer[1];
            RoadIsochroneService svc = mockedService(holder);
            var exp = holder[0].expect(requestTo(Matchers.startsWith("http://osrm.local/table/v1/driving/")));
            switch (scenario) {
                case 0 -> exp.andRespond(withBadRequest());
                case 1 -> exp.andRespond(withServerError());
                case 2 -> exp.andRespond(withSuccess("{not-json", MediaType.APPLICATION_JSON));
                case 3 -> exp.andRespond(req -> {
                    throw new ResourceAccessException("Read timed out", new SocketTimeoutException("Read timed out"));
                });
            }
            var res = svc.compute(12.9116, 77.6474, 3.0);
            assertEquals("STRAIGHT_LINE_FALLBACK", res.mode());
            assertEquals(32, res.points().size());
            assertValidPolygon(res.points());
        }
    }

    @Test
    void fallsBackWhenDistancesMissingOrAllNullOrUnreachable() {
        String[] payloads = {
                "{\"code\":\"NoTable\"}",
                "{\"code\":\"Ok\"}",
                "{\"code\":\"Ok\",\"distances\":[]}",
                "{\"code\":\"Ok\",\"distances\":[[0.0, null, null]]}",
        };
        for (String payload : payloads) {
            MockRestServiceServer[] holder = new MockRestServiceServer[1];
            RoadIsochroneService svc = mockedService(holder);
            holder[0].expect(requestTo(Matchers.startsWith("http://osrm.local/table/v1/driving/")))
                    .andRespond(withSuccess(payload, MediaType.APPLICATION_JSON));
            var res = svc.compute(12.9116, 77.6474, 3.0);
            assertEquals("STRAIGHT_LINE_FALLBACK", res.mode());
            assertEquals(32, res.points().size());
        }
    }

    @Test
    void handlesPartialAndZeroAndNonMonotonicDistances() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        RoadIsochroneService svc = mockedService(holder);

        List<String> row = new ArrayList<>();
        row.add("0.0");
        for (int b = 0; b < 16; b++) {
            if (b == 0) {
                row.add("0"); row.add("null"); row.add("2900"); row.add("2500"); row.add("4200");
            } else {
                row.add("900"); row.add("1700"); row.add("2400"); row.add("2950"); row.add("3600");
            }
        }
        String json = "{\"code\":\"Ok\",\"distances\":[[" + String.join(",", row) + "]]}";
        holder[0].expect(requestTo(Matchers.startsWith("http://osrm.local/table/v1/driving/")))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        var res = svc.compute(12.9116, 77.6474, 3.0);
        assertEquals("ROAD_NETWORK", res.mode());
        assertEquals(16, res.points().size());
        assertValidPolygon(res.points());
    }

    @Test
    void supportsLargeRadiusWithoutInvalidCoordinates() {
        RoadIsochroneService svc = new RoadIsochroneService("");
        var res = svc.compute(12.9116, 77.6474, 50.0);
        assertEquals(32, res.points().size());
        assertValidPolygon(res.points());
    }

    @Test
    void rejectsInvalidCoordinatesAndRadius() {
        RoadIsochroneService svc = new RoadIsochroneService("");
        assertThrows(IllegalArgumentException.class, () -> svc.compute(95.0, 77.64, 3.0));
        assertThrows(IllegalArgumentException.class, () -> svc.compute(12.91, 185.0, 3.0));
        assertThrows(IllegalArgumentException.class, () -> svc.compute(Double.NaN, 77.64, 3.0));
        assertThrows(IllegalArgumentException.class, () -> svc.compute(12.91, 77.64, 0.1));
        assertThrows(IllegalArgumentException.class, () -> svc.compute(12.91, 77.64, 60.0));
    }

    @Test
    void drivingDistancesKmHandlesValidNullNegativeAndEmptyOrigins() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        RoadIsochroneService svc = mockedService(holder);

        assertNull(svc.drivingDistancesKm(12.91, 77.64, List.of()));

        holder[0].expect(requestTo(Matchers.startsWith("http://osrm.local/table/v1/driving/")))
                .andRespond(withSuccess(
                        "{\"code\":\"Ok\",\"distances\":[[3450.0],[null],[-50.0],[0.0]]}",
                        MediaType.APPLICATION_JSON));

        List<BigDecimal> out = svc.drivingDistancesKm(12.91, 77.64, List.of(
                new Point(12.92, 77.65),
                new Point(12.93, 77.66),
                new Point(12.94, 77.67),
                new Point(12.91, 77.64)));
        assertNotNull(out);
        assertEquals(4, out.size());
        assertEquals(new BigDecimal("3.45"), out.get(0));
        assertNull(out.get(1));
        assertNull(out.get(2));
        assertEquals(new BigDecimal("0.00"), out.get(3));

        assertThrows(IllegalArgumentException.class,
                () -> svc.drivingDistancesKm(12.91, 77.64, List.of(new Point(91.0, 77.0))));
    }

    private static void assertValidPolygon(List<Point> pts) {
        assertFalse(pts.isEmpty());
        for (Point p : pts) {
            assertTrue(Double.isFinite(p.lat()) && p.lat() >= -90.0 && p.lat() <= 90.0);
            assertTrue(Double.isFinite(p.lng()) && p.lng() >= -180.0 && p.lng() <= 180.0);
        }
    }
}
