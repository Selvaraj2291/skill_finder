package com.skillfinder.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "job_feed_snapshots")
public class JobFeedSnapshotEntity {
    @Id
    @Column(name = "snapshot_key", length = 32, nullable = false)
    private String id;

    @Column(name = "jobs_json", nullable = false, columnDefinition = "text")
    private String jobsJson;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected JobFeedSnapshotEntity() {}

    public JobFeedSnapshotEntity(String id, String jobsJson, Instant updatedAt) {
        this.id = id;
        this.jobsJson = jobsJson;
        this.updatedAt = updatedAt;
    }

    public String getId() { return id; }
    public String getJobsJson() { return jobsJson; }
    public void setJobsJson(String jobsJson) { this.jobsJson = jobsJson; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
