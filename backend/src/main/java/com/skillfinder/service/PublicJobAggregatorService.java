package com.skillfinder.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillfinder.model.Job;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.logging.Logger;

/**
 * Aggregates public job feeds and India-focused commercial job APIs.
 * Credentials are read only from environment-backed Spring properties.
 */
@Service
public class PublicJobAggregatorService {
    private static final Logger LOG = Logger.getLogger(PublicJobAggregatorService.class.getName());
    private static final int MAX_AGE_DAYS = 30;
    private static final List<String> INDIA_QUERIES = List.of(
        "software developer", "Java developer", "data analyst", "business analyst",
        "QA tester", "cloud engineer", "project manager", "sales executive",
        "customer support", "accountant", "marketing executive", "fresher graduate"
    );
    private final RestClient http = RestClient.builder().build();
    private final ObjectMapper mapper = new ObjectMapper();
    private final String adzunaAppId;
    private final String adzunaAppKey;
    private final String joobleApiKey;

    public PublicJobAggregatorService(
            @Value("${ADZUNA_APP_ID:}") String adzunaAppId,
            @Value("${ADZUNA_APP_KEY:}") String adzunaAppKey,
            @Value("${JOOBLE_API_KEY:}") String joobleApiKey) {
        this.adzunaAppId = adzunaAppId == null ? "" : adzunaAppId.trim();
        this.adzunaAppKey = adzunaAppKey == null ? "" : adzunaAppKey.trim();
        this.joobleApiKey = joobleApiKey == null ? "" : joobleApiKey.trim();
    }

    public List<Job> discover(Map<String,Integer> sourceCounts, Map<String,String> errors) {
        Map<Long,Job> jobs = new LinkedHashMap<>();
        // India-specific sources are queried first; public remote feeds supplement them.
        fetchAdzunaIndia(jobs, sourceCounts, errors);
        fetchJoobleIndia(jobs, sourceCounts, errors);
        fetchArbeitnow(jobs, sourceCounts, errors);
        fetchRemotive(jobs, sourceCounts, errors);
        fetchRemoteOk(jobs, sourceCounts, errors);
        fetchJobicy(jobs, sourceCounts, errors);
        return List.copyOf(jobs.values());
    }

    private JsonNode get(String url) {
        try {
            String body = http.get().uri(url).header("User-Agent","SkillFinder/1.0 (job discovery)")
                    .retrieve().body(String.class);
            return mapper.readTree(body);
        } catch (Exception ex) { throw new IllegalStateException(ex.getClass().getSimpleName()); }
    }

    private void fetchAdzunaIndia(Map<Long,Job> out, Map<String,Integer> counts, Map<String,String> errors) {
        if (adzunaAppId.isBlank() || adzunaAppKey.isBlank()) {
            errors.put("Adzuna India", "Missing ADZUNA_APP_ID or ADZUNA_APP_KEY");
            return;
        }
        int added = 0;
        int accentureAdded = 0;
        try {
            // A dedicated company-name search complements role-based queries. This is
            // important when users filter by a large employer such as Accenture.
            List<String> queries = new ArrayList<>();
            queries.add("Accenture");
            queries.addAll(INDIA_QUERIES);
            for (String query : queries) {
                String url = UriComponentsBuilder.fromUriString("https://api.adzuna.com/v1/api/jobs/in/search/1")
                    .queryParam("app_id", adzunaAppId).queryParam("app_key", adzunaAppKey)
                    .queryParam("results_per_page", 50).queryParam("what", query)
                    .queryParam("where", "India").queryParam("sort_by", "date")
                    .queryParam("max_days_old", MAX_AGE_DAYS).queryParam("content-type", "application/json")
                    .build().encode().toUriString();
                JsonNode root = get(url);
                JsonNode results = root.path("results");
                if (!results.isArray()) continue;
                for (JsonNode n : results) {
                    String title = t(n, "title");
                    String company = n.path("company").path("display_name").asText("");
                    String location = n.path("location").path("display_name").asText("");
                    String applyUrl = t(n, "redirect_url");
                    String posted = date(t(n, "created"));
                    if (!isIndiaLocation(location) || !isFreshPostedDate(posted)) continue;
                    boolean companySearch = query.equals("Accenture");
                    if (companySearch && !isAccentureCompany(company)) continue;
                    if (add(out, "Adzuna", title, company, location, t(n, "description"), applyUrl,
                        posted, List.of(), counts)) {
                        added++;
                        if (isAccentureCompany(company)) accentureAdded++;
                    }
                }
            }
            counts.put("Adzuna India", added);
            counts.put("Accenture Adzuna", accentureAdded);
            if (added == 0) errors.put("Adzuna India", "API responded successfully but returned no usable India vacancies");
        } catch (Exception ex) {
            errors.put("Adzuna India", safeError(ex));
            LOG.warning("Adzuna India feed unavailable: " + safeError(ex));
        }
    }

