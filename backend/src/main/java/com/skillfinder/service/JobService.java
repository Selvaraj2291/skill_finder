package com.skillfinder.service;
import com.skillfinder.model.Job;
import org.springframework.stereotype.Service;
import java.util.*;
import java.time.LocalDate;
import java.time.ZoneOffset;
@Service
public class JobService {
 private final ExternalJobFeedService liveFeeds;
 public JobService(ExternalJobFeedService liveFeeds){this.liveFeeds=liveFeeds;}
 public List<Job> search(String company,String location,String query,String workMode,String unused){
  LocalDate today = LocalDate.now(ZoneOffset.UTC);
  LocalDate cutoff = today.minusDays(30);
  return liveFeeds.getJobs().stream()
   .filter(j -> postedWithinWindow(j.postedDate(), cutoff, today))
   .filter(j->company==null||company.isBlank()||j.company()!=null&&j.company().trim().equalsIgnoreCase(company.trim()))
   .filter(j->location==null||location.isBlank()||j.location()!=null&&j.location().toLowerCase(Locale.ROOT).contains(location.trim().toLowerCase(Locale.ROOT)))
   .filter(j->query==null||query.isBlank()||(Objects.toString(j.title(),"")+" "+Objects.toString(j.company(),"")+" "+Objects.toString(j.skills(),"")).toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT)))
   .filter(j->workMode==null||workMode.isBlank()||j.workMode()!=null&&j.workMode().equalsIgnoreCase(workMode))
   .toList();
 }
 private boolean postedWithinWindow(String value, LocalDate cutoff, LocalDate today) {
  if (value == null || value.isBlank() || value.equalsIgnoreCase("Not specified") || value.equalsIgnoreCase("Recently")) return true;
  try {
   LocalDate posted = LocalDate.parse(value.length() >= 10 ? value.substring(0, 10) : value);
   return !posted.isBefore(cutoff) && !posted.isAfter(today.plusDays(1));
  } catch (Exception ignored) { return true; }
 }
 public List<Job> all(){return search(null,null,null,null,null);}
 public Map<String,Object> feedStatus(){return liveFeeds.getFeedStatus();}
}