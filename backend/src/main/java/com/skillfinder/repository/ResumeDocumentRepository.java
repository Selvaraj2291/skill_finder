package com.skillfinder.repository;

import com.skillfinder.entity.ResumeDocumentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ResumeDocumentRepository extends JpaRepository<ResumeDocumentEntity,Long> {
    Optional<ResumeDocumentEntity> findByUser_EmailIgnoreCase(String email);
    void deleteByUser_EmailIgnoreCase(String email);
}