package com.skillfinder.service;

import com.skillfinder.model.ResumeProfile;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.*;

class ResumeParserServiceTest {

    private final ResumeParserService parser = new ResumeParserService();

    @Test
    void parseExtractsContactExperienceSkillsAndRole() {
        String resume = """
                Selva Raj
                Email: selva@example.com
                Phone: +91 9876543210
                Java Developer with 2.5 years of experience.
                Skills: Java, Spring Boot, SQL, Hibernate, REST API.
                Banking domain.
                """;

        ResumeProfile profile = parser.parse(resume);

        assertEquals("Selva Raj", profile.name());
        assertEquals("selva@example.com", profile.email());
        assertEquals("+91 9876543210", profile.phone());
        assertEquals(2.5, profile.totalExperienceYears(), 0.001);
        assertTrue(profile.skills().contains("Java"));
        assertTrue(profile.skills().contains("Spring Boot"));
        assertTrue(profile.inferredRoles().contains("Java Developer"));
        assertTrue(profile.domains().contains("Banking"));
        assertEquals("Early career", profile.seniority());
    }

    @Test
    void parseHandlesNullAndBlankTextWithoutThrowing() {
        ResumeProfile nullProfile = assertDoesNotThrow(() -> parser.parse(null));
        ResumeProfile blankProfile = assertDoesNotThrow(() -> parser.parse("   \n  "));

        assertEquals("Candidate", nullProfile.name());
        assertEquals("", nullProfile.email());
        assertEquals(0.0, nullProfile.totalExperienceYears(), 0.001);
        assertEquals("Candidate", blankProfile.name());
    }

    @Test
    void parseLimitsSummaryTo240Characters() {
        String input = "Java Developer\n" + "x".repeat(500);

        ResumeProfile profile = parser.parse(input);

        assertEquals(240, profile.summary().length());
    }

    @Test
    void parseRecognizesFiveOrMoreYearsAsMidLevel() {
        ResumeProfile profile = parser.parse("Software Engineer with 5 years experience");

        assertEquals(5.0, profile.totalExperienceYears(), 0.001);
        assertEquals("Mid-level", profile.seniority());
    }

    @Test
    void extractTextRejectsUnsupportedFileExtension() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.txt", "text/plain", "plain text".getBytes()
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> parser.extractText(file)
        );

        assertEquals("Only PDF and DOCX files are supported.", exception.getMessage());
    }
}
