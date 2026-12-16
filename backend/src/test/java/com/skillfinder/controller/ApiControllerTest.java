package com.skillfinder.controller;

import com.skillfinder.model.Job;
import com.skillfinder.model.ResumeProfile;
import com.skillfinder.service.JobService;
import com.skillfinder.service.MatchingService;
import com.skillfinder.service.ResumeParserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ApiController.class)
class ApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ResumeParserService parser;

    @MockitoBean
    private JobService jobs;

    @MockitoBean
    private MatchingService matching;

    private ResumeProfile sampleProfile() {
        return new ResumeProfile(
                "Test Candidate", "test@example.com", "9876543210", "Java developer",
                2.0, List.of("Java"), List.of(), List.of(), List.of("Java Developer"),
                List.of("IT"), List.of(), List.of(), List.of(), List.of(),
                List.of("Java Developer"), "Early career"
        );
    }

    @Test
    void getJobsReturnsJobList() throws Exception {
        Job job = new Job(1L, "Java Developer", "Example Co", "Product",
                "Chennai, Tamil Nadu", "Hybrid", 2, 5, "Not specified",
                "Full-time", "Today", List.of("Java"), "IT",
                "https://example.com/careers");
        when(jobs.search(null, null, null, null, null)).thenReturn(List.of(job));

        mockMvc.perform(get("/api/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Java Developer"))
                .andExpect(jsonPath("$[0].company").value("Example Co"));
    }

    @Test
    void parseTextReturnsParsedProfile() throws Exception {
        when(parser.parse("Java developer with 2 years experience")).thenReturn(sampleProfile());

        mockMvc.perform(post("/api/resumes/parse-text")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Java developer with 2 years experience\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test Candidate"))
                .andExpect(jsonPath("$.totalExperienceYears").value(2.0));
    }

    @Test
    void matchesWithoutResumeReturnsConflictWithUsefulMessage() throws Exception {
        mockMvc.perform(get("/api/jobs/matches"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Upload or paste a resume first."));
    }

    @Test
    void uploadRejectsUnsupportedFileTypeWithBadRequest() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.txt", "text/plain", "plain text".getBytes()
        );

        mockMvc.perform(multipart("/api/resumes/upload").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Upload a PDF or DOCX file."));
    }

    @Test
    void uploadRejectsEmptyFileWithBadRequest() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.pdf", "application/pdf", new byte[0]
        );

        mockMvc.perform(multipart("/api/resumes/upload").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("File is empty or exceeds 5 MB."));
    }
}
