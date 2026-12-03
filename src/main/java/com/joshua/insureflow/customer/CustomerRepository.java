package com.joshua.insureflow.customer;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, Long> {



    boolean existsByEmail(String email);

    boolean existsByPhoneNumber(String phoneNumber);
}