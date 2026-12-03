package com.joshua.insureflow.policy;

import com.joshua.insureflow.PageResponse;
import com.joshua.insureflow.exception.ErrorResponse;
import com.joshua.insureflow.policy.dto.PolicyRequest;
import com.joshua.insureflow.policy.dto.PolicyResponse;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Policies", description = "Create policies and manage their lifecycle")
public class PolicyController {

    private static final Sort NEWEST_FIRST =
            Sort.by(Sort.Direction.DESC, "createdAt")
                    .and(Sort.by(Sort.Direction.DESC, "id"));

    private final PolicyService policyService;

    public PolicyController(PolicyService policyService) {
        this.policyService = policyService;
    }

    @PostMapping("/api/policies")
    @Operation(summary = "Create a policy (starts PENDING)")
    @ApiResponse(responseCode = "201", description = "Policy created with a generated policy number")
    @ApiResponse(responseCode = "400", description = "Invalid input (dates or premium)",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Customer not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422", description = "Customer already has an overlapping PENDING or ACTIVE policy of this type",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<PolicyResponse> createPolicy(@Valid @RequestBody PolicyRequest request) {
        PolicyResponse created = policyService.createPolicy(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Location", "/api/policies/" + created.id())
                .body(created);
    }

    @GetMapping("/api/policies")
    @Operation(summary = "List all policies, newest first (paged)")
    @ApiResponse(responseCode = "400", description = "Invalid page or size",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<PageResponse<PolicyResponse>> getAllPolicies(
            @Parameter(description = "Zero-based page index")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size, 1 to 100")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(
                policyService.getAllPolicies(PageRequest.of(page, size, NEWEST_FIRST)));
    }

    @GetMapping("/api/policies/{id}")
    @Operation(summary = "Get one policy")
    @ApiResponse(responseCode = "404", description = "Policy not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<PolicyResponse> getPolicy(@PathVariable Long id) {
        return ResponseEntity.ok(policyService.getPolicyById(id));
    }

    @GetMapping("/api/customers/{id}/policies")
    @Operation(summary = "List a customer's policies, newest first (paged)")
    @ApiResponse(responseCode = "400", description = "Invalid page or size",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Customer not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<PageResponse<PolicyResponse>> getByCustomer(
            @PathVariable Long id,
            @Parameter(description = "Zero-based page index")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size, 1 to 100")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(
                policyService.getPoliciesByCustomer(id, PageRequest.of(page, size, NEWEST_FIRST)));
    }

    @PostMapping("/api/policies/{id}/activate")
    @Operation(summary = "Activate a policy (PENDING to ACTIVE)")
    @ApiResponse(responseCode = "404", description = "Policy not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422", description = "Transition not allowed from the current status",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<PolicyResponse> activatePolicy(@PathVariable Long id) {
        return ResponseEntity.ok(policyService.activatePolicy(id));
    }

    @PostMapping("/api/policies/{id}/cancel")
    @Operation(summary = "Cancel a policy (PENDING or ACTIVE to CANCELLED)")
    @ApiResponse(responseCode = "404", description = "Policy not found",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "422", description = "Transition not allowed from the current status",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<PolicyResponse> cancelPolicy(@PathVariable Long id) {
        return ResponseEntity.ok(policyService.cancelPolicy(id));
    }
}