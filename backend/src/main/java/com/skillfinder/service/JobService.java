package com.skillfinder.service;

import com.skillfinder.model.*;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class JobService {
    private final List<Job> jobs = List.of(
        new Job(1L,"Java Developer","TCS","Service MNC","Bengaluru, Karnataka","Hybrid",2,5,"₹4–9 LPA","Full-time","7d", List.of("Java","Spring Boot","SQL","REST API","Hibernate","Git"),"Banking","https://www.tcs.com/careers"),
        new Job(2L,"Java Full Stack Engineer","Infosys","Service MNC","Pune, Maharashtra","Hybrid",2,4,"₹5–10 LPA","Full-time","24h", List.of("Java","Spring Boot","React","JavaScript","SQL","REST API"),"IT Services","https://career.infosys.com/"),
        new Job(3L,"Associate Software Engineer","Accenture","Service MNC","Chennai, Tamil Nadu","Onsite",1,3,"₹4–8 LPA","Full-time","7d", List.of("Java","Spring","SQL","Microservices","JUnit","Git"),"Finance","https://www.accenture.com/in-en/careers"),
        new Job(4L,"Software Engineer","IBM","Product MNC","Bengaluru, Karnataka","Hybrid",3,6,"₹8–16 LPA","Full-time","30d", List.of("Java","Microservices","Docker","Kubernetes","AWS","REST API"),"Cloud","https://www.ibm.com/careers"),
        new Job(5L,"Backend Developer","Amazon","Product MNC","Hyderabad, Telangana","Onsite",2,5,"₹10–22 LPA","Full-time","24h", List.of("Java","Data Structures","Microservices","AWS","SQL","Distributed Systems"),"E-commerce","https://www.amazon.jobs/"),
        new Job(6L,"Java Consultant","Deloitte","Consulting MNC","Mumbai, Maharashtra","Hybrid",2,5,"₹6–13 LPA","Full-time","7d", List.of("Java","Spring Boot","Hibernate","SQL","REST API","Agile"),"Consulting","https://www.deloitte.com/careers"),
        new Job(7L,"Software Engineer","Microsoft","Product MNC","Hyderabad, Telangana","Hybrid",3,7,"₹15–30 LPA","Full-time","30d", List.of("Java","Algorithms","Cloud","Azure","Distributed Systems","Testing"),"Cloud","https://careers.microsoft.com/")
    );
    public List<Job> search(String company, String location, String query, String workMode, String unused) {
        return jobs.stream().filter(j -> company == null || company.isBlank() || j.company().equalsIgnoreCase(company))
            .filter(j -> location == null || location.isBlank() || j.location().toLowerCase().contains(location.toLowerCase()))
            .filter(j -> query == null || query.isBlank() || (j.title()+" "+j.skills()).toLowerCase().contains(query.toLowerCase()))
            .filter(j -> workMode == null || workMode.isBlank() || j.workMode().equalsIgnoreCase(workMode)).toList();
    }
    public List<Job> all() { Map<Long,Job> all=new LinkedHashMap<>();jobs.forEach(j->all.put(j.id(),j));liveFeeds.getJobs().forEach(j->all.put(j.id(),j));return List.copyOf(all.values()); }
}
