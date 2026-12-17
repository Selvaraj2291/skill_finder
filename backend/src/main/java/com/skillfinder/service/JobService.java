package com.skillfinder.service;
import com.skillfinder.model.Job;
import org.springframework.stereotype.Service;
import java.util.*;
@Service
public class JobService {
 private final ExternalJobFeedService liveFeeds;
 public JobService(ExternalJobFeedService liveFeeds){this.liveFeeds=liveFeeds;}
 public List<Job> search(String company,String location,String query,String workMode,String unused){
  return liveFeeds.getJobs().stream()
   .filter(j->company==null||company.isBlank()||j.company()!=null&&j.company().trim().equalsIgnoreCase(company.trim()))
   .filter(j->location==null||location.isBlank()||j.location()!=null&&j.location().toLowerCase(Locale.ROOT).contains(location.trim().toLowerCase(Locale.ROOT)))
   .filter(j->query==null||query.isBlank()||(Objects.toString(j.title(),"")+" "+Objects.toString(j.company(),"")+" "+Objects.toString(j.skills(),"")).toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT)))
   .filter(j->workMode==null||workMode.isBlank()||j.workMode().equalsIgnoreCase(workMode))
   .toList();
 }
 public List<Job> all(){return search(null,null,null,null,null);}
 public Map<String,Object> feedStatus(){return liveFeeds.getFeedStatus();}
}