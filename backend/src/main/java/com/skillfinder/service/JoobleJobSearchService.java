package com.skillfinder.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillfinder.model.Job;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Searches Jooble's India publisher API on demand. The API key is server-side only.
 * Jooble requires a separate key for each country and currently documents 100
 * free requests per day per country key.
 */
@Service
public class JoobleJobSearchService {
    private final RestClient http=RestClient.builder().build();
    private final ObjectMapper mapper=new ObjectMapper();
    private final String apiKey;
    private final String endpoint;

    public JoobleJobSearchService(
        @Value("${app.jobs.jooble.api-key:}") String apiKey,
        @Value("${app.jobs.jooble.endpoint:https://in.jooble.org/api}") String endpoint) {
        this.apiKey=apiKey==null?"":apiKey.trim();
        this.endpoint=endpoint.replaceAll("/+$","");
    }

    public boolean isConfigured(){return !apiKey.isBlank();}

    private record Cached(List<Job> jobs,long expiresAt) {}
    private final java.util.concurrent.ConcurrentMap<String,Cached> cache=new java.util.concurrent.ConcurrentHashMap<>();

    public List<Job> search(String keywords,String location,int page) {
        String cacheKey=(keywords+"|"+location+"|"+page).toLowerCase(Locale.ROOT);
        Cached cached=cache.get(cacheKey);
        if(cached!=null&&cached.expiresAt()>System.currentTimeMillis())return cached.jobs();
        if(!isConfigured()||keywords==null||keywords.isBlank())return List.of();
        if(!isConfigured()||keywords==null||keywords.isBlank())return List.of();
        Map<String,Object> request=new LinkedHashMap<>();
        request.put("keywords",keywords.trim());
        request.put("location",location==null||location.isBlank()?"India":location.trim());
        request.put("page",String.valueOf(Math.max(1,Math.min(page,5))));
        request.put("ResultOnPage",20);
        request.put("companysearch",false);
        try {
            JsonNode root=http.post().uri(endpoint+"/"+apiKey)
                .contentType(MediaType.APPLICATION_JSON).body(request)
                .retrieve().body(JsonNode.class);
            JsonNode items=root==null?null:root.path("jobs");
            if(items==null||!items.isArray())return List.of();
            List<Job> jobs=new ArrayList<>();
            for(JsonNode item:items) {
                String title=text(item,"title"),link=text(item,"link");
                if(title.isBlank()||!validUrl(link))continue;
                String description=text(item,"snippet");
                String company=text(item,"company");
                String locationValue=text(item,"location");
                double[] exp=extractExperience(description);
                List<String> skills=extractSkills(title+" "+description);
                String posted=posted(text(item,"updated"));
                String source=text(item,"source");
                String domain=source.isBlank()?"Jooble": "Jooble · "+source;
                long id=stableId("jooble:"+text(item,"id")+":"+link);
                jobs.add(new Job(id,title,company.isBlank()?"Not disclosed":company,
                    "Aggregated listing",locationValue.isBlank()?"India":locationValue,
                    mode(description),exp[0],exp[1],text(item,"salary").isBlank()?"Not disclosed":text(item,"salary"),
                    text(item,"type").isBlank()?"Not specified":text(item,"type"),posted,skills,domain,link));
            }
            List<Job> result=List.copyOf(jobs);cache.put(cacheKey,new Cached(result,System.currentTimeMillis()+15*60*1000));return result;
        } catch(Exception ex) {
            // An unavailable third-party API must not take down the core job search.
            return List.of();
        }
    }

    private String text(JsonNode n,String field){return n.path(field).asText("");}
    private boolean validUrl(String url){return url!=null&&url.matches("https://[^\\s]+");}
    private String posted(String value){
        if(value==null||value.isBlank())return "Recently";
        try{return LocalDate.parse(value.substring(0,10)).toString();}
        catch(Exception ignored){try{return Instant.parse(value).toString().substring(0,10);}catch(Exception e){return "Recently";}}
    }
    private String mode(String text){
        String v=text.toLowerCase(Locale.ROOT);
        if(v.contains("hybrid"))return "Hybrid";
        if(v.contains("remote")||v.contains("work from home"))return "Remote";
        if(v.contains("on-site")||v.contains("onsite")||v.contains("office-based"))return "Onsite";
        return "Not specified";
    }
    private double[] extractExperience(String text){
        String v=text.toLowerCase(Locale.ROOT);
        var range=java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:-|to)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:years?|yrs?)").matcher(v);
        if(range.find()){double a=Double.parseDouble(range.group(1)),b=Double.parseDouble(range.group(2));if(b>=a)return new double[]{a,b};}
        var plus=java.util.regex.Pattern.compile("(?:minimum(?:\\s+of)?|at least)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:\\+\\s*)?(?:years?|yrs?)|(?<![a-z0-9])(\\d+(?:\\.\\d+)?)\\s*\\+\\s*(?:years?|yrs?)").matcher(v);
        if(plus.find()){double n=Double.parseDouble(plus.group(1)!=null?plus.group(1):plus.group(2));return new double[]{n,15};}
        var simple=java.util.regex.Pattern.compile("(?<![a-z0-9])(\\d+(?:\\.\\d+)?)\\s*(?:years?|yrs?)\\s*(?:of )?(?:experience|exp)").matcher(v);
        if(simple.find()){double n=Double.parseDouble(simple.group(1));return new double[]{n,15};}
        return new double[]{0,0};
    }
    private List<String> extractSkills(String text){
        String v=text.toLowerCase(Locale.ROOT);
        return List.of("Java","Spring Boot","Spring","Hibernate","JPA","SQL","Python","JavaScript","React","Node.js","AWS","Azure","Docker","Kubernetes","Microservices","REST API","Oracle","PostgreSQL","MySQL","C++","C#","Go","Kafka","Selenium","JUnit","Git","Maven")
            .stream().filter(s->v.contains(s.toLowerCase(Locale.ROOT))).toList();
    }
    private long stableId(String value){
        try{byte[] h=java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));long n=0;for(int i=0;i<8;i++)n=(n<<8)|(h[i]&255L);return n&Long.MAX_VALUE;}
        catch(Exception e){return (long)value.hashCode()&0x7fffffffL;}
    }
}
