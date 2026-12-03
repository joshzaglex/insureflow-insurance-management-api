package com.joshua.insureflow.policy;

import com.joshua.insureflow.customer.Customer;
import com.joshua.insureflow.customer.CustomerRepository;
import com.joshua.insureflow.exception.BusinessRuleException;
import com.joshua.insureflow.exception.ResourceNotFoundException;
import com.joshua.insureflow.policy.dto.PolicyRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PolicyServiceTest {

    @Mock
    private PolicyRepository policyRepository;

    @Mock
    private CustomerRepository customerRepository;

    @InjectMocks
    private PolicyService policyService;

    // ---------- helpers ----------

    private PolicyRequest validRequest() {
        LocalDate today = LocalDate.now();
        return new PolicyRequest(1L, PolicyType.MOTOR,
                today.plusDays(1), today.plusDays(366), new BigDecimal("50000.00"));
    }

    private Policy policyInStatus(PolicyStatus status) {
        LocalDate today = LocalDate.now();
        return new Policy("MOT-2026-001", Mockito.mock(Customer.class), PolicyType.MOTOR,
                today.minusDays(30), today.plusDays(335),
                new BigDecimal("50000.00"), status);
    }

    // ---------- createPolicy ----------

    @Test
    void createPolicy_whenCustomerNotFound_throwsAndSavesNothing() {
        when(customerRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> policyService.createPolicy(validRequest()));

        verify(policyRepository, never()).save(any());
    }

    @Test
    void createPolicy_whenOverlappingPolicyExists_throwsAndSavesNothing() {
        when(customerRepository.findById(1L))
                .thenReturn(Optional.of(Mockito.mock(Customer.class)));
        when(policyRepository.existsOverlappingPolicy(any(), any(), any(), any(), any()))
                .thenReturn(true);

        assertThrows(BusinessRuleException.class,
                () -> policyService.createPolicy(validRequest()));

        verify(policyRepository, never()).save(any());
    }

    @Test
    void createPolicy_whenValid_savesPendingPolicyWithGeneratedNumber() {
        PolicyRequest request = validRequest();
        when(customerRepository.findById(1L))
                .thenReturn(Optional.of(Mockito.mock(Customer.class)));
        when(policyRepository.existsOverlappingPolicy(any(), any(), any(), any(), any()))
                .thenReturn(false);
        when(policyRepository.countByPolicyNumberStartingWith(any()))
                .thenReturn(4L);
        when(policyRepository.save(any(Policy.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        policyService.createPolicy(request);

        verify(policyRepository).existsOverlappingPolicy(
                eq(1L), eq(request.policyType()),
                eq(List.of(PolicyStatus.PENDING, PolicyStatus.ACTIVE)),
                eq(request.startDate()), eq(request.expiryDate()));

        ArgumentCaptor<Policy> captor = ArgumentCaptor.forClass(Policy.class);
        verify(policyRepository).save(captor.capture());
        Policy saved = captor.getValue();

        String expectedNumber =
                request.policyType().getCode() + "-" + LocalDate.now().getYear() + "-005";
        assertEquals(PolicyStatus.PENDING, saved.getStatus());
        assertEquals(expectedNumber, saved.getPolicyNumber());
    }

    // ---------- activate / cancel: not found ----------

    @Test
    void activatePolicy_whenNotFound_throws() {
        when(policyRepository.findById(9L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> policyService.activatePolicy(9L));
    }

    @Test
    void cancelPolicy_whenNotFound_throws() {
        when(policyRepository.findById(9L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> policyService.cancelPolicy(9L));
    }

    // ---------- valid transitions ----------

    @Test
    void activatePolicy_whenPending_movesToActive() {
        Policy policy = policyInStatus(PolicyStatus.PENDING);
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));

        policyService.activatePolicy(1L);

        assertEquals(PolicyStatus.ACTIVE, policy.getStatus());
        verify(policyRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = PolicyStatus.class, names = {"PENDING", "ACTIVE"})
    void cancelPolicy_fromPendingOrActive_movesToCancelled(PolicyStatus from) {
        Policy policy = policyInStatus(from);
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));

        policyService.cancelPolicy(1L);

        assertEquals(PolicyStatus.CANCELLED, policy.getStatus());
        verify(policyRepository, never()).save(any());
    }

    // ---------- illegal transitions: 422, state unchanged ----------

    @ParameterizedTest
    @EnumSource(value = PolicyStatus.class, names = {"ACTIVE", "EXPIRED", "CANCELLED"})
    void activatePolicy_fromIllegalStatus_throwsAndLeavesPolicyUnchanged(PolicyStatus from) {
        Policy policy = policyInStatus(from);
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));

        assertThrows(BusinessRuleException.class, () -> policyService.activatePolicy(1L));

        assertEquals(from, policy.getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = PolicyStatus.class, names = {"EXPIRED", "CANCELLED"})
    void cancelPolicy_fromTerminalStatus_throwsAndLeavesPolicyUnchanged(PolicyStatus from) {
        Policy policy = policyInStatus(from);
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));

        assertThrows(BusinessRuleException.class, () -> policyService.cancelPolicy(1L));

        assertEquals(from, policy.getStatus());
    }

    // ---------- expireOverduePolicies (P-8) ----------

    @Test
    void expireOverduePolicies_flipsEveryOverdueActivePolicyToExpired() {
        Policy first = policyInStatus(PolicyStatus.ACTIVE);
        Policy second = policyInStatus(PolicyStatus.ACTIVE);
        when(policyRepository.findByStatusAndExpiryDateBefore(
                eq(PolicyStatus.ACTIVE), any(LocalDate.class)))
                .thenReturn(List.of(first, second));

        int count = policyService.expireOverduePolicies();

        assertEquals(2, count);
        assertEquals(PolicyStatus.EXPIRED, first.getStatus());
        assertEquals(PolicyStatus.EXPIRED, second.getStatus());
        verify(policyRepository, never()).save(any());
    }

    @Test
    void expireOverduePolicies_whenNoneOverdue_returnsZero() {
        when(policyRepository.findByStatusAndExpiryDateBefore(
                eq(PolicyStatus.ACTIVE), any(LocalDate.class)))
                .thenReturn(List.of());

        assertEquals(0, policyService.expireOverduePolicies());
    }
}