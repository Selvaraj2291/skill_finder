package com.skillfinder.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillfinder.model.Job;
import com.skillfinder.entity.JobFeedSnapshotEntity;
import com.skillfinder.repository.JobFeedSnapshotRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.ConcurrentHashMap;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import java.io.StringReader;
import java.util.logging.Logger;

@Service
public class ExternalJobFeedService {
    private final RestClient http = RestClient.builder().build();
    private final ObjectMapper json = new ObjectMapper();
    private final JobFeedSnapshotRepository snapshotRepository;
    private final SearchEngineJobDiscoveryService searchDiscovery;
    private final PublicJobAggregatorService publicJobAggregator;
    private final List<String> greenhouseBoards;
    private final List<String> leverSites;
    private final List<String> ashbyBoards;
    private final List<String> smartRecruitersCompanies;
    private final List<String> workableBoards, recruiteeBoards, breezyBoards, pinpointBoards, personioBoards, teamtailorBoards;
    private final List<WorkdayBoard> workdayBoards;
    private volatile long workdayCooldownUntilMillis;
    private record WorkdayBoard(String company, String host, String tenant, String site) {}
    private final AtomicReference<List<Job>> cache = new AtomicReference<>(List.of());
    private static final Logger LOG = Logger.getLogger(ExternalJobFeedService.class.getName());
    private final Map<String,Integer> sourceCounts = new ConcurrentHashMap<>();
    private final Map<String,String> sourceErrors = new ConcurrentHashMap<>();

    public ExternalJobFeedService(
            @Value("${app.jobs.greenhouse-boards:}") String greenhouse,
            @Value("${app.jobs.lever-sites:}") String lever,
            @Value("${app.jobs.ashby-boards:}") String ashby,
            @Value("${app.jobs.smartrecruiters-companies:}") String smartRecruiters,
            @Value("${app.jobs.workable-boards:}") String workable,
            @Value("${app.jobs.recruitee-boards:}") String recruitee,
            @Value("${app.jobs.breezy-boards:}") String breezy,
            @Value("${app.jobs.pinpoint-boards:}") String pinpoint,
            @Value("${app.jobs.personio-boards:}") String personio,
            @Value("${app.jobs.teamtailor-boards:}") String teamtailor,
            @Value("${app.jobs.workday-sites:}") String workday,
            JobFeedSnapshotRepository snapshotRepository,
            SearchEngineJobDiscoveryService searchDiscovery,
            PublicJobAggregatorService publicJobAggregator) {
        this.snapshotRepository = snapshotRepository;
        this.searchDiscovery = searchDiscovery;
        this.publicJobAggregator = publicJobAggregator;
        greenhouseBoards = parseSlugs(greenhouse);
        leverSites = parseSlugs(lever);
        ashbyBoards = parseSlugs(ashby);
        smartRecruitersCompanies = parseSlugs(smartRecruiters);
        workableBoards=parseSlugs(workable); recruiteeBoards=parseSlugs(recruitee);
        breezyBoards=parseSlugs(breezy); pinpointBoards=parseSlugs(pinpoint);
        personioBoards=parseSlugs(personio); teamtailorBoards=parseSlugs(teamtailor);
        workdayBoards = parseWorkdayBoards(workday);
    }

    private List<WorkdayBoard> parseWorkdayBoards(String value) {
        if (value == null || value.isBlank()) return List.of();
        List<WorkdayBoard> boards = new ArrayList<>();
        for (String entry : value.split(";")) {
            String[] parts = entry.trim().split("\\|", -1);
            if (parts.length != 4) continue;
            String company = parts[0].trim(), host = parts[1].trim().toLowerCase(Locale.ROOT);
            String tenant = parts[2].trim(), site = parts[3].trim();
            if (!company.isBlank() && host.matches("[a-z0-9.-]+") &&
                    tenant.matches("[A-Za-z0-9_-]{1,80}") && site.matches("[A-Za-z0-9_-]{1,80}"))
                boards.add(new WorkdayBoard(company, host, tenant, site));
        }
        return List.copyOf(boards);
    }

    private List<String> parseSlugs(String value) {
        if (value == null || value.isBlank()) return List.of();
        return Arrays.stream(value.split(",")).map(String::trim)
                .filter(s -> s.matches("[A-Za-z0-9_-]{1,80}"))
                .distinct().toList();
    }

    @PostConstruct
    public void loadPersistedSnapshot() {
        try {
            snapshotRepository.findById("live").ifPresent(snapshot -> {
                try {
                    List<Job> restored = json.readValue(snapshot.getJobsJson(), new TypeReference<List<Job>>() {});
                    if (restored != null && !restored.isEmpty()) {
                        cache.set(List.copyOf(restored));
                        LOG.info("Restored " + restored.size() + " jobs from the last persisted feed snapshot.");
                    }
                } catch (Exception ex) {
                    LOG.warning("Could not restore the persisted job feed snapshot: " + ex.getMessage());
                }
            });
        } catch (Exception ex) {
            LOG.warning("Could not read the persisted job feed snapshot: " + ex.getMessage());
        }
    }

