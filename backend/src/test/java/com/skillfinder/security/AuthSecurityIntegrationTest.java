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
}
