package com.joshua.insureflow.claim;

import com.joshua.insureflow.claim.dto.CreateClaimRequest;
import com.joshua.insureflow.exception.BusinessRuleException;
import com.joshua.insureflow.exception.ResourceNotFoundException;
import com.joshua.insureflow.policy.Policy;
import com.joshua.insureflow.policy.PolicyRepository;
import com.joshua.insureflow.policy.PolicyStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.mockito.Mockito.lenient;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.provider.EnumSource;
import com.joshua.insureflow.claim.dto.RejectClaimRequest;
import static org.junit.jupiter.api.Assertions.assertNotNull;


@ExtendWith(MockitoExtension.class)
class ClaimServiceTest {

    @Mock
    private ClaimRepository claimRepository;

    @Mock
    private PolicyRepository policyRepository;

    @InjectMocks
    private ClaimService claimService;

    private CreateClaimRequest validRequest() {
        return new CreateClaimRequest(new BigDecimal("1000.00"), "Test incident", LocalDate.now());
    }
    private Policy policyWithStatus(PolicyStatus status, LocalDate start, LocalDate expiry) {
        Policy policy = Mockito.mock(Policy.class);
        when(policy.getStatus()).thenReturn(status);
        lenient().when(policy.getStartDate()).thenReturn(start);
        lenient().when(policy.getExpiryDate()).thenReturn(expiry);
        return policy;
    }

    @Test
    void submitClaim_whenPolicyNotFound_throwsAndSavesNothing() {
        when(policyRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> claimService.submitClaim(1L, validRequest()));

        verify(claimRepository, never()).save(any());
    }

