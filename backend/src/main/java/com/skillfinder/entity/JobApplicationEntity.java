package com.skillfinder.entity;
import jakarta.persistence.*;import java.time.Instant;import java.time.LocalDate;
@Entity @Table(name="job_applications")
public class JobApplicationEntity {
@Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
@ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="user_id",nullable=false) private AppUser user;
@Column(name="job_id",nullable=false) private Long jobId;
@Column(name="job_json",nullable=false,columnDefinition="text") private String jobJson;
@Column(nullable=false,length=20) private String status; private LocalDate appliedDate;
@Column(length=2000) private String notes;
@Column(nullable=false) private Instant createdAt=Instant.now(); @Column(nullable=false) private Instant updatedAt=Instant.now();
protected JobApplicationEntity(){} public JobApplicationEntity(AppUser user,Long jobId,String jobJson,String status,LocalDate appliedDate,String notes){this.user=user;this.jobId=jobId;this.jobJson=jobJson;this.status=status;this.appliedDate=appliedDate;this.notes=notes;}
public Long getId(){return id;} public Long getJobId(){return jobId;} public String getJobJson(){return jobJson;} public String getStatus(){return status;} public LocalDate getAppliedDate(){return appliedDate;} public String getNotes(){return notes;}
public void update(String status,LocalDate date,String notes){this.status=status;this.appliedDate=date;this.notes=notes;this.updatedAt=Instant.now();}
}