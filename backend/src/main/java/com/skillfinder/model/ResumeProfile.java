package com.skillfinder.model;

import java.util.List;

public record ResumeProfile(
    String name, String email, String phone, String summary,
    double totalExperienceYears, List<String> skills, List<String> softSkills,
    List<String> tools, List<String> jobTitles, List<String> domains,
    List<String> education, List<String> certifications,
    List<String> projects, List<String> achievements, List<String> inferredRoles,
    String seniority
) {}
