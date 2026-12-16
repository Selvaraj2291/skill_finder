package com.skillfinder.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:skillfinder-auth-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "spring.h2.console.enabled=false"
})
@AutoConfigureMockMvc
class AuthSecurityIntegrationTest {

    @Autowired MockMvc mvc;

    private String register(String email) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPass123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        String json = result.getResponse().getContentAsString();
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(json).get("token").asText();
    }

    @Test
    void privateEndpointsRejectRequestsWithoutToken() throws Exception {
        mvc.perform(get("/api/profile")).andExpect(status().isUnauthorized());
    }

    @Test
    void registeredUsersReceiveTokensAndTheirProfilesRemainIsolated() throws Exception {
        String firstToken = register("first@example.com");
        String secondToken = register("second@example.com");

        mvc.perform(post("/api/resumes/parse-text")
                        .header("Authorization", "Bearer " + firstToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Java Developer with 3 years experience\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Java Developer with 3 years experience"));

        mvc.perform(get("/api/profile").header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalExperienceYears").value(3.0));

        mvc.perform(get("/api/profile").header("Authorization", "Bearer " + secondToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("No resume profile found. Upload or paste a resume first."));
    }

    @Test
    void registrationRejectsShortPasswords() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"weak@example.com\",\"password\":\"123\"}"))
                .andExpect(status().isBadRequest());
    }
    @Test
    void savedJobsAndApplicationsAreIsolatedBetweenAccounts() throws Exception {
        String firstToken = register("owner@example.com");
        String secondToken = register("visitor@example.com");
        String jobJson = """
                {"id":901,"title":"Java Engineer","company":"Example","companyType":"Product",
                 "location":"Chennai","workMode":"Hybrid","minExperience":2,"maxExperience":5,
                 "salary":"Not specified","jobType":"Full-time","postedDate":"Today",
                 "skills":["Java","Spring Boot"],"domain":"IT","applyUrl":"https://example.com/jobs"}
                """;
        mvc.perform(post("/api/saved-jobs").header("Authorization", "Bearer " + firstToken)
                        .contentType(MediaType.APPLICATION_JSON).content(jobJson))
                .andExpect(status().isOk());
        mvc.perform(get("/api/saved-jobs").header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(901));
        mvc.perform(get("/api/saved-jobs").header("Authorization", "Bearer " + secondToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());

        String applicationJson = """
                {"job":{"id":902,"title":"Java Engineer","company":"Example","companyType":"Product",
                 "location":"Chennai","workMode":"Hybrid","minExperience":2,"maxExperience":5,
                 "salary":"Not specified","jobType":"Full-time","postedDate":"Today",
                 "skills":["Java"],"domain":"IT","applyUrl":"https://example.com/jobs"},
                 "status":"Applied","appliedDate":"2026-12-16","notes":"Submitted online"}
                """;
        MvcResult created = mvc.perform(post("/api/applications")
                        .header("Authorization", "Bearer " + firstToken)
                        .contentType(MediaType.APPLICATION_JSON).content(applicationJson))
                .andExpect(status().isOk()).andReturn();
        long applicationId = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(created.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(patch("/api/applications/" + applicationId)
                        .header("Authorization", "Bearer " + secondToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"Offer\",\"notes\":\"unauthorized update\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/applications").header("Authorization", "Bearer " + firstToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("Applied"));
        mvc.perform(get("/api/applications").header("Authorization", "Bearer " + secondToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void loginIssuesTokenAndRejectsIncorrectPassword() throws Exception {
        register("login@example.com");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"login@example.com\",\"password\":\"StrongPass123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"login@example.com\",\"password\":\"WrongPass123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Email or password is incorrect."));
    }

}
