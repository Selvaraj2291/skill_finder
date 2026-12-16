package com.skillfinder.entity;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="candidate_profiles",uniqueConstraints=@UniqueConstraint(name="uk_profile_user",columnNames="user_id"))
public class ResumeProfileEntity {
@Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
@OneToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="user_id",nullable=false,unique=true) private AppUser user;
@Column(name="profile_json",nullable=false,columnDefinition="text") private String profileJson;
@Column(nullable=false) private Instant updatedAt=Instant.now();
protected ResumeProfileEntity(){} public ResumeProfileEntity(AppUser user,String profileJson){this.user=user;this.profileJson=profileJson;}
public String getProfileJson(){return profileJson;} public void setProfileJson(String value){profileJson=value;updatedAt=Instant.now();}
}