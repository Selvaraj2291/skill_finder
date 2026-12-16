package com.skillfinder.model;

import java.util.List;

public record Job(
    Long id, String title, String company, String companyType, String location,
    String workMode, double minExperience, double maxExperience, String salary,
    String jobType, String postedDate, List<String> skills, String domain, String applyUrl
) {}
