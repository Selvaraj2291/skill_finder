package com.skillfinder.controller;

import com.skillfinder.model.*;
import com.skillfinder.service.*;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "http://localhost:5173")
public class ApiController {
    private final ResumeParserService parser;
    private final JobService jobs;
    private final MatchingService matching;
    private ResumeProfile latestProfile;

    public ApiController(ResumeParserService parser, JobService jobs, MatchingService matching) {
        this.parser = parser; this.jobs = jobs; this.matching = matching;
    }

    @PostMapping(value="/resumes/upload", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResumeProfile upload(@RequestPart("file") MultipartFile file) throws Exception {
        if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024) throw new IllegalArgumentException("File is empty or exceeds 5 MB.");
        String name = Optional.ofNullable(file.getOriginalFilename()).orElse("").toLowerCase();
        if (!name.endsWith(".pdf") && !name.endsWith(".docx")) throw new IllegalArgumentException("Upload a PDF or DOCX file.");
        latestProfile = parser.parse(parser.extractText(file));
        return latestProfile;
    }

    @PostMapping("/resumes/parse-text")
    public ResumeProfile parseText(@RequestBody Map<String,String> body) {
        latestProfile = parser.parse(body.getOrDefault("text", ""));
        return latestProfile;
    }

    @GetMapping("/profile")
    public ResumeProfile profile() { return latestProfile; }

    @PutMapping("/profile")
    public ResumeProfile updateProfile(@RequestBody ResumeProfile profile) {
        latestProfile = profile; return latestProfile;
    }

    @GetMapping("/jobs")
    public List<Job> jobs(@RequestParam(required=false) String company,
                          @RequestParam(required=false) String location,
                          @RequestParam(required=false) String q,
                          @RequestParam(required=false) String workMode) {
        return jobs.search(company, location, q, workMode, null);
    }

    @GetMapping("/jobs/matches")
    public List<JobMatch> matches(@RequestParam(defaultValue="0") int minScore,
                                  @RequestParam(required=false) String company,
                                  @RequestParam(required=false) String location,
                                  @RequestParam(required=false) String q,
                                  @RequestParam(required=false) String workMode) {
        if (latestProfile == null) throw new IllegalStateException("Upload or paste a resume first.");
        List<Job> filtered = jobs.search(company, location, q, workMode, null);
        return matching.match(latestProfile, filtered, minScore);
    }
}