    @Test
    void submitClaim_whenPolicyNotActive_throwsAndSavesNothing() {
        Policy policy = org.mockito.Mockito.mock(Policy.class);
        when(policy.getStatus()).thenReturn(PolicyStatus.PENDING);
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));

        assertThrows(BusinessRuleException.class,
                () -> claimService.submitClaim(1L, validRequest()));

        verify(claimRepository, never()).save(any());

    }
    private static final ZoneId LAGOS = ZoneId.of("Africa/Lagos");

    private Policy activePolicy(LocalDate start, LocalDate expiry) {
        Policy policy = Mockito.mock(Policy.class);
        when(policy.getStatus()).thenReturn(PolicyStatus.ACTIVE);
        // lenient: the service stops at the first failing date check,
        // so not every path reads both dates
        lenient().when(policy.getStartDate()).thenReturn(start);
        lenient().when(policy.getExpiryDate()).thenReturn(expiry);
        return policy;
    }

    @Test
    void submitClaim_whenIncidentAfterExpiry_throwsAndSavesNothing() {
        LocalDate today = LocalDate.now(LAGOS);
        Policy policy = activePolicy(today.minusDays(60), today.minusDays(10));
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));
        CreateClaimRequest request =
                new CreateClaimRequest(new BigDecimal("1000.00"), "Late incident", today.minusDays(5));

        assertThrows(BusinessRuleException.class,
                () -> claimService.submitClaim(1L, request));

        verify(claimRepository, never()).save(any());
    }

    @Test
    void submitClaim_whenValid_savesSubmittedClaim() {
        LocalDate today = LocalDate.now(LAGOS);
        Policy policy = activePolicy(today.minusDays(30), today.plusDays(335));
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));
        when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));
        CreateClaimRequest request =
                new CreateClaimRequest(new BigDecimal("1000.00"), "Valid incident", today.minusDays(5));

        claimService.submitClaim(1L, request);

        ArgumentCaptor<Claim> captor = ArgumentCaptor.forClass(Claim.class);
        verify(claimRepository).save(captor.capture());
        Claim saved = captor.getValue();
        assertEquals(ClaimStatus.SUBMITTED, saved.getStatus());
        assertEquals(new BigDecimal("1000.00"), saved.getClaimAmount());
        assertEquals(today.minusDays(5), saved.getIncidentDate());
        assertEquals("Valid incident", saved.getDescription());
    }

    @Test
    void submitClaim_whenIncidentBeforeStart_throwsAndSavesNothing() {
        LocalDate today = LocalDate.now(LAGOS);
        Policy policy = activePolicy(today.minusDays(10), today.plusDays(30));
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));
        CreateClaimRequest request =
                new CreateClaimRequest(new BigDecimal("1000.00"), "Too early", today.minusDays(11));

        assertThrows(BusinessRuleException.class,
                () -> claimService.submitClaim(1L, request));

        verify(claimRepository, never()).save(any());
    }

    @Test
    void submitClaim_whenIncidentInFuture_throwsAndSavesNothing() {
        LocalDate today = LocalDate.now(LAGOS);
        Policy policy = activePolicy(today.minusDays(30), today.plusDays(30));
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));
        CreateClaimRequest request =
                new CreateClaimRequest(new BigDecimal("1000.00"), "Future", today.plusDays(1));

        assertThrows(BusinessRuleException.class,
                () -> claimService.submitClaim(1L, request));

        verify(claimRepository, never()).save(any());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "incident on startDate,   -10, 30, -10",
            "incident on expiryDate,  -30, -2, -2",
            "incident today,          -10, 30,  0"
    })
    void submitClaim_onInclusiveBoundaries_savesClaim(
            String label, int startOffset, int expiryOffset, int incidentOffset) {
        LocalDate today = LocalDate.now(LAGOS);
        LocalDate incident = today.plusDays(incidentOffset);
        Policy policy = activePolicy(today.plusDays(startOffset), today.plusDays(expiryOffset));
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));
        when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));
        CreateClaimRequest request =
                new CreateClaimRequest(new BigDecimal("1000.00"), "Boundary", incident);

        claimService.submitClaim(1L, request);

        ArgumentCaptor<Claim> captor = ArgumentCaptor.forClass(Claim.class);
        verify(claimRepository).save(captor.capture());
        assertEquals(incident, captor.getValue().getIncidentDate());
        assertEquals(ClaimStatus.SUBMITTED, captor.getValue().getStatus());
    }

    private Claim claimInStatus(ClaimStatus status) {
        Claim claim = new Claim(Mockito.mock(Policy.class), new BigDecimal("1000.00"),
                LocalDate.now(LAGOS), "Test claim");
        switch (status) {
            case SUBMITTED -> { }
            case UNDER_REVIEW -> claim.review();
            case APPROVED -> { claim.review(); claim.approve(); }
            case REJECTED -> { claim.review(); claim.reject("seed reason"); }
        }
        return claim;
    }

    // ---- 404 ----
    @Test
    void reviewClaim_whenClaimNotFound_throws() {
        when(claimRepository.findById(9L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> claimService.reviewClaim(9L));
    }

    @Test
    void approveClaim_whenClaimNotFound_throws() {
        when(claimRepository.findById(9L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> claimService.approveClaim(9L));
    }

    @Test
    void rejectClaim_whenClaimNotFound_throws() {
        when(claimRepository.findById(9L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> claimService.rejectClaim(9L, new RejectClaimRequest("reason")));
    }

    // ---- valid transitions ----
    @Test
    void reviewClaim_whenSubmitted_movesToUnderReview() {
        Claim claim = claimInStatus(ClaimStatus.SUBMITTED);
        when(claimRepository.findById(1L)).thenReturn(Optional.of(claim));

        claimService.reviewClaim(1L);

        assertEquals(ClaimStatus.UNDER_REVIEW, claim.getStatus());
        verify(claimRepository, never()).save(any());
    }

    @Test
    void approveClaim_whenUnderReview_movesToApprovedAndSetsDecidedAt() {
        Claim claim = claimInStatus(ClaimStatus.UNDER_REVIEW);
        when(claimRepository.findById(1L)).thenReturn(Optional.of(claim));

        claimService.approveClaim(1L);

        assertEquals(ClaimStatus.APPROVED, claim.getStatus());
        assertNotNull(claim.getDecidedAt());
        verify(claimRepository, never()).save(any());
    }

    @Test
    void rejectClaim_whenUnderReview_movesToRejectedWithReason() {
        Claim claim = claimInStatus(ClaimStatus.UNDER_REVIEW);
        when(claimRepository.findById(1L)).thenReturn(Optional.of(claim));

        claimService.rejectClaim(1L, new RejectClaimRequest("Insufficient evidence"));

        assertEquals(ClaimStatus.REJECTED, claim.getStatus());
        assertEquals("Insufficient evidence", claim.getRejectionReason());
        assertNotNull(claim.getDecidedAt());
        verify(claimRepository, never()).save(any());
    }

    // ---- illegal transitions (422), state must stay unchanged ----
    @ParameterizedTest
    @EnumSource(value = ClaimStatus.class, names = {"UNDER_REVIEW", "APPROVED", "REJECTED"})
    void reviewClaim_fromIllegalStatus_throwsAndLeavesClaimUnchanged(ClaimStatus from) {
        Claim claim = claimInStatus(from);
        when(claimRepository.findById(1L)).thenReturn(Optional.of(claim));

        assertThrows(BusinessRuleException.class, () -> claimService.reviewClaim(1L));

        assertEquals(from, claim.getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = ClaimStatus.class, names = {"SUBMITTED", "APPROVED", "REJECTED"})
    void approveClaim_fromIllegalStatus_throwsAndLeavesClaimUnchanged(ClaimStatus from) {
        Claim claim = claimInStatus(from);
        when(claimRepository.findById(1L)).thenReturn(Optional.of(claim));

        assertThrows(BusinessRuleException.class, () -> claimService.approveClaim(1L));

        assertEquals(from, claim.getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = ClaimStatus.class, names = {"SUBMITTED", "APPROVED", "REJECTED"})
    void rejectClaim_fromIllegalStatus_throwsAndLeavesClaimUnchanged(ClaimStatus from) {
        Claim claim = claimInStatus(from);
        String reasonBefore = claim.getRejectionReason();
        when(claimRepository.findById(1L)).thenReturn(Optional.of(claim));

        assertThrows(BusinessRuleException.class,
                () -> claimService.rejectClaim(1L, new RejectClaimRequest("new reason")));

        assertEquals(from, claim.getStatus());
        assertEquals(reasonBefore, claim.getRejectionReason());
    }

    @Test
    void submitClaim_whenPolicyExpiredAndIncidentWithinCover_savesClaim() {
        LocalDate today = LocalDate.now(LAGOS);
        LocalDate incident = today.minusDays(30);
        Policy policy = policyWithStatus(PolicyStatus.EXPIRED, today.minusDays(60), today.minusDays(10));
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));
        when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));

        claimService.submitClaim(1L,
                new CreateClaimRequest(new BigDecimal("1000.00"), "During cover", incident));

        ArgumentCaptor<Claim> captor = ArgumentCaptor.forClass(Claim.class);
        verify(claimRepository).save(captor.capture());
        assertEquals(ClaimStatus.SUBMITTED, captor.getValue().getStatus());
        assertEquals(incident, captor.getValue().getIncidentDate());
    }

    @Test
    void submitClaim_whenPolicyExpiredAndIncidentAfterExpiry_throwsAndSavesNothing() {
        LocalDate today = LocalDate.now(LAGOS);
        Policy policy = policyWithStatus(PolicyStatus.EXPIRED, today.minusDays(60), today.minusDays(10));
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));
        CreateClaimRequest request =
                new CreateClaimRequest(new BigDecimal("1000.00"), "After cover", today.minusDays(5));

        assertThrows(BusinessRuleException.class, () -> claimService.submitClaim(1L, request));

        verify(claimRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = PolicyStatus.class, names = {"PENDING", "CANCELLED"})
    void submitClaim_whenPolicyCannotReceiveClaims_throwsAndSavesNothing(PolicyStatus status) {
        LocalDate today = LocalDate.now(LAGOS);
        Policy policy = policyWithStatus(status, today.minusDays(30), today.plusDays(30));
        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));
        CreateClaimRequest request =
                new CreateClaimRequest(new BigDecimal("1000.00"), "Test", today.minusDays(5));

        assertThrows(BusinessRuleException.class, () -> claimService.submitClaim(1L, request));

        verify(claimRepository, never()).save(any());
    }
}