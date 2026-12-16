package com.skillfinder.repository;
import com.skillfinder.entity.ResumeProfileEntity;import org.springframework.data.jpa.repository.JpaRepository;import java.util.Optional;
public interface ResumeProfileRepository extends JpaRepository<ResumeProfileEntity,Long>{Optional<ResumeProfileEntity> findByUserId(Long userId);}