    private void fetchJoobleIndia(Map<Long,Job> out, Map<String,Integer> counts, Map<String,String> errors) {
        if (joobleApiKey.isBlank()) {
            errors.put("Jooble India", "Missing JOOBLE_API_KEY");
            return;
        }
        int added = 0;
        int accentureAdded = 0;
        try {
            // Keep this bounded well below Jooble's documented 100 requests/day/key allowance.
            // Reserve one of the eight daily calls for company-name discovery.
            List<String> queries = new ArrayList<>();
            queries.add("Accenture");
            queries.addAll(INDIA_QUERIES.subList(0, 7));
            for (String query : queries) {
                boolean companySearch = query.equals("Accenture");
                String endpoint = "https://in.jooble.org/api/" + joobleApiKey;
                Map<String,Object> request = Map.of(
                    "keywords", query, "location", "India", "page", 1, "ResultOnPage", 50,
                    "companysearch", companySearch
                );
                String body = http.post().uri(endpoint).header("Content-Type", "application/json")
                    .body(request).retrieve().body(String.class);
                JsonNode root = mapper.readTree(body);
                JsonNode results = root.path("jobs");
                if (!results.isArray()) continue;
                for (JsonNode n : results) {
                    String title = t(n, "title"), company = t(n, "company");
                    String location = t(n, "location"), applyUrl = t(n, "link");
                    String posted = date(t(n, "updated"));
                    if (!isIndiaLocation(location) || !isFreshPostedDate(posted)) continue;
                    if (companySearch && !isAccentureCompany(company)) continue;
                    if (add(out, "Jooble", title, company, location, t(n, "snippet"), applyUrl,
                        posted, List.of(), counts)) {
                        added++;
                        if (isAccentureCompany(company)) accentureAdded++;
                    }
                }
            }
            counts.put("Jooble India", added);
            counts.put("Accenture Jooble", accentureAdded);
            if (added == 0) errors.put("Jooble India", "API responded successfully but returned no usable India vacancies");
        } catch (Exception ex) {
            errors.put("Jooble India", safeError(ex));
            LOG.warning("Jooble India feed unavailable: " + safeError(ex));
        }
    }

    static boolean isAccentureCompany(String company) {
        if (company == null || company.isBlank()) return false;
        String normalized = company.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return normalized.contains("accenture");
    }

    private boolean isIndiaLocation(String location) {
        if (location == null || location.isBlank()) return false;
        String s = location.toLowerCase(Locale.ROOT);
        return s.contains("india") || s.contains("pan india") || s.contains("bengaluru")
            || s.contains("bangalore") || s.contains("chennai") || s.contains("hyderabad")
            || s.contains("pune") || s.contains("mumbai") || s.contains("delhi")
            || s.contains("gurugram") || s.contains("gurgaon") || s.contains("noida")
            || s.contains("kolkata") || s.contains("ahmedabad") || s.contains("kochi")
            || s.contains("coimbatore") || s.contains("jaipur") || s.contains("indore");
    }

    private boolean isFreshPostedDate(String posted) {
        // Enforce the 30-day window: missing or unparseable dates are not advertised as fresh.
        if (posted == null || posted.isBlank() || posted.equals("Not specified")) return false;
        try {
            LocalDate date = LocalDate.parse(posted);
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            return !date.isBefore(today.minusDays(MAX_AGE_DAYS)) && !date.isAfter(today.plusDays(1));
        } catch (Exception ex) { return false; }
    }

