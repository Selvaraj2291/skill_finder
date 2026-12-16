package com.skillfinder.service;

import com.skillfinder.entity.ResumeDocumentEntity;
import com.skillfinder.repository.AppUserRepository;
import com.skillfinder.repository.ResumeDocumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

@Service
public class ResumeDocumentService {
    private final AppUserRepository users;
    private final ResumeDocumentRepository documents;
    public ResumeDocumentService(AppUserRepository users,ResumeDocumentRepository documents){this.users=users;this.documents=documents;}

    @Transactional
    public Map<String,Object> save(String email,String filename,String contentType,byte[] bytes) {
        var user=users.findByEmailIgnoreCase(email).orElseThrow();
        try {
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            var entity=documents.findByUser_EmailIgnoreCase(email)
                .map(existing -> {documents.delete(existing);documents.flush();return new ResumeDocumentEntity(user,filename,contentType,bytes,hash);})
                .orElseGet(()->new ResumeDocumentEntity(user,filename,contentType,bytes,hash));
            var saved=documents.save(entity);
            return metadata(saved);
        } catch(Exception e){throw new IllegalStateException("Unable to securely store resume.",e);}
    }
    @Transactional(readOnly=true)
    public ResumeDocumentEntity get(String email) {
        return documents.findByUser_EmailIgnoreCase(email).orElseThrow(()->new IllegalStateException("No uploaded resume found."));
    }
    @Transactional(readOnly=true)
    public Map<String,Object> metadata(String email){return metadata(get(email));}
    @Transactional
    public void delete(String email){documents.deleteByUser_EmailIgnoreCase(email);}
    private Map<String,Object> metadata(ResumeDocumentEntity d) {
        return Map.of("id",d.getId(),"filename",d.getOriginalFilename(),"contentType",d.getContentType(),
            "size",d.getFileSize(),"sha256",d.getSha256(),"uploadedAt",d.getUploadedAt().toString());
    }
}