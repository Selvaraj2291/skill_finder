package com.skillfinder.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillfinder.model.Job;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class ExternalJobFeedService {
    private final RestClient http=RestClient.builder().build();
    private final ObjectMapper json=new ObjectMapper();
    private final List<String> greenhouseBoards;
    private final List<String> leverSites;
    private final AtomicReference<List<Job>> cache=new AtomicReference<>(List.of());

    public ExternalJobFeedService(
        @Value("${app.jobs.greenhouse-boards:}") String greenhouse,
        @Value("${app.jobs.lever-sites:}") String lever) {
        greenhouseBoards=parseSlugs(greenhouse);leverSites=parseSlugs(lever);
    }

    private List<String> parseSlugs(String value) {
        if(value==null||value.isBlank())return List.of();
        return Arrays.stream(value.split(",")).map(String::trim)
            .filter(s->s.matches("[A-Za-z0-9_-]{1,80}")).distinct().toList();
    }

    @Scheduled(fixedDelayString="${app.jobs.refresh-ms:1800000}",initialDelayString="${app.jobs.initial-delay-ms:60000}")
    public void refresh() {
        Map<Long,Job> unique=new LinkedHashMap<>();
        for(String board:greenhouseBoards) {
            try {
                JsonNode root=http.get().uri("https://boards-api.greenhouse.io/v1/boards/{board}/jobs?content=true",board)
                    .retrieve().body(JsonNode.class);
                String company=displayName(board);
                try {
                    JsonNode boardInfo=http.get().uri("https://boards-api.greenhouse.io/v1/boards/{board}",board)
                        .retrieve().body(JsonNode.class);
                    if(boardInfo!=null&&!text(boardInfo,"name").isBlank())company=text(boardInfo,"name");
                } catch(Exception ignored) { }
                JsonNode items=root==null?null:root.path("jobs");
                if(items!=null&&items.isArray())for(JsonNode item:items) {
                    String title=text(item,"title"),url=text(item,"absolute_url");
                    if(title.isBlank()||!validJobUrl(url))continue;
                    String location=normalizeLocation(item.path("location").path("name").asText("Not specified"));
                    String description=text(item,"content");
                    List<String> skills=extractSkills(description);
                    double[] experience=extractExperience(description);
                    String mode=extractWorkMode(description);
                    long id=stableId("greenhouse:"+board+":"+item.path("id").asText());
                    unique.put(id,new Job(id,title,company,"Verified live listing",location,mode,experience[0],experience[1],
                        "Not disclosed","Full-time",posted(item.path("updated_at").asText()),skills,"Not specified",url));
                }
            } catch(Exception ignored) { /* one unavailable board must not break discovery */ }
        }
        for(String site:leverSites) {
            try {
                JsonNode root=http.get().uri("https://api.lever.co/v0/postings/{site}?mode=json",site)
                    .retrieve().body(JsonNode.class);
                if(root!=null&&root.isArray())for(JsonNode item:root) {
                    String title=text(item,"text"),url=text(item,"hostedUrl");
                    if(title.isBlank()||!validJobUrl(url))continue;
                    String location=normalizeLocation(item.path("categories").path("location").asText("Not specified"));
                    String mode=item.path("workplaceType").asText("Not specified");
                    long id=stableId("lever:"+site+":"+text(item,"id"));
                    String description=text(item,"descriptionPlain")+" "+text(item,"additional");
                    List<String> skills=extractSkills(description);
                    double[] experience=extractExperience(description);
                    if(mode.isBlank()||mode.equalsIgnoreCase("Not specified"))mode=extractWorkMode(description);
                    unique.put(id,new Job(id,title,displayName(site),"Verified live listing",location,mode,experience[0],experience[1],
                        "Not disclosed","Full-time",posted(item.path("createdAt").asText()),skills,"Software Engineering",url));
                }
            } catch(Exception ignored) { /* feed failures are isolated */ }
        }
        cache.set(List.copyOf(unique.values()));
    }

    public List<Job> getJobs(){return cache.get();}
    private String text(JsonNode n,String field){return n.path(field).asText("");}
    private String normalizeLocation(String raw) {
        String value=raw==null||raw.isBlank()?"Not specified":raw.trim();
        if(value.equalsIgnoreCase("not specified")||value.equalsIgnoreCase("remote"))return value;
        String lower=value.toLowerCase(Locale.ROOT);
        if(lower.contains("india")||lower.contains("remote"))return value;
        Map<String,String> cities=Map.ofEntries(
            Map.entry("bangalore","Bengaluru"),Map.entry("bengaluru","Bengaluru"),
            Map.entry("hyderabad","Hyderabad"),Map.entry("chennai","Chennai"),Map.entry("pune","Pune"),
            Map.entry("mumbai","Mumbai"),Map.entry("gurgaon","Gurugram"),Map.entry("gurugram","Gurugram"),
            Map.entry("noida","Noida"),Map.entry("new delhi","New Delhi"),Map.entry("delhi","New Delhi"),
            Map.entry("kolkata","Kolkata"),Map.entry("cochin","Kochi"),Map.entry("kochi","Kochi"),
            Map.entry("coimbatore","Coimbatore"),Map.entry("ahmedabad","Ahmedabad"),Map.entry("jaipur","Jaipur"),
            Map.entry("indore","Indore"),Map.entry("trivandrum","Thiruvananthapuram"),Map.entry("thiruvananthapuram","Thiruvananthapuram"));
        for(var city:cities.entrySet())if(lower.contains(city.getKey()))return value+", India";
        return value;
    }
    private String displayName(String slug) {
        return Arrays.stream(slug.replace('_',' ').replace('-',' ').split("\\s+"))
            .filter(part->!part.isBlank())
            .map(part->part.substring(0,1).toUpperCase(Locale.ROOT)+part.substring(1))
            .collect(java.util.stream.Collectors.joining(" "));
    }
    private List<String> extractSkills(String description) {
        String value=description==null?"":description.toLowerCase(Locale.ROOT);
        List<String> known=List.of("Java","Spring Boot","Spring","Spring MVC","Hibernate","JPA","SQL",
            "PostgreSQL","MySQL","Oracle","REST API","Microservices","JUnit","Mockito","Git","Maven",
            "Jenkins","React","JavaScript","TypeScript","Node.js","HTML","CSS","Docker","Kubernetes",
            "AWS","Azure","GCP","Kafka","Python","C++","C#","Go","Linux","Redis","MongoDB");
        return known.stream().filter(skill->java.util.regex.Pattern.compile("(?<![a-z0-9])"+java.util.regex.Pattern.quote(skill.toLowerCase(Locale.ROOT))+"(?![a-z0-9])").matcher(value).find()).toList();
    }
    private double[] extractExperience(String description) {
        String value=description==null?"":description.toLowerCase(Locale.ROOT);
        // Match explicit ranges such as "2-5 years", "2 to 5 yrs" and
        // "2-5 years of experience" (the trailing word is often omitted).
        java.util.regex.Matcher range=java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:-|to)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:years?|yrs?)(?:\\s+of)?(?:\\s+(?:relevant|professional|work|industry))?(?:\\s+(?:experience|exp))?").matcher(value);
        if(range.find()) {
            double lower=Double.parseDouble(range.group(1)),upper=Double.parseDouble(range.group(2));
            if(upper>=lower)return new double[]{lower,upper};
        }
        // Open-ended requirements: "2+ years", "minimum of 2 years",
        // "at least 2 years' experience".
        java.util.regex.Matcher min=java.util.regex.Pattern.compile("(?:minimum(?:\\s+of)?|min\\.?|at least)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:\\+\\s*)?(?:years?|yrs?)|(?<![a-z0-9])(\\d+(?:\\.\\d+)?)\\s*\\+\\s*(?:years?|yrs?)").matcher(value);
        if(min.find()) {
            String number=min.group(1)!=null?min.group(1):min.group(2);
            double n=Double.parseDouble(number);
            return new double[]{n,Math.max(n,15)};
        }
        java.util.regex.Matcher simple=java.util.regex.Pattern.compile("(?<![a-z0-9])(\\d+(?:\\.\\d+)?)\\s*(?:years?|yrs?)\\s*(?:of)?\\s*(?:relevant |professional |work )?(?:experience|exp)").matcher(value);
        if(simple.find()){double n=Double.parseDouble(simple.group(1));return new double[]{n,Math.max(n,15)};}
        return new double[]{0,0};
    }
    private String extractWorkMode(String description) {
        String value=description==null?"":description.toLowerCase(Locale.ROOT);
        if(value.contains("fully remote")||value.contains("work from anywhere")||value.contains("remote work"))return "Remote";
        if(value.contains("hybrid"))return "Hybrid";
        if(value.contains("on-site")||value.contains("onsite")||value.contains("in office"))return "Onsite";
        return "Not specified";
    }
    private boolean validJobUrl(String value){return value!=null&&value.matches("https://[^\\s]+");}
    private long stableId(String key){
        try{byte[] hash=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));long value=0;for(int i=0;i<8;i++)value=(value<<8)|(hash[i]&255L);return value&Long.MAX_VALUE;}
        catch(Exception e){return (long)key.hashCode()&0x7fffffffL;}
    }
    private String posted(String value){
        if(value==null||value.isBlank())return "Recently";
        try{return DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC).format(Instant.parse(value));}
        catch(Exception ignored){return "Recently";}
    }
}