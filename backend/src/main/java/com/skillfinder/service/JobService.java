package com.skillfinder.service;

import com.skillfinder.model.Job;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class JobService {
    private final ExternalJobFeedService liveFeeds;
    private final List<Job> sampleJobs = List.of(
        new Job(1L,"Java Developer","TCS","Sample listing","Bengaluru, Karnataka","Hybrid",2,5,"₹4–9 LPA","Full-time","Sample",List.of("Java","Spring Boot","SQL","REST API","Hibernate","Git"),"Banking",""),
        new Job(2L,"Java Full Stack Engineer","Infosys","Sample listing","Pune, Maharashtra","Hybrid",2,4,"₹5–10 LPA","Full-time","Sample",List.of("Java","Spring Boot","React","JavaScript","SQL","REST API"),"IT Services",""),
        new Job(3L,"Associate Software Engineer","Accenture","Sample listing","Chennai, Tamil Nadu","Onsite",1,3,"₹4–8 LPA","Full-time","Sample",List.of("Java","Spring","SQL","Microservices","JUnit","Git"),"Finance",""),
        new Job(4L,"Software Engineer","IBM","Sample listing","Bengaluru, Karnataka","Hybrid",3,6,"₹8–16 LPA","Full-time","Sample",List.of("Java","Microservices","Docker","Kubernetes","AWS","REST API"),"Cloud",""),
        new Job(5L,"Backend Developer","Amazon","Sample listing","Hyderabad, Telangana","Onsite",2,5,"₹10–22 LPA","Full-time","Sample",List.of("Java","Data Structures","Microservices","AWS","SQL","Distributed Systems"),"E-commerce",""),
        new Job(6L,"Java Consultant","Deloitte","Sample listing","Mumbai, Maharashtra","Hybrid",2,5,"₹6–13 LPA","Full-time","Sample",List.of("Java","Spring Boot","Hibernate","SQL","REST API","Agile"),"Consulting",""),
        new Job(7L,"Software Engineer","Microsoft","Sample listing","Hyderabad, Telangana","Hybrid",3,7,"₹15–30 LPA","Full-time","Sample",List.of("Java","Algorithms","Cloud","Azure","Distributed Systems","Testing"),"Cloud","")
    );
    public JobService(ExternalJobFeedService liveFeeds){this.liveFeeds=liveFeeds;}
    public List<Job> search(String company,String location,String query,String workMode,String unused) {
        Map<Long,Job> combined=new LinkedHashMap<>();
        liveFeeds.getJobs().forEach(j->combined.put(j.id(),j));
        sampleJobs.forEach(j->combined.putIfAbsent(j.id(),j));
        return combined.values().stream()
            .filter(j->company==null||company.isBlank()||j.company().equalsIgnoreCase(company))
            .filter(j->location==null||location.isBlank()||j.location().toLowerCase().contains(location.toLowerCase()))
            .filter(j->query==null||query.isBlank()||(j.title()+" "+j.company()+" "+j.skills()).toLowerCase().contains(query.toLowerCase()))
            .filter(j->workMode==null||workMode.isBlank()||j.workMode().equalsIgnoreCase(workMode))
            .toList();
    }
    public List<Job> all(){return search(null,null,null,null,null);}
}
