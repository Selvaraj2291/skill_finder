package com.skillfinder.service;

import com.skillfinder.model.ResumeProfile;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.io.ByteArrayInputStream;
import java.util.*;
import java.util.regex.*;

@Service
public class ResumeParserService {
    public String extractText(MultipartFile file) throws Exception {
        return extractText(file.getBytes(), file.getOriginalFilename());
    }

    public String extractText(byte[] bytes, String originalFilename) throws Exception {
        String filename = Optional.ofNullable(originalFilename).orElse("").toLowerCase(Locale.ROOT);
        if (filename.endsWith(".pdf")) {
            try (var pdf = Loader.loadPDF(file.getBytes())) {
                return new PDFTextStripper().getText(pdf);
            }
        }
        if (filename.endsWith(".docx")) {
            try (var doc = new XWPFDocument(new ByteArrayInputStream(file.getBytes()))) {
                StringBuilder text = new StringBuilder();
                doc.getParagraphs().forEach(p -> text.append(p.getText()).append("\n"));
                doc.getTables().forEach(t -> t.getRows().forEach(row ->
                    row.getTableCells().forEach(cell -> text.append(cell.getText()).append(" "))));
                return text.toString();
            }
        }
        throw new IllegalArgumentException("Only PDF and DOCX files are supported.");
    }

    public ResumeProfile parse(String text) {
        String source = Objects.requireNonNullElse(text, "");
        List<String> known = List.of("Java","Spring Boot","Spring MVC","Hibernate","JPA","SQL","Oracle SQL",
            "PostgreSQL","REST API","Microservices","JUnit","Mockito","Git","Maven","Jenkins","React",
            "JavaScript","HTML","CSS","Docker","Kubernetes","AWS","Azure","Kafka","JSP","Linux",
            "Data Structures","Algorithms","System Design");
        List<String> skills = known.stream().filter(s -> Pattern.compile(
            "\\b" + Pattern.quote(s) + "\\b", Pattern.CASE_INSENSITIVE).matcher(source).find()).toList();
        String email = find(source, "[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}");
        String phone = find(source, "(?:\\+?91[- ]?)?[6-9]\\d{9}");
        String name = source.lines().map(String::trim).filter(s -> !s.isBlank()).findFirst().orElse("Candidate");
        double years = 0;
        Matcher exp = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*\\+?\\s*years?", Pattern.CASE_INSENSITIVE).matcher(source);
        if (exp.find()) try { years = Double.parseDouble(exp.group(1)); } catch (NumberFormatException ignored) {}
        List<String> roles = source.toLowerCase(Locale.ROOT).contains("java") ?
            List.of("Java Developer", "Software Engineer") : List.of("Software Engineer");
        List<String> domains = source.toLowerCase(Locale.ROOT).contains("bank") ? List.of("Banking") : List.of("IT");
        return new ResumeProfile(name, email, phone, source.length() > 240 ? source.substring(0,240) : source,
            years, skills, List.of(), List.of(), roles, domains, List.of(), List.of(), List.of(), List.of(), roles,
            years >= 5 ? "Mid-level" : "Early career");
    }

    private String find(String source, String regex) {
        Matcher matcher = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(source);
        return matcher.find() ? matcher.group() : "";
    }
}