    private void persistSnapshot(List<Job> jobs) {
        try {
            String payload = json.writeValueAsString(jobs);
            JobFeedSnapshotEntity snapshot = snapshotRepository.findById("live")
                    .orElseGet(() -> new JobFeedSnapshotEntity("live", payload, Instant.now()));
            snapshot.setJobsJson(payload);
            snapshot.setUpdatedAt(Instant.now());
            snapshotRepository.save(snapshot);
        } catch (Exception ex) {
            LOG.warning("Could not persist the latest job feed snapshot: " + ex.getMessage());
        }
    }

    @Scheduled(fixedDelayString = "${app.jobs.refresh-ms:1800000}",
            initialDelayString = "${app.jobs.initial-delay-ms:60000}")
    public void refresh() {
        Map<Long, Job> unique = new LinkedHashMap<>();
        sourceCounts.clear(); sourceErrors.clear();
        fetchGreenhouse(unique);
        fetchLever(unique);
        fetchAshby(unique);
        fetchSmartRecruiters(unique);
        fetchWorkable(unique); fetchRecruitee(unique); fetchBreezy(unique); fetchPinpoint(unique); fetchPersonio(unique); fetchTeamtailor(unique); fetchWorkday(unique);
        // Public aggregators supplement employer ATS feeds without relying on a single paid search API.
        for (Job discovered : publicJobAggregator.discover(sourceCounts, sourceErrors)) {
            String duplicateKey = normalize(discovered.company()) + "|" + normalize(discovered.title()) + "|" + normalize(discovered.location());
            boolean duplicate = unique.values().stream().anyMatch(existing ->
                    (normalize(existing.company()) + "|" + normalize(existing.title()) + "|" + normalize(existing.location())).equals(duplicateKey));
            if (!duplicate) unique.putIfAbsent(discovered.id(), discovered);
        }
        // Search-engine discovery broadens coverage beyond manually registered employer boards.
        for (Job discovered : searchDiscovery.discover()) {
            String duplicateKey = normalize(discovered.company()) + "|" + normalize(discovered.title()) + "|" + normalize(discovered.location());
            boolean duplicate = unique.values().stream().anyMatch(existing ->
                    (normalize(existing.company()) + "|" + normalize(existing.title()) + "|" + normalize(existing.location())).equals(duplicateKey));
            if (!duplicate) unique.putIfAbsent(discovered.id(), discovered);
        }
        List<Job> refreshedJobs = List.copyOf(unique.values());
        if (refreshedJobs.isEmpty() && !cache.get().isEmpty()) {
            LOG.warning("Job feed refresh returned zero jobs; retaining " + cache.get().size()
                    + " previously loaded jobs. sources=" + sourceCounts + "; errors=" + sourceErrors);
            return;
        }
        cache.set(refreshedJobs);
        if (!refreshedJobs.isEmpty()) persistSnapshot(refreshedJobs);
        LOG.info("Job feed refresh: " + refreshedJobs.size() + " unique jobs; sources=" + sourceCounts + "; errors=" + sourceErrors.keySet());
        List<Job> accentureJobs = refreshedJobs.stream()
                .filter(job -> job.company() != null && job.company().toLowerCase(Locale.ROOT).contains("accenture"))
                .toList();
        LOG.info("Accenture feed diagnostics: count=" + accentureJobs.size()
                + "; locationCounts=" + accentureJobs.stream().collect(java.util.stream.Collectors.groupingBy(
                        job -> Objects.toString(job.location(), "Not specified"),
                        java.util.stream.Collectors.counting()))
                + "; sample=" + accentureJobs.stream().limit(12)
                        .map(job -> job.title() + " [" + job.location() + ", posted=" + job.postedDate()
                                + ", exp=" + job.minExperience() + "-" + job.maxExperience() + "]").toList()
                + "; searchDiscovery=" + searchDiscovery.getStatus());
    }

    private void fetchGreenhouse(Map<Long, Job> unique) {
        for (String board : greenhouseBoards) {
            try {
                JsonNode root = http.get().uri(
                        "https://boards-api.greenhouse.io/v1/boards/{board}/jobs?content=true", board)
                        .retrieve().body(JsonNode.class);
                String company = displayName(board);
                try {
                    JsonNode info = http.get().uri(
                            "https://boards-api.greenhouse.io/v1/boards/{board}", board)
                            .retrieve().body(JsonNode.class);
                    if (info != null && !text(info, "name").isBlank()) company = text(info, "name");
                } catch (Exception ignored) { }
                JsonNode items = root == null ? null : root.path("jobs");
                if (items != null && items.isArray()) for (JsonNode item : items) {
                    String title = text(item, "title"), url = text(item, "absolute_url");
                    if (title.isBlank() || !validJobUrl(url)) continue;
                    String description = text(item, "content");
                    add(unique, "greenhouse:" + board + ":" + item.path("id").asText(),
                            title, company, item.path("location").path("name").asText("Not specified"),
                            description, "Not specified", posted(item.path("updated_at").asText()), url);
                    sourceCounts.merge("Greenhouse:" + board, 1, Integer::sum);
                }
            } catch (Exception ex) { sourceErrors.put("Greenhouse:"+board,ex.toString()); LOG.warning("Greenhouse "+board+": "+ex.getMessage()); }
        }
    }

