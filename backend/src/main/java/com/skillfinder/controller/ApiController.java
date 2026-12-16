package com.skillfinder.controller;
import com.skillfinder.dto.*;import com.skillfinder.model.*;import com.skillfinder.service.*;import jakarta.validation.Valid;import org.springframework.http.MediaType;import org.springframework.web.bind.annotation.*;import org.springframework.web.multipart.MultipartFile;import java.security.Principal;import java.util.*;
@RestController @RequestMapping("/api")
public class ApiController {
private final ResumeParserService parser;private final JobService jobs;private final MatchingService matching;private final UserDataService data;private final ResumeDocumentService resumeDocuments;private final JoobleJobSearchService jooble;
public ApiController(ResumeParserService p,JobService j,MatchingService m,UserDataService d,ResumeDocumentService rd,JoobleJobSearchService jooble){parser=p;jobs=j;matching=m;data=d;resumeDocuments=rd;this.jooble=jooble;}
@PostMapping(value="/resumes/upload",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
public ResumeProfile upload(@RequestPart("file") MultipartFile file,Principal principal)throws Exception{
if(file.isEmpty()||file.getSize()>5*1024*1024)throw new IllegalArgumentException("File is empty or exceeds 5 MB.");
String name=Optional.ofNullable(file.getOriginalFilename()).orElse("").toLowerCase(Locale.ROOT);
if(!name.endsWith(".pdf")&&!name.endsWith(".docx"))throw new IllegalArgumentException("Upload a PDF or DOCX file.");
try{ResumeProfile profile=data.saveProfile(principal.getName(),parser.parse(parser.extractText(file)));String contentType=name.endsWith(".pdf")?"application/pdf":"application/vnd.openxmlformats-officedocument.wordprocessingml.document";resumeDocuments.save(principal.getName(),file.getOriginalFilename(),contentType,file.getBytes());return profile;}catch(IllegalArgumentException e){throw e;}catch(Exception e){throw new IllegalArgumentException("The uploaded resume could not be read or stored. Please upload a valid PDF or DOCX file.");}
}

@GetMapping("/resumes")
public Map<String,Object> resumeMetadata(Principal p){return resumeDocuments.metadata(p.getName());}
@GetMapping(value="/resumes/file")
public org.springframework.http.ResponseEntity<byte[]> downloadResume(@RequestParam(defaultValue="false") boolean inline,Principal p){
var document=resumeDocuments.get(p.getName());
var disposition=(inline?org.springframework.http.ContentDisposition.inline():org.springframework.http.ContentDisposition.attachment()).filename(document.getOriginalFilename(),java.nio.charset.StandardCharsets.UTF_8).build();
return org.springframework.http.ResponseEntity.ok().header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,disposition.toString()).contentType(org.springframework.http.MediaType.parseMediaType(document.getContentType())).body(document.getFileData());
}
@GetMapping(value="/resumes/preview",produces=MediaType.TEXT_PLAIN_VALUE)
public String previewResume(Principal p)throws Exception{
var document=resumeDocuments.get(p.getName());
return parser.extractText(document.getFileData(),document.getOriginalFilename());
}
@DeleteMapping("/resumes")
public Map<String,String> deleteResume(Principal p){resumeDocuments.delete(p.getName());return Map.of("message","Uploaded resume deleted.");}
@PostMapping("/resumes/parse-text") public ResumeProfile parseText(@RequestBody Map<String,String> body,Principal principal){
String text=body==null?"":body.getOrDefault("text","");if(text.isBlank())throw new IllegalArgumentException("Resume text cannot be empty.");
return data.saveProfile(principal.getName(),parser.parse(text));
}
@GetMapping("/profile") public ResumeProfile profile(Principal p){return data.getProfile(p.getName()).orElseThrow(()->new IllegalStateException("No resume profile found. Upload or paste a resume first."));}
@PutMapping("/profile") public ResumeProfile updateProfile(@Valid @RequestBody ResumeProfile profile,Principal p){return data.saveProfile(p.getName(),profile);}
@GetMapping("/jobs") public List<Job> jobs(@RequestParam(required=false)String company,@RequestParam(required=false)String location,@RequestParam(required=false)String q,@RequestParam(required=false)String workMode){return jobs.search(company,location,q,workMode,null);}
@GetMapping("/jobs/search") public List<Job> searchJobs(@RequestParam(defaultValue="")String q,@RequestParam(defaultValue="India")String location,@RequestParam(defaultValue="1")int page){
List<Job> combined=new ArrayList<>(jobs.search(null,null,null,null,null));
combined.addAll(jooble.search(q,location,page));
Map<String,Job> unique=new LinkedHashMap<>();
for(Job job:combined){String key=(job.company()+"|"+job.title()+"|"+job.location()).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9|]","");unique.putIfAbsent(key,job);}
return new ArrayList<>(unique.values());
}
@GetMapping("/jobs/matches") public List<JobMatch> matches(@RequestParam(defaultValue="0")int minScore,@RequestParam(required=false)String company,@RequestParam(required=false)String location,@RequestParam(required=false)String q,@RequestParam(required=false)String workMode,Principal p){
ResumeProfile profile=data.getProfile(p.getName()).orElseThrow(()->new IllegalStateException("Upload or paste a resume first."));
return matching.match(profile,jobs.search(company,location,q,workMode,null),Math.max(0,Math.min(100,minScore)));
}
@PostMapping("/saved-jobs") public Map<String,String> saveJob(@RequestBody Job job,Principal p){data.saveJob(p.getName(),job);return Map.of("message","Job saved.");}
@GetMapping("/saved-jobs") public List<Job> savedJobs(Principal p){return data.getSavedJobs(p.getName());}
@DeleteMapping("/saved-jobs/{jobId}") public Map<String,String> deleteSavedJob(@PathVariable Long jobId,Principal p){data.deleteSavedJob(p.getName(),jobId);return Map.of("message","Saved job removed.");}
@PostMapping("/applications") public Map<String,Object> addApplication(@Valid @RequestBody ApplicationRequest r,Principal p){return Map.of("id",data.addApplication(p.getName(),r),"message","Application record created.");}
@GetMapping("/applications") public List<Map<String,Object>> applications(Principal p){return data.getApplications(p.getName());}
@PatchMapping("/applications/{id}") public Map<String,String> updateApplication(@PathVariable Long id,@Valid @RequestBody ApplicationUpdateRequest r,Principal p){data.updateApplication(p.getName(),id,r);return Map.of("message","Application updated.");}
}