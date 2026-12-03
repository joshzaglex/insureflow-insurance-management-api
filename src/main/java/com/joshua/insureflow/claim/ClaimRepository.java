package com.joshua.insureflow.claim;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClaimRepository extends JpaRepository<Claim, Long> {

    Page<Claim> findByPolicyIdOrderBySubmittedAtDesc(Long policyId, Pageable pageable);
}