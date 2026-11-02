
package com.finguard.enterprise.fraudevaluation;

import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationReviewService.EvaluationSummary;

import com.finguard.enterprise.fraudevaluation
    .JdbcFraudEvaluationRepository.StoredFraudEvaluation;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/evaluations")
@PreAuthorize("hasRole('FRAUD_ANALYST')")
public class FraudEvaluationReviewController {

    private final FraudEvaluationReviewService service;

    public FraudEvaluationReviewController(
            FraudEvaluationReviewService service) {
        this.service = service;
    }

    @GetMapping
    public List<EvaluationSummary> list() {
        return service.findRecent();
    }

    @GetMapping("/{evaluationId}")
    public ResponseEntity<StoredFraudEvaluation> details(
            @PathVariable UUID evaluationId) {

        return service.findById(evaluationId)
            .map(ResponseEntity::ok)
            .orElseGet(() ->
                ResponseEntity.notFound().build()
            );
    }
}
