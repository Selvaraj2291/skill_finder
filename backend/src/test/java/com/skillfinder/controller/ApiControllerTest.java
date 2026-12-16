package com.skillfinder.controller;
import com.skillfinder.model.Job;import com.skillfinder.model.ResumeProfile;import com.skillfinder.service.JobService;import com.skillfinder.service.MatchingService;import com.skillfinder.service.ResumeParserService;import com.skillfinder.service.UserDataService;import com.skillfinder.service.ResumeDocumentService;import com.skillfinder.security.JwtService;import org.springframework.security.core.userdetails.UserDetailsService;import org.junit.jupiter.api.Test;import org.springframework.beans.factory.annotation.Autowired;import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;import org.springframework.http.MediaType;import org.springframework.mock.web.MockMultipartFile;import org.springframework.test.context.bean.override.mockito.MockitoBean;import org.springframework.security.test.context.support.WithMockUser;import org.springframework.test.web.servlet.MockMvc;import java.util.List;import java.util.Optional;
import static org.mockito.Mockito.*;import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@WebMvcTest(ApiController.class) @AutoConfigureMockMvc(addFilters=false) @WithMockUser(username="test@example.com")
class ApiControllerTest {
@Autowired MockMvc mvc;@MockitoBean ResumeParserService parser;@MockitoBean JobService jobs;@MockitoBean MatchingService matching;@MockitoBean UserDataService data;@MockitoBean ResumeDocumentService resumeDocuments;@MockitoBean com.skillfinder.service.JoobleJobSearchService jooble;@MockitoBean JwtService jwtService;@MockitoBean UserDetailsService userDetailsService;
private ResumeProfile profile(){return new ResumeProfile("Test Candidate","test@example.com","9876543210","Java developer",2,List.of("Java"),List.of(),List.of(),List.of("Java Developer"),List.of("IT"),List.of(),List.of(),List.of(),List.of(),List.of("Java Developer"),"Early career");}
@Test void getJobsReturnsList()throws Exception{Job job=new Job(1L,"Java Developer","Example Co","Product","Chennai","Hybrid",2,5,"Not specified","Full-time","Today",List.of("Java"),"IT","https://example.com");when(jobs.search(null,null,null,null,null)).thenReturn(List.of(job));mvc.perform(get("/api/jobs")).andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Java Developer"));}
@Test void parseTextSavesProfileForAuthenticatedUser()throws Exception{when(parser.parse("Java developer with 2 years experience")).thenReturn(profile());when(data.saveProfile("test@example.com",profile())).thenReturn(profile());mvc.perform(post("/api/resumes/parse-text").principal(()->"test@example.com").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Java developer with 2 years experience\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Test Candidate"));verify(data).saveProfile("test@example.com",profile());}
@Test void matchesWithoutProfileReturnsConflict()throws Exception{when(data.getProfile("test@example.com")).thenReturn(Optional.empty());mvc.perform(get("/api/jobs/matches").principal(()->"test@example.com")).andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("Upload or paste a resume first."));}
@Test void uploadRejectsUnsupportedType()throws Exception{MockMultipartFile f=new MockMultipartFile("file","resume.txt","text/plain","text".getBytes());mvc.perform(multipart("/api/resumes/upload").file(f)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("Upload a PDF or DOCX file."));}
@Test void uploadRejectsEmptyFile()throws Exception{MockMultipartFile f=new MockMultipartFile("file","resume.pdf","application/pdf",new byte[0]);mvc.perform(multipart("/api/resumes/upload").file(f)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("File is empty or exceeds 5 MB."));}
@Test void uploadRejectsCorruptedPdfWithReadableValidationMessage()throws Exception{
MockMultipartFile f=new MockMultipartFile("file","resume.pdf","application/pdf","not a real pdf".getBytes());
when(parser.extractText(any())).thenThrow(new java.io.IOException("invalid PDF"));
mvc.perform(multipart("/api/resumes/upload").file(f).principal(()->"test@example.com"))
.andExpect(status().isBadRequest())
.andExpect(jsonPath("$.error").value("The uploaded resume could not be read or stored. Please upload a valid PDF or DOCX file."));
}

@Test void unifiedSearchCombinesEmployerAndJoobleResults()throws Exception{
Job job=new Job(2L,"Java Developer","Jooble Co","Aggregated listing","Chennai, India","Hybrid",2,5,"Not disclosed","Full-time","2026-12-16",List.of("Java"),"Jooble · employer","https://jobs.example.com/1");
when(jobs.search(null,null,null,null,null)).thenReturn(List.of());
when(jooble.search("Java","India",1)).thenReturn(List.of(job));
mvc.perform(get("/api/jobs/search").param("q","Java").param("location","India").principal(()->"test@example.com"))
.andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Java Developer"));
verify(jooble).search("Java","India",1);
}

}