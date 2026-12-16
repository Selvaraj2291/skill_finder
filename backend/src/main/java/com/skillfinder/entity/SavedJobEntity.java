package com.skillfinder.entity;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="saved_jobs",uniqueConstraints=@UniqueConstraint(name="uk_saved_job_user_job",columnNames={"user_id","job_id"}))
public class SavedJobEntity {
@Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
@ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="user_id",nullable=false) private AppUser user;
@Column(name="job_id",nullable=false) private Long jobId;
@Column(name="job_json",nullable=false,columnDefinition="text") private String jobJson;
@Column(nullable=false) private Instant savedAt=Instant.now();
protected SavedJobEntity(){} public SavedJobEntity(AppUser user,Long jobId,String jobJson){this.user=user;this.jobId=jobId;this.jobJson=jobJson;}
public Long getId(){return id;} public Long getJobId(){return jobId;} public String getJobJson(){return jobJson;}
}