    private void fetchLever(Map<Long, Job> unique) {
        for (String site : leverSites) {
            try {
                JsonNode root = http.get().uri(
                        "https://api.lever.co/v0/postings/{site}?mode=json", site)
                        .retrieve().body(JsonNode.class);
                if (root != null && root.isArray()) for (JsonNode item : root) {
                    String title = text(item, "text"), url = text(item, "hostedUrl");
                    if (title.isBlank() || !validJobUrl(url)) continue;
                    String description = text(item, "descriptionPlain") + " " + text(item, "additional");
                    String mode = item.path("workplaceType").asText("Not specified");
                    if (mode.isBlank() || mode.equalsIgnoreCase("Not specified")) mode = extractWorkMode(description);
                    add(unique, "lever:" + site + ":" + text(item, "id"), title, displayName(site),
                            item.path("categories").path("location").asText("Not specified"),
                            description, mode, posted(item.path("createdAt").asText()), url);
                    sourceCounts.merge("Lever:" + site, 1, Integer::sum);
                }
            } catch (Exception ex) { sourceErrors.put("Lever:"+site,ex.toString()); LOG.warning("Lever "+site+": "+ex.getMessage()); }
        }
    }

    private void fetchAshby(Map<Long, Job> unique) {
        for (String board : ashbyBoards) {
            try {
                JsonNode root = http.get().uri(
                        "https://api.ashbyhq.com/posting-api/job-board/{board}?includeCompensation=true", board)
                        .retrieve().body(JsonNode.class);
                JsonNode items = root == null ? null : root.path("jobs");
                if (items != null && items.isArray()) for (JsonNode item : items) {
                    if (!item.path("isListed").asBoolean(true)) continue;
                    String title = text(item, "title");
                    String url = text(item, "applyUrl");
                    if (url.isBlank()) url = text(item, "jobUrl");
                    if (title.isBlank() || !validJobUrl(url)) continue;
                    String description = text(item, "descriptionHtml") + " " +
                            text(item, "descriptionPlain") + " " + text(item, "compensation", "scrapeableCompensationSalarySummary");
                    String location = text(item, "location");
                    if (location.isBlank()) location = "Not specified";
                    String mode = text(item, "workplaceType");
                    if (mode.isBlank()) mode = item.path("isRemote").asBoolean(false)
                            ? "Remote" : extractWorkMode(description);
                    String id = text(item, "id");
                    if (id.isBlank()) id = url;
                    add(unique, "ashby:" + board + ":" + id, title, displayName(board),
                            location, description, mode, posted(text(item, "publishedAt")), url);
                    sourceCounts.merge("Ashby:" + board, 1, Integer::sum);
                }
            } catch (Exception ex) { sourceErrors.put("Ashby:"+board,ex.toString()); LOG.warning("Ashby "+board+": "+ex.getMessage()); }
        }
    }

    private void fetchSmartRecruiters(Map<Long, Job> unique) {
        for (String company : smartRecruitersCompanies) {
            // SmartRecruiters supports at most 100 postings per page. Bound pagination
            // to protect refresh cycles while covering larger employer boards.
            for (int offset = 0; offset < 1000; offset += 100) {
                try {
                    final int pageOffset = offset;
                    JsonNode root = http.get().uri(uriBuilder -> uriBuilder
                            .scheme("https").host("api.smartrecruiters.com")
                            .path("/v1/companies/{company}/postings")
                            .queryParam("limit", 100).queryParam("offset", pageOffset)
                            .queryParam("destination", "PUBLIC").build(company))
                            .retrieve().body(JsonNode.class);
                    JsonNode items = root == null ? null : root.path("content");
                    if (items == null || !items.isArray() || items.isEmpty()) break;
                    for (JsonNode item : items) {
                        String title = text(item, "name");
                        if (title.isBlank()) title = text(item, "title");
                        String id = text(item, "id");
                        String url = text(item, "applyUrl");
                        if (!validJobUrl(url) && !id.isBlank())
                            url = "https://jobs.smartrecruiters.com/" + company + "/" + id;
                        if (title.isBlank() || !validJobUrl(url)) continue;
                        String location = text(item, "location", "city");
                        if (location.isBlank()) location = text(item, "location", "region");
                        if (location.isBlank()) location = text(item, "location", "country");
                        if (location.isBlank()) location = "Not specified";
                        String description = text(item, "jobAd", "sections", "jobDescription", "text");
                        String mode = text(item, "location", "remote") ;
                        if (mode.isBlank()) mode = extractWorkMode(description);
                        add(unique, "smartrecruiters:" + company + ":" + id, title, displayName(company),
                                location, description, mode, posted(text(item, "releasedDate")), url);
                        sourceCounts.merge("SmartRecruiters:" + company, 1, Integer::sum);
                    }
                    if (items.size() < 100) break;
                } catch (Exception ex) {
                    sourceErrors.put("SmartRecruiters:" + company, ex.toString());
                    LOG.warning("SmartRecruiters " + company + ": " + ex.getMessage());
                    break; // A failed page must not prevent other employers from loading.
                }
            }
        }
    }

