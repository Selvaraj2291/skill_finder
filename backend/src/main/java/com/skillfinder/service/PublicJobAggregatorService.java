package com.skillfinder.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillfinder.model.Job;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.logging.Logger;

/**
 * Keyless public job feeds. These broaden discovery but are not a substitute
 * for employer career sites; every result retains its original application URL.
 */
@Service
public class PublicJobAggregatorService {
    private static final Logger LOG = Logger.getLogger(PublicJobAggregatorService.class.getName());
    private final RestClient http = RestClient.builder().build();
    private final ObjectMapper mapper = new ObjectMapper();

    public List<Job> discover(Map<String,Integer> sourceCounts, Map<String,String> errors) {
        Map<Long,Job> jobs = new LinkedHashMap<>();
        fetchArbeitnow(jobs, sourceCounts, errors);
        fetchRemotive(jobs, sourceCounts, errors);
        fetchRemoteOk(jobs, sourceCounts, errors);
        fetchJobicy(jobs, sourceCounts, errors);
        return List.copyOf(jobs.values());
    }

    private JsonNode get(String url) {
        try {
            String body = http.get().uri(url).header("User-Agent","SkillFinder/1.0 (public job feed reader)")
                    .retrieve().body(String.class);
            return mapper.readTree(body);
        } catch (Exception ex) { throw new IllegalStateException(ex.getClass().getSimpleName()); }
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
        } catch(Exception ex){ errors.put("Arbeitnow",ex.getMessage()); LOG.warning("Arbeitnow feed unavailable: "+ex.getMessage()); }
    }

    private void fetchRemotive(Map<Long,Job> out, Map<String,Integer> counts, Map<String,String> errors) {
        try {
            JsonNode root=get("https://remotive.com/api/remote-jobs?limit=500");
            JsonNode data=root.path("jobs");
            if(data.isArray()) for(JsonNode n:data) add(out,"Remotive",t(n,"title"),t(n,"company_name"),
                    t(n,"candidate_required_location"),t(n,"description"),t(n,"url"),date(t(n,"publication_date")),
                    tags(n.path("tags")),counts);
        } catch(Exception ex){ errors.put("Remotive",ex.getMessage()); LOG.warning("Remotive feed unavailable: "+ex.getMessage()); }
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
        } catch(Exception ex){ errors.put("Remote OK",ex.getMessage()); LOG.warning("Remote OK feed unavailable: "+ex.getMessage()); }
    }

    private void fetchJobicy(Map<Long,Job> out, Map<String,Integer> counts, Map<String,String> errors) {
        try {
            JsonNode root=get("https://jobicy.com/api/v2/remote-jobs?count=100");
            JsonNode data=root.path("jobs");
            if(data.isArray()) for(JsonNode n:data) add(out,"Jobicy",t(n,"jobTitle"),t(n,"companyName"),
                t(n,"jobGeo"),t(n,"jobDescription"),t(n,"url"),date(t(n,"pubDate")),
                tags(n.path("jobIndustry")),counts);
        } catch(Exception ex){ errors.put("Jobicy",ex.getMessage()); LOG.warning("Jobicy feed unavailable: "+ex.getMessage()); }
    }

    private void add(Map<Long,Job> out,String source,String title,String company,String location,String description,
                     String url,String posted,List<String> skills,Map<String,Integer> counts) {
        if(title.isBlank()||company.isBlank()||!url.startsWith("https://")) return;
        String key=(company+"|"+title+"|"+location).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9|]","");
        long id=stableId(source+"|"+key);
        String mode=location.toLowerCase(Locale.ROOT).contains("remote")?"Remote":"Not specified";
        Job job=new Job(id,title,company,source,location.isBlank()?"Not specified":location,mode,
            0,0,"Not disclosed","Not specified",posted,skills,"Not specified",url);
        out.putIfAbsent(id,job);
        counts.merge(source,1,Integer::sum);
    }

    private String t(JsonNode n,String field){ JsonNode v=n.path(field); return v.isMissingNode()||v.isNull()?"":v.asText("").trim(); }
    private boolean bool(JsonNode n,String field){return n.path(field).asBoolean(false);}
    private List<String> tags(JsonNode n){
        if(!n.isArray()) return List.of();
        List<String> values=new ArrayList<>(); n.forEach(v->{String s=v.asText("").trim();if(!s.isBlank()&&values.size()<20)values.add(s);});
        return List.copyOf(values);
    }
    private String date(String raw){
        if(raw.isBlank()) return "Not specified";
        try{return Instant.parse(raw).atZone(ZoneOffset.UTC).toLocalDate().toString();}catch(Exception ignored){}
        try{return OffsetDateTime.parse(raw).toLocalDate().toString();}catch(Exception ignored){}
        try{return LocalDate.parse(raw.substring(0,10)).toString();}catch(Exception ignored){}
        return "Not specified";
    }
    private long stableId(String value){
        try{byte[] hash=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            long id=0;for(int i=0;i<8;i++)id=(id<<8)|(hash[i]&255L);return id==Long.MIN_VALUE?Long.MAX_VALUE:Math.abs(id);
        }catch(Exception ex){return (long)value.hashCode()&0xffffffffL;}
    }
}
