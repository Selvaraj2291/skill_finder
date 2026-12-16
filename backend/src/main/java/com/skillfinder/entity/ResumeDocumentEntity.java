package com.skillfinder.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="resume_documents", uniqueConstraints=@UniqueConstraint(name="uk_resume_document_user", columnNames="user_id"))
public class ResumeDocumentEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @OneToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="user_id", nullable=false, unique=true)
    private AppUser user;
    @Column(name="original_filename", nullable=false, length=255) private String originalFilename;
    @Column(name="content_type", nullable=false, length=100) private String contentType;
    @Column(name="file_size", nullable=false) private long fileSize;
    @Column(name="sha256", nullable=false, length=64) private String sha256;
    @Column(name="file_data", nullable=false, columnDefinition="bytea") private byte[] fileData;
    @Column(name="uploaded_at", nullable=false) private Instant uploadedAt=Instant.now();
    protected ResumeDocumentEntity() {}
    public ResumeDocumentEntity(AppUser user,String originalFilename,String contentType,byte[] fileData,String sha256) {
        this.user=user;this.originalFilename=originalFilename;this.contentType=contentType;
        this.fileData=fileData;this.fileSize=fileData.length;this.sha256=sha256;
    }
    public Long getId(){return id;} public String getOriginalFilename(){return originalFilename;}
    public String getContentType(){return contentType;} public long getFileSize(){return fileSize;}
    public String getSha256(){return sha256;} public byte[] getFileData(){return fileData;}
    public Instant getUploadedAt(){return uploadedAt;}
}