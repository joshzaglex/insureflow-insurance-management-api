package com.joshua.insureflow.claim;

import com.joshua.insureflow.PageResponse;
import com.joshua.insureflow.claim.dto.ClaimResponse;
import com.joshua.insureflow.claim.dto.CreateClaimRequest;
import com.joshua.insureflow.claim.dto.RejectClaimRequest;
import com.joshua.insureflow.exception.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api")
@Tag(name = "Claims", description = "Submit claims and move them through review, approval or rejection")
public class ClaimController {

    private final ClaimService claimService;

    public ClaimController(ClaimService claimService) {
        this.claimService = claimService;
    }

    @PostMapping("/policies/{policyId}/claims")
    @Operation(summary = "Submit a claim (starts SUBMITTED)")
    @ApiResponse(responseCode = "201", description = "Claim created. The Location header points to it.")
    @ApiResponse(responseCode = "400", description = "Invalid input (amount, description or date)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Policy not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422", description = "Policy not ACTIVE, or incident date outside the policy period or in the future",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ClaimResponse> submitClaim(@PathVariable Long policyId,
                                                     @Valid @RequestBody CreateClaimRequest request) {
        ClaimResponse claimResponse = claimService.submitClaim(policyId, request);
        URI location = ServletUriComponentsBuilder
                .fromCurrentContextPath().path("/api/claims/{id}")
                .buildAndExpand(claimResponse.id())
                .toUri();
        return ResponseEntity.created(location).body(claimResponse);
    }

    @GetMapping("/claims/{id}")
    @Operation(summary = "Get one claim")
    @ApiResponse(responseCode = "404", description = "Claim not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ClaimResponse> getClaim(@PathVariable Long id) {
        return ResponseEntity.ok(claimService.getClaimById(id));
    }

    @GetMapping("/policies/{id}/claims")
    @Operation(summary = "List a policy's claims, newest first (paged)")
    @ApiResponse(responseCode = "400", description = "Invalid page or size",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Policy not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<PageResponse<ClaimResponse>> listByPolicy(
            @PathVariable Long id,
            @Parameter(description = "Zero-based page index")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size, 1 to 100")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Sort sort = Sort.by(Sort.Direction.DESC, "submittedAt")
                .and(Sort.by(Sort.Direction.DESC, "id"));
        return ResponseEntity.ok(
                claimService.getClaimsByPolicy(id, PageRequest.of(page, size, sort)));
    }

    @PostMapping("/claims/{id}/review")
    @Operation(summary = "Start review (SUBMITTED to UNDER_REVIEW)")
    @ApiResponse(responseCode = "404", description = "Claim not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422", description = "Transition not allowed from the current status",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ClaimResponse> reviewClaim(@PathVariable Long id) {
        return ResponseEntity.ok(claimService.reviewClaim(id));
    }

    @PostMapping("/claims/{id}/approve")
    @Operation(summary = "Approve a claim (UNDER_REVIEW to APPROVED)")
    @ApiResponse(responseCode = "404", description = "Claim not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422", description = "Transition not allowed from the current status",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ClaimResponse> approveClaim(@PathVariable Long id) {
        return ResponseEntity.ok(claimService.approveClaim(id));
    }

    @PostMapping("/claims/{id}/reject")
    @Operation(summary = "Reject a claim with a reason (UNDER_REVIEW to REJECTED)")
    @ApiResponse(responseCode = "400", description = "Reason missing or blank",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Claim not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422", description = "Transition not allowed from the current status",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ClaimResponse> rejectClaim(@PathVariable Long id,
                                                     @Valid @RequestBody RejectClaimRequest request) {
        return ResponseEntity.ok(claimService.rejectClaim(id, request));
    }
}