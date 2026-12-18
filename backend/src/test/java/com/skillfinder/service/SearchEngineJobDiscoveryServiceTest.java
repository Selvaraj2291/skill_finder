package com.skillfinder.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SearchEngineJobDiscoveryServiceTest {

    @Test
    void discoveryIsSafelyDisabledWhenApiKeyIsMissing() {
        SearchEngineJobDiscoveryService service =
                new SearchEngineJobDiscoveryService("", "Java developer jobs India|Spring Boot jobs India", 2);

        assertTrue(service.discover().isEmpty());
        assertEquals(Boolean.FALSE, service.getStatus().get("enabled"));
        assertEquals(0, service.getStatus().get("jobs"));
        assertEquals("SERPAPI_API_KEY is not configured", service.getStatus().get("reason"));
    }

    @Test
    void discoveryIsSafelyDisabledWhenNoQueriesAreConfigured() {
        SearchEngineJobDiscoveryService service =
                new SearchEngineJobDiscoveryService("test-key", "  ", 2);

        assertEquals(List.of(), service.discover());
        assertEquals(Boolean.FALSE, service.getStatus().get("enabled"));
        assertEquals("No discovery queries configured", service.getStatus().get("reason"));
    }

    @Test
    void queryListIsAcceptedWithoutMakingNetworkCallsWhenKeyIsMissing() {
        SearchEngineJobDiscoveryService service =
                new SearchEngineJobDiscoveryService(null, "Java developer jobs India|Java developer jobs India||", 2);

        assertTrue(service.discover().isEmpty());
        assertEquals(0, service.getStatus().get("jobs"));
    }
    @Test
    void extractsExperienceFromJobTitleAsWellAsDescription() {
        assertArrayEquals(new double[]{2, 5},
                SearchEngineJobDiscoveryService.extractExperience("Senior Engineer - 2–5 years"));
    }

    @Test
    void extractsExplicitExperienceRangesAndMinimumsFromSearchListings() {
        assertArrayEquals(new double[]{2, 5},
                SearchEngineJobDiscoveryService.extractExperience("Requires 2-5 years of relevant experience"));
        assertArrayEquals(new double[]{3, 15},
                SearchEngineJobDiscoveryService.extractExperience("Minimum 3 years experience"));
        assertArrayEquals(new double[]{0, 0},
                SearchEngineJobDiscoveryService.extractExperience("Experience not specified"));
    }

}