    public Map<String,Object> getFeedStatus() { return Map.of("jobCount", cache.get().size(), "sourceCounts", new TreeMap<>(sourceCounts), "errors", new TreeMap<>(sourceErrors), "searchDiscovery", searchDiscovery.getStatus(), "configuredBoards", Map.ofEntries(Map.entry("Greenhouse",greenhouseBoards.size()),Map.entry("Lever",leverSites.size()),Map.entry("Ashby",ashbyBoards.size()),Map.entry("SmartRecruiters",smartRecruitersCompanies.size()),Map.entry("Workable",workableBoards.size()),Map.entry("Recruitee",recruiteeBoards.size()),Map.entry("Breezy",breezyBoards.size()),Map.entry("Pinpoint",pinpointBoards.size()),Map.entry("Personio",personioBoards.size()),Map.entry("Teamtailor",teamtailorBoards.size()),Map.entry("Workday",workdayBoards.size()))); }


    private void fetchWorkday(Map<Long, Job> unique) {
        long now = System.currentTimeMillis();
        if (now < workdayCooldownUntilMillis) {
            sourceErrors.put("Workday", "Temporarily paused after provider rate-limit/security response; retry after "
                    + Instant.ofEpochMilli(workdayCooldownUntilMillis));
            return;
        }
        for (WorkdayBoard board : workdayBoards) {
            try {
                for (int offset = 0; offset < 100; offset += 20) {
                    Map<String,Object> request = Map.of(
                            "appliedFacets", Map.of(), "limit", 20, "offset", offset, "searchText", "");
                    JsonNode root = http.post()
                            .uri("https://" + board.host() + "/wday/cxs/" + board.tenant() + "/" + board.site() + "/jobs")
                            .header("Content-Type", "application/json")
                            .body(request).retrieve().body(JsonNode.class);
                    JsonNode items = root == null ? null : root.path("jobPostings");
                    if (items == null || !items.isArray() || items.isEmpty()) break;
                    for (JsonNode item : items) {
                        String title = text(item, "title");
                        String externalPath = text(item, "externalPath");
                        if (title.isBlank() || externalPath.isBlank()) continue;
                        String url = "https://" + board.host() + "/" + board.site() + "/" +
                                externalPath.replaceFirst("^/+", "");
                        String location = text(item, "locationsText");
                        // Workday list results may omit locations or only provide a count.
                        // Resolve the public posting detail before country filters are applied.
                        if (location.isBlank() || location.matches("(?i)\\d+\\s+locations?")) {
                            String detailLocation = fetchWorkdayLocation(board, externalPath);
                            if (!detailLocation.isBlank()) location = detailLocation;
                        }
                        if (location.isBlank()) location = "Not specified";
                        if (!isIndiaWorkdayLocation(location)) continue;
                        String postedDate = text(item, "postedOn");
                        add(unique, "workday:" + board.tenant() + ":" + board.site() + ":" + externalPath,
                                title, board.company(), location, "", "Not specified", posted(postedDate), url);
                        sourceCounts.merge("Workday:" + board.company(), 1, Integer::sum);
                    }
                    if (items.size() < 20) break;
                    // Bound and pace public Workday pagination to reduce rate-limit challenges.
                    if (offset < 80) try { Thread.sleep(750); } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            } catch (Exception ex) {
                String detail = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                String lower = detail.toLowerCase(Locale.ROOT);
                boolean blocked = detail.contains("429") || lower.contains("too many requests")
                        || lower.contains("cloudflare") || detail.contains("403");
                if (blocked) {
                    workdayCooldownUntilMillis = System.currentTimeMillis() + java.time.Duration.ofDays(7).toMillis();
                    sourceErrors.put("Workday:" + board.company(),
                            "Provider returned a rate-limit/security response; paused for seven days.");
                    LOG.warning("Workday provider temporarily blocked requests; retry paused for seven days.");
                    break;
                }
                sourceErrors.put("Workday:" + board.company(), ex.getClass().getSimpleName());
                LOG.warning("Workday " + board.company() + " request failed (" + ex.getClass().getSimpleName() + ").");
            }
        }
    }

    static boolean isIndiaWorkdayLocation(String location) {
        if (location == null || location.isBlank() || location.equalsIgnoreCase("Not specified")) return false;
        String value = location.toLowerCase(Locale.ROOT);
        return value.contains("india") || value.matches(".*\\b(bengaluru|bangalore|chennai|hyderabad|pune|mumbai|delhi|gurugram|gurgaon|noida|kolkata|kochi|cochin|coimbatore|ahmedabad|jaipur|indore|mysuru|mysore|mangaluru|mangalore|lucknow|bhopal|nagpur|vadodara|surat|visakhapatnam|vizag|thiruvananthapuram|trivandrum)\\b.*");
    }

    private String fetchWorkdayLocation(WorkdayBoard board, String externalPath) {
        try {
            String path = externalPath.startsWith("/") ? externalPath : "/" + externalPath;
            JsonNode root = http.get()
                    .uri("https://" + board.host() + "/wday/cxs/" + board.tenant() + "/" + board.site() + path)
                    .retrieve().body(JsonNode.class);
            JsonNode info = root == null ? null : root.path("jobPostingInfo");
            if (info == null || info.isMissingNode() || info.isNull()) return "";
            List<String> locations = new ArrayList<>();
            addWorkdayLocation(locations, info.path("location"));
            JsonNode additional = info.path("additionalLocations");
            if (additional.isArray()) for (JsonNode location : additional) addWorkdayLocation(locations, location);
            String country = text(info, "country", "descriptor");
            if (!country.isBlank() && locations.stream().noneMatch(value ->
                    value.toLowerCase(Locale.ROOT).contains(country.toLowerCase(Locale.ROOT)))) locations.add(country);
            return locations.stream().filter(value -> !value.isBlank()).distinct()
                    .collect(java.util.stream.Collectors.joining(" · "));
        } catch (Exception ex) {
            LOG.fine("Workday location detail unavailable for " + board.company()
                    + " (" + ex.getClass().getSimpleName() + ")");
            return "";
        }
    }

    private void addWorkdayLocation(List<String> locations, JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return;
        String value = node.isTextual() ? node.asText() : text(node, "descriptor");
        if (value.isBlank()) value = text(node, "name");
        if (value.isBlank()) value = text(node, "location");
        if (!value.isBlank()) locations.add(value.trim());
    }

    private void fetchWorkable(Map<Long,Job> unique) {
        for(String board:workableBoards) try {
            JsonNode root=http.get().uri("https://apply.workable.com/api/v1/widget/accounts/{board}?details=true",board).retrieve().body(JsonNode.class);
            JsonNode items=root==null?null:root.path("jobs");
            if(items!=null&&items.isArray()) for(JsonNode item:items) {
                String id=text(item,"id"),title=text(item,"title"),url=text(item,"url");
                if(url.isBlank())url=text(item,"application_url");
                if(title.isBlank()||!validJobUrl(url))continue;
                String loc=text(item,"location","location_str");
                String desc=text(item,"description");
                String mode=text(item,"location","workplace_type"); if(mode.isBlank())mode=extractWorkMode(desc);
                add(unique,"workable:"+board+":"+id,title,displayName(board),loc,desc,mode,posted(text(item,"created_at")),url);
                sourceCounts.merge("Workable:"+board,1,Integer::sum);
            }
        } catch(Exception ex) { sourceErrors.put("Workable:"+board,ex.toString()); LOG.warning("Workable "+board+": "+ex.getMessage()); }
    }

    private void fetchRecruitee(Map<Long,Job> unique) {
        for(String board:recruiteeBoards) try {
            JsonNode root=http.get().uri("https://{board}.recruitee.com/api/offers/",board).retrieve().body(JsonNode.class);
            JsonNode items=root==null?null:root.path("offers");
            if(items!=null&&items.isArray()) for(JsonNode item:items) {
                String id=text(item,"id"),title=text(item,"title"),url=text(item,"careers_url");
                if(url.isBlank())url=text(item,"careersUrl");
                String desc=text(item,"description")+" "+text(item,"requirements");
                if(title.isBlank()||!validJobUrl(url))continue;
                add(unique,"recruitee:"+board+":"+id,title,displayName(board),text(item,"location"),desc,extractWorkMode(desc),posted(text(item,"created_at")),url);
                sourceCounts.merge("Recruitee:"+board,1,Integer::sum);
            }
        } catch(Exception ex) { sourceErrors.put("Recruitee:"+board,ex.toString()); LOG.warning("Recruitee "+board+": "+ex.getMessage()); }
    }

    private void fetchBreezy(Map<Long,Job> unique) {
        for(String board:breezyBoards) try {
            JsonNode root=http.get().uri("https://{board}.breezy.hr/json?verbose=true",board).retrieve().body(JsonNode.class);
            if(root!=null&&root.isArray()) for(JsonNode item:root) {
                String id=text(item,"id"),title=text(item,"name"),url=text(item,"url");
                if(url.isBlank()&&!id.isBlank())url="https://"+board+".breezy.hr/p/"+id;
                String desc=text(item,"description");
                if(title.isBlank()||!validJobUrl(url))continue;
                add(unique,"breezy:"+board+":"+id,title,displayName(board),text(item,"location"),desc,extractWorkMode(desc),posted(text(item,"published_date")),url);
                sourceCounts.merge("Breezy:"+board,1,Integer::sum);
            }
        } catch(Exception ex) { sourceErrors.put("Breezy:"+board,ex.toString()); LOG.warning("Breezy "+board+": "+ex.getMessage()); }
    }

    private void fetchPinpoint(Map<Long,Job> unique) {
        for(String board:pinpointBoards) try {
            JsonNode root=http.get().uri("https://{board}.pinpointhq.com/postings.json",board).retrieve().body(JsonNode.class);
            JsonNode items=root==null?null:root.path("data");
            if(items!=null&&items.isArray()) for(JsonNode item:items) {
                String id=text(item,"id"),title=text(item,"title"),url=text(item,"url"),desc=text(item,"description");
                if(title.isBlank()||!validJobUrl(url))continue;
                add(unique,"pinpoint:"+board+":"+id,title,displayName(board),text(item,"location"),desc,extractWorkMode(desc),posted(text(item,"created_at")),url);
                sourceCounts.merge("Pinpoint:"+board,1,Integer::sum);
            }
        } catch(Exception ex) { sourceErrors.put("Pinpoint:"+board,ex.toString()); LOG.warning("Pinpoint "+board+": "+ex.getMessage()); }
    }


    // Personio exposes a public XML feed on employer career sites. Parse with
    // external entities and DTD processing disabled to avoid XXE vulnerabilities.
    private void fetchPersonio(Map<Long,Job> unique) {
        for (String board : personioBoards) {
            try {
                String xml = http.get().uri("https://{board}.jobs.personio.de/xml?language=en", board)
                        .retrieve().body(String.class);
                if (xml == null || xml.isBlank()) continue;
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
                factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
                factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
                var builder = factory.newDocumentBuilder();
                var document = builder.parse(new InputSource(new StringReader(xml)));
                NodeList positions = document.getElementsByTagName("position");
                for (int i=0;i<positions.getLength();i++) {
                    Element position=(Element)positions.item(i);
                    String id=xmlText(position,"id"), title=xmlText(position,"name");
                    if(title.isBlank()||id.isBlank()) continue;
                    String location=xmlText(position,"office");
                    String description=xmlText(position,"jobDescriptions");
                    String url="https://"+board+".jobs.personio.de/job/"+id;
                    add(unique,"personio:"+board+":"+id,title,displayName(board),location,description,
                            "Not specified",posted(xmlText(position,"createdAt")),url);
                    sourceCounts.merge("Personio:"+board,1,Integer::sum);
                }
            } catch(Exception ex) { sourceErrors.put("Personio:"+board,ex.toString()); LOG.warning("Personio "+board+": "+ex.getMessage()); }
        }
    }

    // Teamtailor publishes a public RSS feed for many employer career sites.
    private void fetchTeamtailor(Map<Long,Job> unique) {
        for (String board : teamtailorBoards) {
            try {
                String xml=http.get().uri("https://{board}.teamtailor.com/jobs.rss",board)
                        .retrieve().body(String.class);
                if(xml==null||xml.isBlank()) continue;
                DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
                factory.setFeature("http://xml.org/sax/features/external-general-entities",false);
                factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
                var document=factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
                NodeList items=document.getElementsByTagName("item");
                for(int i=0;i<items.getLength();i++) {
                    Element item=(Element)items.item(i);
                    String title=xmlText(item,"title"),url=xmlText(item,"link"),description=xmlText(item,"description");
                    if(title.isBlank()||!validJobUrl(url)) continue;
                    String id=url.substring(url.lastIndexOf('/')+1);
                    add(unique,"teamtailor:"+board+":"+id,title,displayName(board),"Not specified",
                            description,"Not specified",posted(xmlText(item,"pubDate")),url);
                    sourceCounts.merge("Teamtailor:"+board,1,Integer::sum);
                }
            } catch(Exception ex) { sourceErrors.put("Teamtailor:"+board,ex.toString()); LOG.warning("Teamtailor "+board+": "+ex.getMessage()); }
        }
    }

    private String xmlText(Element parent,String tag) {
        NodeList nodes=parent.getElementsByTagName(tag);
        return nodes.getLength()==0?"":nodes.item(0).getTextContent().trim();
    }

    private void add(Map<Long, Job> unique, String key, String title, String company,
                     String rawLocation, String description, String mode, String date, String url) {
        long id = stableId(key);
        double[] experience = extractExperience(Objects.toString(title, "") + " " + Objects.toString(description, ""));
        List<String> skills = extractSkills(description);
        String actualMode = mode == null || mode.isBlank() ? "Not specified" : mode;
        if (actualMode.equalsIgnoreCase("Not specified")) actualMode = extractWorkMode(description);
        String normalizedLocation = normalizeLocation(rawLocation);
        String duplicateKey = normalize(company) + "|" + normalize(title) + "|" + normalize(normalizedLocation);
        boolean duplicate = unique.values().stream().anyMatch(existing ->
                (normalize(existing.company()) + "|" + normalize(existing.title()) + "|" +
                        normalize(existing.location())).equals(duplicateKey));
        if (!duplicate) unique.putIfAbsent(id, new Job(id, title, company, "Verified live listing",
                normalizedLocation, actualMode, experience[0], experience[1],
                "Not disclosed", "Not specified", date, skills, "Not specified", url));
    }

    public List<Job> getJobs() { return cache.get(); }

    private String text(JsonNode node, String... path) {
        JsonNode current = node;
        for (String part : path) {
            if (current == null) return "";
            current = current.path(part);
        }
        return current == null || current.isMissingNode() || current.isNull() ? "" : current.asText("");
    }

    private String normalizeLocation(String raw) {
        String value = raw == null || raw.isBlank() ? "Not specified" : raw.trim();
        if (value.equalsIgnoreCase("not specified") || value.equalsIgnoreCase("remote")) return value;
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.contains("india") || lower.contains("remote")) return value;
        Map<String, String> cities = Map.ofEntries(
                Map.entry("bangalore", "Bengaluru"), Map.entry("bengaluru", "Bengaluru"),
                Map.entry("hyderabad", "Hyderabad"), Map.entry("chennai", "Chennai"),
                Map.entry("pune", "Pune"), Map.entry("mumbai", "Mumbai"),
                Map.entry("gurgaon", "Gurugram"), Map.entry("gurugram", "Gurugram"),
                Map.entry("noida", "Noida"), Map.entry("new delhi", "New Delhi"),
                Map.entry("delhi", "New Delhi"), Map.entry("kolkata", "Kolkata"),
                Map.entry("cochin", "Kochi"), Map.entry("kochi", "Kochi"),
                Map.entry("coimbatore", "Coimbatore"), Map.entry("ahmedabad", "Ahmedabad"),
                Map.entry("jaipur", "Jaipur"), Map.entry("indore", "Indore"),
                Map.entry("trivandrum", "Thiruvananthapuram"),
                Map.entry("thiruvananthapuram", "Thiruvananthapuram"),
                Map.entry("mysore", "Mysuru"), Map.entry("mysuru", "Mysuru"),
                Map.entry("mangalore", "Mangaluru"), Map.entry("mangaluru", "Mangaluru"),
                Map.entry("lucknow", "Lucknow"), Map.entry("bhopal", "Bhopal"),
                Map.entry("nagpur", "Nagpur"), Map.entry("vadodara", "Vadodara"),
                Map.entry("surat", "Surat"), Map.entry("visakhapatnam", "Visakhapatnam"),
                Map.entry("vizag", "Visakhapatnam"), Map.entry("bhubaneswar", "Bhubaneswar"),
                Map.entry("patna", "Patna"), Map.entry("ranchi", "Ranchi"),
                Map.entry("dehradun", "Dehradun"), Map.entry("amritsar", "Amritsar"),
                Map.entry("rajkot", "Rajkot"), Map.entry("nashik", "Nashik"),
                Map.entry("faridabad", "Faridabad"), Map.entry("ghaziabad", "Ghaziabad"));
        for (var city : cities.entrySet()) if (lower.contains(city.getKey())) return value + ", India";
        return value;
    }