    private String safeError(Exception ex) {
        // Never expose credential-bearing request URLs or response bodies in diagnostics.
        String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        return message.replaceAll("(?i)(app_key|api)/[^\\s?]+", "$1/[redacted]")
            .replaceAll("(?i)(app_key=)[^&\\s]+", "$1[redacted]");
    }

    private void fetchArbeitnow(Map<Long,Job> out, Map<String,Integer> counts, Map<String,String> errors) {
        try {
            for (int page=1; page<=3; page++) {
                JsonNode root=get("https://www.arbeitnow.com/api/job-board-api?page="+page);
                JsonNode data=root.path("data");
                if (!data.isArray() || data.isEmpty()) break;
                for(JsonNode n:data) {
                    String title=t(n,"title"), company=t(n,"company_name"), url=t(n,"url");
                    String location=t(n,"location");
                    if (bool(n,"remote") && !location.toLowerCase(Locale.ROOT).contains("remote")) location=location.isBlank()?"Remote":location+" · Remote";
                    add(out,"Arbeitnow",title,company,location,t(n,"description"),url,date(t(n,"created_at")),tags(n.path("tags")),counts);
                }
                if(root.path("links").path("next").isNull()) break;
            }
        } catch(Exception ex){ errors.put("Arbeitnow",safeError(ex)); LOG.warning("Arbeitnow feed unavailable: "+safeError(ex)); }
    }

    private void fetchRemotive(Map<Long,Job> out, Map<String,Integer> counts, Map<String,String> errors) {
        try {
            JsonNode root=get("https://remotive.com/api/remote-jobs?limit=500");
            JsonNode data=root.path("jobs");
            if(data.isArray()) for(JsonNode n:data) add(out,"Remotive",t(n,"title"),t(n,"company_name"),
                    t(n,"candidate_required_location"),t(n,"description"),t(n,"url"),date(t(n,"publication_date")),
                    tags(n.path("tags")),counts);
        } catch(Exception ex){ errors.put("Remotive",safeError(ex)); LOG.warning("Remotive feed unavailable: "+safeError(ex)); }
    }

    private void fetchRemoteOk(Map<Long,Job> out, Map<String,Integer> counts, Map<String,String> errors) {
        try {
            JsonNode root=get("https://remoteok.com/api");
            if(root.isArray()) for(JsonNode n:root) {
                if(!n.has("position")) continue;
                String url=t(n,"apply_url"); if(url.isBlank()) url=t(n,"url");
                add(out,"Remote OK",t(n,"position"),t(n,"company"),t(n,"location"),t(n,"description"),
                    url,date(t(n,"date")),tags(n.path("tags")),counts);
            }
        } catch(Exception ex){ errors.put("Remote OK",safeError(ex)); LOG.warning("Remote OK feed unavailable: "+safeError(ex)); }
    }

    private void fetchJobicy(Map<Long,Job> out, Map<String,Integer> counts, Map<String,String> errors) {
        try {
            JsonNode root=get("https://jobicy.com/api/v2/remote-jobs?count=100");
            JsonNode data=root.path("jobs");
            if(data.isArray()) for(JsonNode n:data) add(out,"Jobicy",t(n,"jobTitle"),t(n,"companyName"),
                t(n,"jobGeo"),t(n,"jobDescription"),t(n,"url"),date(t(n,"pubDate")),tags(n.path("jobIndustry")),counts);
        } catch(Exception ex){ errors.put("Jobicy",safeError(ex)); LOG.warning("Jobicy feed unavailable: "+safeError(ex)); }
    }

