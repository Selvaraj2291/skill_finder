package com.skillfinder.model;

import java.util.List;

public record JobMatch(
    Job job, int score, List<String> matchedSkills, List<String> missingSkills,
    String experienceGap, String reason
) {}