    private String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ").trim().replaceAll("\\s+", " ");
    }

    private String displayName(String slug) {
        String key = slug == null ? "" : slug.trim().toLowerCase(Locale.ROOT);
        if (key.equals("gitlab")) return "GitLab";
        if (key.equals("boschgroup")) return "Bosch";
        if (key.equals("phonepelimited")) return "PhonePe";
        if (key.equals("linkedin3")) return "LinkedIn";
        if (key.equals("nagarro1")) return "Nagarro";
        if (key.equals("tieto2")) return "Tieto";
        if (key.equals("surveymonkey")) return "SurveyMonkey";
        if (key.equals("cred")) return "CRED";
        return Arrays.stream(slug.replace('_', ' ').replace('-', ' ').split("\\s+"))
                .filter(part -> !part.isBlank())
                .map(part -> part.substring(0, 1).toUpperCase(Locale.ROOT) + part.substring(1))
                .collect(java.util.stream.Collectors.joining(" "));
    }

    private List<String> extractSkills(String description) {
        String value = description == null ? "" : description.toLowerCase(Locale.ROOT);
        List<String> known = List.of("Java", "Spring Boot", "Spring", "Spring MVC", "Hibernate", "JPA", "SQL",
                "PostgreSQL", "MySQL", "Oracle", "REST API", "Microservices", "JUnit", "Mockito", "Git", "Maven",
                "Jenkins", "React", "JavaScript", "TypeScript", "Node.js", "HTML", "CSS", "Docker", "Kubernetes",
                "AWS", "Azure", "GCP", "Kafka", "Python", "C++", "C#", "Go", "Linux", "Redis", "MongoDB");
        return known.stream().filter(skill -> java.util.regex.Pattern.compile(
                "(?<![a-z0-9])" + java.util.regex.Pattern.quote(skill.toLowerCase(Locale.ROOT)) + "(?![a-z0-9])")
                .matcher(value).find()).toList();
    }

    private double[] extractExperience(String description) {
        String value = description == null ? "" : description.toLowerCase(Locale.ROOT);
        java.util.regex.Matcher range = java.util.regex.Pattern.compile(
                "(\\d+(?:\\.\\d+)?)\\s*(?:-|–|—|to)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:years?|yrs?)(?:\\s+of)?(?:\\s+(?:relevant|professional|work|industry))?(?:\\s+(?:experience|exp))?")
                .matcher(value);
        if (range.find()) {
            double lower = Double.parseDouble(range.group(1)), upper = Double.parseDouble(range.group(2));
            if (upper >= lower) return new double[]{lower, upper};
        }
        java.util.regex.Matcher min = java.util.regex.Pattern.compile(
                "(?:minimum(?:\\s+of)?|min\\.?|at least)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:\\+\\s*)?(?:years?|yrs?)|(?<![a-z0-9])(\\d+(?:\\.\\d+)?)\\s*\\+\\s*(?:years?|yrs?)")
                .matcher(value);
        if (min.find()) {
            String number = min.group(1) != null ? min.group(1) : min.group(2);
            double n = Double.parseDouble(number);
            return new double[]{n, Math.max(n, 15)};
        }
        java.util.regex.Matcher simple = java.util.regex.Pattern.compile(
                "(?<![a-z0-9])(\\d+(?:\\.\\d+)?)\\s*(?:years?|yrs?)\\s*(?:of)?\\s*(?:relevant |professional |work )?(?:experience|exp)")
                .matcher(value);
        if (simple.find()) {
            double n = Double.parseDouble(simple.group(1));
            return new double[]{n, Math.max(n, 15)};
        }
        return new double[]{0, 0};
    }

    private String extractWorkMode(String description) {
        String value = description == null ? "" : description.toLowerCase(Locale.ROOT);
        if (value.contains("fully remote") || value.contains("work from anywhere") || value.contains("remote work")) return "Remote";
        if (value.contains("hybrid")) return "Hybrid";
        if (value.contains("on-site") || value.contains("onsite") || value.contains("in office")) return "Onsite";
        return "Not specified";
    }

    private boolean validJobUrl(String value) {
        return value != null && value.matches("https://[^\\s]+");
    }

    private long stableId(String key) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            long value = 0;
            for (int i = 0; i < 8; i++) value = (value << 8) | (hash[i] & 255L);
            return value & Long.MAX_VALUE;
        } catch (Exception e) {
            return (long) key.hashCode() & 0x7fffffffL;
        }
    }

    private String posted(String value) {
        if (value == null || value.isBlank()) return "Not specified";
        String cleaned = value.trim();
        try { return DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC).format(Instant.parse(cleaned)); } catch (Exception ignored) { }
        try { return java.time.OffsetDateTime.parse(cleaned).toLocalDate().toString(); } catch (Exception ignored) { }
        try { return java.time.LocalDate.parse(cleaned.substring(0, 10)).toString(); } catch (Exception ignored) { }
        String relative = cleaned.replaceFirst("(?i)^posted\\s+", "").trim();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (relative.equalsIgnoreCase("today") || relative.equalsIgnoreCase("just posted")) return today.toString();
        if (relative.equalsIgnoreCase("yesterday")) return today.minusDays(1).toString();
        java.util.regex.Matcher age = java.util.regex.Pattern.compile("(?i)^(\\d+)\\+?\\s*(day|week|month)s?\\s+ago$").matcher(relative);
        if (age.matches()) {
            long amount = Long.parseLong(age.group(1));
            long days = switch (age.group(2).toLowerCase(Locale.ROOT)) { case "week" -> amount * 7; case "month" -> amount * 30; default -> amount; };
            return today.minusDays(days).toString();
        }
        return "Not specified";
    }
}
