package com.skillfinder.repository;

import com.skillfinder.entity.JobFeedSnapshotEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobFeedSnapshotRepository extends JpaRepository<JobFeedSnapshotEntity, String> {}
