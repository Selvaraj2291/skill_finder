package com.skillfinder.service;

import com.skillfinder.model.*;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class MatchingService {
    public List<JobMatch> match(ResumeProfile profile, List<Job> jobs, int minimumScore) {
        Set<String> candidate = new HashSet<>();
        profile.skills().forEach(s -> candidate.add(s.toLowerCase()));
        List<JobMatch> results = new ArrayList<>();
        for (Job job : jobs) {
            List<String> matched = job.skills().stream().filter(s -> candidate.contains(s.toLowerCase())).toList();
            List<String> missing = job.skills().stream().filter(s -> !candidate.contains(s.toLowerCase())).toList();
            double skill = job.skills().isEmpty() ? 0 : 40.0 * matched.size() / job.skills().size();
            double exp = profile.totalExperienceYears() >= job.minExperience() ? 25 : Math.max(0, 25 * profile.totalExperienceYears() / Math.max(1, job.minExperience()));
            double title = profile.inferredRoles().stream().anyMatch(r -> job.title().toLowerCase().contains(r.toLowerCase().replace("developer"," ").trim())) ? 15 : 7;
            double domain = profile.domains().stream().anyMatch(d -> d.equalsIgnoreCase(job.domain())) ? 10 : 5;
            double location = 10;
            int score = (int)Math.round(Math.min(100, skill + exp + title + domain + location));
            String gap = profile.totalExperienceYears() >= job.minExperience() ? "No minimum-experience gap" : String.format(Locale.US, "%.1f years below the minimum", job.minExperience() - profile.totalExperienceYears());
            String reason = matched.size() + " of " + job.skills().size() + " listed skills match; experience " + profile.totalExperienceYears() + " years versus " + job.minExperience() + "–" + job.maxExperience() + " required.";
            if (score >= minimumScore) results.add(new JobMatch(job, score, matched, missing, gap, reason));
        }
        results.sort(Comparator.comparingInt(JobMatch::score).reversed());
        return results;
    }
}
