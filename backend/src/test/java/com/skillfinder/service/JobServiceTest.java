package com.skillfinder.service;

import com.skillfinder.model.Job;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JobServiceTest {
    private final ExternalJobFeedService feeds = mock(ExternalJobFeedService.class);
    private final JobService jobs = new JobService(feeds);

    private Job job(Long id, String company, String location) {
        return new Job(id, "Java Software Engineer", company, "Verified live listing",
                location, "Hybrid", 2, 5, "Not disclosed", "Full-time", "Recently",
                List.of("Java", "Spring Boot"), "IT",
                "https://example.com/jobs/" + id);
    }

    @Test
    void blankFiltersReturnAllEmployersAndLocations() {
        when(feeds.getJobs()).thenReturn(List.of(
                job(1L, "Accenture", "Chennai, India"),
                job(2L, "Accenture", "Not specified"),
                job(3L, "Startup", null)
        ));

        assertEquals(3, jobs.search(null, null, null, null, null).size());
    }

    @Test
    void companyFilterIgnoresCaseAndSurroundingWhitespace() {
        when(feeds.getJobs()).thenReturn(List.of(
                job(1L, "Accenture", "Chennai, India"),
                job(2L, "Accenture", "Not specified"),
                job(3L, "Another Company", "Chennai, India")
        ));

        assertEquals(2, jobs.search("  ACCENTURE  ", null, null, null, null).size());
    }

    @Test
    void locationFilterDoesNotThrowWhenOtherJobsHaveMissingLocations() {
        when(feeds.getJobs()).thenReturn(List.of(
                job(1L, "Accenture", "Chennai, India"),
                job(2L, "Accenture", null)
        ));

        assertEquals(1, jobs.search(null, "Chennai", null, null, null).size());
    }

    @Test
    void queryFilterIsCaseInsensitiveAndWhitespaceTolerant() {
        when(feeds.getJobs()).thenReturn(List.of(
                job(1L, "Accenture", "Chennai, India"),
                new Job(2L, "Data Engineer", "Other Co", "Verified live listing", "Pune, India", "Hybrid", 2, 5, "Not disclosed", "Full-time", "Recently", List.of("Python"), "IT", "https://example.com/jobs/2")
        ));

        assertEquals(1, jobs.search(null, null, "  JAVA  ", null, null).size());
    }
    @Test
    void excludesKnownPostingsOlderThanThirtyDays() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Job recent = new Job(10L, "Java Engineer", "Recent Co", "Verified live listing", "India", "Remote", 0, 0, "Not disclosed", "Full-time", today.minusDays(20).toString(), List.of("Java"), "IT", "https://example.com/recent");
        Job old = new Job(11L, "Java Engineer", "Old Co", "Verified live listing", "India", "Remote", 0, 0, "Not disclosed", "Full-time", today.minusDays(45).toString(), List.of("Java"), "IT", "https://example.com/old");
        when(feeds.getJobs()).thenReturn(List.of(recent, old));
        assertEquals(List.of(recent), jobs.search(null, null, null, null, null));
    }

    @Test
    void keepsLiveEmployerListingsWhenPostingDateIsNotProvided() {
        when(feeds.getJobs()).thenReturn(List.of(job(12L, "Employer", "India")));
        assertEquals(1, jobs.search(null, null, null, null, null).size());
    }
    @Test
    void workModeFilterIgnoresJobsWithMissingWorkModeInsteadOfFailing() {
        Job missingMode = new Job(13L, "Java Engineer", "Employer", "Verified live listing",
                "India", null, 0, 0, "Not disclosed", "Full-time", "Recently",
                List.of("Java"), "IT", "https://example.com/jobs/13");
        when(feeds.getJobs()).thenReturn(List.of(missingMode));
        assertEquals(0, jobs.search(null, null, null, "Remote", null).size());
    }

}
