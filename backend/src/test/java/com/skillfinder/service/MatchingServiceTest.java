package com.skillfinder.service;

import com.skillfinder.model.Job;
import com.skillfinder.model.JobMatch;
import com.skillfinder.model.ResumeProfile;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MatchingServiceTest {

    private final MatchingService matching = new MatchingService();

    private ResumeProfile profile(double years, List<String> skills) {
        return new ResumeProfile(
                "Candidate", "candidate@example.com", "", "", years,
                skills, List.of(), List.of(), List.of("Java Developer"),
                List.of("Banking"), List.of(), List.of(), List.of(), List.of(),
                List.of("Java Developer"), years >= 5 ? "Mid-level" : "Early career"
        );
    }

    private Job job(Long id, String title, double minExperience, List<String> skills) {
        return new Job(id, title, "Example Co", "Product", "Chennai, Tamil Nadu",
                "Hybrid", minExperience, 6, "Not specified", "Full-time", "Today",
                skills, "Banking", "https://example.com/careers");
    }

    @Test
    void matchIsCaseInsensitiveAndReturnsMatchedAndMissingSkills() {
        Job job = job(1L, "Java Developer", 2, List.of("JAVA", "Spring Boot", "SQL"));

        List<JobMatch> results = matching.match(
                profile(2, List.of("Java", "spring boot")), List.of(job), 0
        );

        assertEquals(1, results.size());
        assertEquals(List.of("JAVA", "Spring Boot"), results.get(0).matchedSkills());
        assertEquals(List.of("SQL"), results.get(0).missingSkills());
        assertTrue(results.get(0).score() >= 0 && results.get(0).score() <= 100);
    }

    @Test
    void matchFiltersResultsBelowMinimumScore() {
        Job job = job(1L, "Java Developer", 2, List.of("Java", "Spring Boot"));

        List<JobMatch> results = matching.match(
                profile(0, List.of()), List.of(job), 100
        );

        assertTrue(results.isEmpty());
    }

    @Test
    void matchSortsResultsByScoreDescending() {
        Job strongMatch = job(1L, "Java Developer", 2, List.of("Java", "Spring Boot"));
        Job weakMatch = job(2L, "Backend Engineer", 5, List.of("Python", "AWS", "Docker"));

        List<JobMatch> results = matching.match(
                profile(3, List.of("Java", "Spring Boot")), List.of(weakMatch, strongMatch), 0
        );

        assertEquals(2, results.size());
        assertTrue(results.get(0).score() >= results.get(1).score());
    }

    @Test
    void matchReturnsEmptyListForNoJobs() {
        assertTrue(matching.match(profile(2, List.of("Java")), List.of(), 0).isEmpty());
    }

    @Test
    void matchHandlesJobWithNoRequiredSkills() {
        Job job = job(1L, "Java Developer", 0, List.of());

        List<JobMatch> results = matching.match(profile(1, List.of("Java")), List.of(job), 0);

        assertEquals(1, results.size());
        assertTrue(results.get(0).matchedSkills().isEmpty());
        assertTrue(results.get(0).missingSkills().isEmpty());
        assertTrue(results.get(0).reason().contains("0 of 0"));
    }
}
