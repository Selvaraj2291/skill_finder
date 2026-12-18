package com.skillfinder.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.skillfinder.model.Job;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.time.Instant;
import org.springframework.web.client.HttpClientErrorException;
import java.util.logging.Logger;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import java.time.Duration;

/**
 * Optional search-engine discovery source. It uses the documented SerpApi
 * Google Jobs engine; it does not scrape search pages or bypass access controls.
 */
@Service
public class SearchEngineJobDiscoveryService {
    private static final Logger LOG = Logger.getLogger(SearchEngineJobDiscoveryService.class.getName());
    private final RestClient http = buildHttpClient();
    private final String apiKey;
    private final List<String> queries;
    private final int maxPagesPerQuery;
    private volatile List<Job> cachedJobs = List.of();
    private volatile long lastAttemptMillis;
    private volatile long quotaCooldownUntilMillis;
    private final Map<String, Object> status = new ConcurrentHashMap<>();

    private RestClient buildHttpClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().requestFactory(factory).build();
    }

    public SearchEngineJobDiscoveryService(
            @Value("${app.jobs.serpapi-key:}") String apiKey,
            @Value("${app.jobs.discovery-queries:}") String configuredQueries,
            @Value("${app.jobs.discovery-pages-per-query:1}") int configuredMaxPages) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.queries = configuredQueries == null || configuredQueries.isBlank()
                ? List.of() : Arrays.stream(configuredQueries.split("\\|"))
                .map(String::trim).filter(q -> !q.isBlank()).distinct().limit(30).toList();
        this.maxPagesPerQuery = Math.max(1, Math.min(3, configuredMaxPages));
    }

    public synchronized List<Job> discover() {
        status.clear();
        if (apiKey.isBlank() || queries.isEmpty()) {
            status.put("enabled", false);
            status.put("reason", apiKey.isBlank() ? "SERPAPI_API_KEY is not configured" : "No discovery queries configured");
            status.put("jobs", 0);
            return List.of();
        }

        long now = System.currentTimeMillis();
        if (now < quotaCooldownUntilMillis) {
            status.put("enabled", true);
            status.put("cacheHit", true);
            status.put("quotaLimited", true);
            status.put("cooldownUntil", Instant.ofEpochMilli(quotaCooldownUntilMillis).toString());
            status.put("jobs", cachedJobs.size());
            status.put("reason", "SerpApi quota limit reached; retry is paused to protect the account quota.");
            return cachedJobs;
        }
        if (lastAttemptMillis > 0 && now - lastAttemptMillis < 86_400_000L) {
            status.put("enabled", true); status.put("cacheHit", true); status.put("jobs", cachedJobs.size());
            return cachedJobs;
        }
        lastAttemptMillis = now;
        Map<String, Job> discovered = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();
        int searches = 0;
        int pagesFetched = 0;
        int queriesAttempted = 0;
        boolean quotaLimited = false;
        int startIndex = (int) ((LocalDate.now(ZoneOffset.UTC).toEpochDay() * 2) % queries.size());
        for (int offset = 0; offset < Math.min(2, queries.size()); offset++) {
            String query = queries.get((startIndex + offset) % queries.size());
            queriesAttempted++;
            String nextPageToken = null;
            try {
                for (int page = 0; page < maxPagesPerQuery; page++) {
                    final String pageToken = nextPageToken;
                    JsonNode root = http.get().uri(uri -> {
                        var builder = uri.scheme("https").host("serpapi.com").path("/search.json")
                                .queryParam("engine", "google_jobs")
                                .queryParam("q", query)
                                .queryParam("location", "India")
                                .queryParam("google_domain", "google.co.in")
                                .queryParam("api_key", apiKey)
                                .queryParam("hl", "en").queryParam("gl", "in");
                        if (pageToken != null && !pageToken.isBlank()) {
                            builder.queryParam("next_page_token", pageToken);
                        }
                        return builder.build();
                    }).retrieve().body(JsonNode.class);
                    searches++;
                    pagesFetched++;
                    String apiError = value(root, "error");
                    if (!apiError.isBlank()) { errors.add(query + ": " + apiError); String lower = apiError.toLowerCase(Locale.ROOT); quotaLimited = lower.contains("quota") || lower.contains("rate limit") || lower.contains("too many requests") || lower.contains("run out of searches"); if (quotaLimited) break; }
                    JsonNode results = root == null ? null : root.path("jobs_results");
                    if (results != null && results.isArray()) {
                        for (JsonNode item : results) {
                            String title = value(item, "title");
                            String company = value(item, "company_name");
                            String location = value(item, "location");
                            String description = value(item, "description");
                            String applyUrl = firstApplyUrl(item);
                            if (title.isBlank() || company.isBlank() || !validHttpsUrl(applyUrl)
                                    || !isIndiaLocation(location)) continue;

                            String posted = normalizePostedDate(item.path("detected_extensions").path("posted_at").asText(""));
                            if (!isFreshPostedDate(posted)) continue;
                            String providerId = value(item, "job_id");
                            String identity = providerId.isBlank()
                                    ? normalize(company) + "|" + normalize(title) + "|" + normalize(location) + "|" + applyUrl
                                    : providerId;
                            String key = "google-jobs:" + identity;
                            String mode = value(item.path("detected_extensions"), "work_from_home")
                                    .equalsIgnoreCase("true") ? "Remote" : "Not specified";
                            List<String> skills = extractSkills(title + " " + description);
                            double[] experience = extractExperience(title + " " + description);
                            Job job = new Job(stableId(key), title, company, "Search engine listing",
                                    location.isBlank() ? "Not specified" : location, mode,
                                    experience[0], experience[1], "Not disclosed", "Not specified", posted, skills,
                                    "Not specified", applyUrl);
                            discovered.putIfAbsent(normalize(company) + "|" + normalize(title) + "|" +
                                    normalize(location), job);
                        }
                    }
                    nextPageToken = root == null ? "" : value(root.path("serpapi_pagination"), "next_page_token");
                    if (nextPageToken.isBlank()) break;
                }
            } catch (Exception ex) {
                errors.add(query + ": " + ex.getClass().getSimpleName());
                LOG.warning("Google Jobs discovery failed for a configured query (" + ex.getClass().getSimpleName() + ").");
                if (ex instanceof HttpClientErrorException.TooManyRequests) { quotaLimited = true; break; }
            }
            if (quotaLimited) break;
        }
        if (!discovered.isEmpty()) cachedJobs = List.copyOf(discovered.values());
        status.put("enabled", true);
        status.put("cacheHit", false);
        status.put("quotaLimited", quotaLimited);
        status.put("queriesAttempted", queriesAttempted);
        status.put("searches", searches);
        status.put("pagesFetched", pagesFetched);
        status.put("maxPagesPerQuery", maxPagesPerQuery);
        status.put("configuredQueries", queries.size());
        status.put("jobs", cachedJobs.size());
        status.put("errors", List.copyOf(errors));
        if (quotaLimited) {
            quotaCooldownUntilMillis = now + Duration.ofDays(7).toMillis();
            status.put("cooldownUntil", Instant.ofEpochMilli(quotaCooldownUntilMillis).toString());
            status.put("reason", "SerpApi quota/rate limit reached; cached results retained and retries paused for seven days.");
        }
        return cachedJobs;
    }

    static boolean isIndiaLocation(String location) {
        if (location == null || location.isBlank()) return false;
        String value = location.toLowerCase(Locale.ROOT);
        return value.contains("india") || value.matches(".*\\b(bengaluru|bangalore|chennai|hyderabad|pune|mumbai|delhi|gurugram|gurgaon|noida|kolkata|kochi|cochin|coimbatore|ahmedabad|jaipur|indore|mysuru|mysore|mangaluru|mangalore|lucknow|bhopal|nagpur|vadodara|surat|visakhapatnam|vizag|thiruvananthapuram|trivandrum)\\b.*");
    }

    static boolean isFreshPostedDate(String posted) {
        if (posted == null || posted.isBlank() || posted.equals("Not specified")) return false;
        try {
            LocalDate date = LocalDate.parse(posted);
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            return !date.isBefore(today.minusDays(30)) && !date.isAfter(today.plusDays(1));
        } catch (Exception ex) { return false; }
    }

    public Map<String, Object> getStatus() {
        return Map.copyOf(status.isEmpty() ? Map.of("enabled", false, "jobs", 0) : status);
    }

    private String firstApplyUrl(JsonNode item) {
        JsonNode options = item.path("apply_options");
        if (options.isArray()) {
            for (JsonNode option : options) {
                String link = value(option, "link");
                if (validHttpsUrl(link)) return link;
            }
        }
        JsonNode related = item.path("related_links");
        if (related.isArray()) {
            for (JsonNode link : related) {
                String url = value(link, "link");
                if (validHttpsUrl(url)) return url;
            }
        }
        return "";
    }

    private boolean validHttpsUrl(String value) {
        return value != null && value.matches("https://[^\\s]+");
    }

    private String value(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.path(field);
        return value == null || value.isMissingNode() || value.isNull() ? "" : value.asText("").trim();
    }

    static double[] extractExperience(String description) {
        String value = description == null ? "" : description.toLowerCase(Locale.ROOT);
        java.util.regex.Matcher range = java.util.regex.Pattern.compile(
                "(?<![a-z0-9])(\\d+(?:\\.\\d+)?)\\s*(?:-|–|—|to)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:years?|yrs?)").matcher(value);
        if (range.find()) {
            double lower = Double.parseDouble(range.group(1)), upper = Double.parseDouble(range.group(2));
            if (upper >= lower) return new double[]{lower, upper};
        }
        java.util.regex.Matcher minimum = java.util.regex.Pattern.compile(
                "(?:minimum(?:\\s+of)?|at least|min\\.?)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:\\+\\s*)?(?:years?|yrs?)|(?<![a-z0-9])(\\d+(?:\\.\\d+)?)\\s*\\+\\s*(?:years?|yrs?)").matcher(value);
        if (minimum.find()) {
            String number = minimum.group(1) != null ? minimum.group(1) : minimum.group(2);
            double lower = Double.parseDouble(number);
            return new double[]{lower, Math.max(lower, 15)};
        }
        return new double[]{0, 0};
    }

    private String normalizePostedDate(String raw) {
        if (raw == null || raw.isBlank()) return "Not specified";
        String value = raw.trim().toLowerCase(Locale.ROOT);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (value.contains("today") || value.contains("just posted")) return today.toString();
        if (value.contains("yesterday")) return today.minusDays(1).toString();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(\\d+)\\+?\\s*(hour|day|week|month)s?\\s+ago").matcher(value);
        if (matcher.find()) {
            long amount = Long.parseLong(matcher.group(1));
            long days = switch (matcher.group(2)) {
                case "hour" -> 0; case "week" -> amount * 7; case "month" -> amount * 30; default -> amount;
            };
            return today.minusDays(days).toString();
        }
        return "Not specified";
    }

    private List<String> extractSkills(String text) {
        String value = text == null ? "" : text.toLowerCase(Locale.ROOT);
        return List.of("Java", "Spring Boot", "Spring", "Hibernate", "SQL", "React",
                        "JavaScript", "Python", "AWS", "Azure", "Docker", "Kubernetes",
                        "Microservices", "Kafka", "REST API", "JUnit", "PostgreSQL")
                .stream().filter(skill -> value.contains(skill.toLowerCase(Locale.ROOT))).toList();
    }

    private String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private long stableId(String key) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            long result = 0;
            for (int i = 0; i < 8; i++) result = (result << 8) | (hash[i] & 255L);
            return result & Long.MAX_VALUE;
        } catch (Exception ex) {
            return (long) key.hashCode() & 0x7fffffffL;
        }
    }
}
