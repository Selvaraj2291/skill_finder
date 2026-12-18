package com.skillfinder.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JobProviderValidationTest {

    @Test
    void serpApiRequiresAnIndianLocation() {
        assertTrue(SearchEngineJobDiscoveryService.isIndiaLocation("Bengaluru, Karnataka, India"));
        assertTrue(SearchEngineJobDiscoveryService.isIndiaLocation("Chennai"));
        assertFalse(SearchEngineJobDiscoveryService.isIndiaLocation("Sydney, Australia"));
        assertFalse(SearchEngineJobDiscoveryService.isIndiaLocation("Remote"));
        assertFalse(SearchEngineJobDiscoveryService.isIndiaLocation(""));
    }

    @Test
    void serpApiRequiresAValidRecentPostingDate() {
        assertTrue(SearchEngineJobDiscoveryService.isFreshPostedDate(java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString()));
        assertFalse(SearchEngineJobDiscoveryService.isFreshPostedDate("Not specified"));
        assertFalse(SearchEngineJobDiscoveryService.isFreshPostedDate("not-a-date"));
        assertFalse(SearchEngineJobDiscoveryService.isFreshPostedDate(
                java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(31).toString()));
    }

    @Test
    void workdayDoesNotLeakOverseasOrUnknownLocationsIntoIndiaResults() {
        assertTrue(ExternalJobFeedService.isIndiaWorkdayLocation("Chennai, India"));
        assertTrue(ExternalJobFeedService.isIndiaWorkdayLocation("Bengaluru"));
        assertFalse(ExternalJobFeedService.isIndiaWorkdayLocation("Sydney, Australia"));
        assertFalse(ExternalJobFeedService.isIndiaWorkdayLocation("Not specified"));
        assertFalse(ExternalJobFeedService.isIndiaWorkdayLocation("Remote"));
    }
}