    static double[] extractExperience(String text) {
        String value = text == null ? "" : text.toLowerCase(Locale.ROOT);
        java.util.regex.Matcher range = java.util.regex.Pattern.compile(
            "(?<![a-z0-9])(\\d+(?:\\.\\d+)?)\\s*(?:-|–|—|to)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:years?|yrs?)").matcher(value);
        if (range.find()) {
            double lower=Double.parseDouble(range.group(1)), upper=Double.parseDouble(range.group(2));
            if (upper>=lower) return new double[]{lower,upper};
        }
        java.util.regex.Matcher minimum=java.util.regex.Pattern.compile(
            "(?:minimum(?:\\s+of)?|min\\.?|at least)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:\\+\\s*)?(?:years?|yrs?)|(?<![a-z0-9])(\\d+(?:\\.\\d+)?)\\s*\\+\\s*(?:years?|yrs?)").matcher(value);
        if(minimum.find()) {
            double lower=Double.parseDouble(minimum.group(1)!=null?minimum.group(1):minimum.group(2));
            return new double[]{lower,Math.max(lower,15)};
        }
        java.util.regex.Matcher simple=java.util.regex.Pattern.compile(
            "(?<![a-z0-9])(\\d+(?:\\.\\d+)?)\\s*(?:years?|yrs?)\\s*(?:of)?\\s*(?:relevant |professional |work )?(?:experience|exp)").matcher(value);
        if(simple.find()) {
            double lower=Double.parseDouble(simple.group(1));
            return new double[]{lower,Math.max(lower,15)};
        }
        return new double[]{0,0};
    }

    private boolean add(Map<Long,Job> out,String source,String title,String company,String location,String description,
                     String url,String posted,List<String> skills,Map<String,Integer> counts) {
        if(title==null||title.isBlank()||company==null||company.isBlank()||!validHttps(url)) return false;
        String loc = location==null||location.isBlank()?"Not specified":location.trim();
        String key=(company+"|"+title+"|"+loc).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9|]","");
        long id=stableId(source+"|"+key);
        String mode=loc.toLowerCase(Locale.ROOT).contains("remote")?"Remote":"Not specified";
        double[] experience=extractExperience(Objects.toString(title,"")+" "+Objects.toString(description,""));
        Job job=new Job(id,title.trim(),company.trim(),source,loc,mode,experience[0],experience[1],"Not disclosed",
            "Not specified",posted==null||posted.isBlank()?"Not specified":posted,
            skills==null?List.of():skills,"Not specified",url.trim());
        if (out.putIfAbsent(id,job) != null) return false;
        counts.merge(source,1,Integer::sum);
        return true;
    }

    private boolean validHttps(String value) {
        if(value==null||!value.startsWith("https://")) return false;
        try { java.net.URI uri=java.net.URI.create(value); return uri.getHost()!=null
            && (uri.getScheme().equalsIgnoreCase("https")); } catch(Exception ex){return false;}
    }
    private String t(JsonNode n,String field){ JsonNode v=n.path(field); return v.isMissingNode()||v.isNull()?"":v.asText("").trim(); }
    private boolean bool(JsonNode n,String field){return n.path(field).asBoolean(false);}
    private List<String> tags(JsonNode n){
        if(!n.isArray()) return List.of();
        List<String> values=new ArrayList<>(); n.forEach(v->{String s=v.asText("").trim();if(!s.isBlank()&&values.size()<20)values.add(s);});
        return List.copyOf(values);
    }
    private String date(String raw){
        if(raw==null||raw.isBlank()) return "Not specified";
        try{return Instant.parse(raw).atZone(ZoneOffset.UTC).toLocalDate().toString();}catch(Exception ignored){}
        try{return OffsetDateTime.parse(raw).toLocalDate().toString();}catch(Exception ignored){}
        try{return LocalDate.parse(raw.substring(0,10)).toString();}catch(Exception ignored){}
        try{return Instant.ofEpochMilli(Long.parseLong(raw)).atZone(ZoneOffset.UTC).toLocalDate().toString();}catch(Exception ignored){}
        return "Not specified";
    }
    private long stableId(String value){
        try{byte[] hash=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            long id=0;for(int i=0;i<8;i++)id=(id<<8)|(hash[i]&255L);return id==Long.MIN_VALUE?Long.MAX_VALUE:Math.abs(id);
        }catch(Exception ex){return (long)value.hashCode()&0xffffffffL;}
    }
}
