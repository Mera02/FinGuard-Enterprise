
# TASK-055 — Test Catalogue Coverage Reconciliation

Project: FinGuard Enterprise
Date: 2026-11-03
Baseline: TC-001 through TC-098

## Automated Regression

- JUnit: 253 executed, 253 passed
- Failures: 0
- Errors: 0
- Skipped: 0
- Frontend build: PASS
- Frontend lint: PASS

Source: TASK-055_TEST_INDEX.txt
Supporting results: TASK-055_AUTOMATED_RESULTS.md

## Coverage Classification

- AUTO: Matching passing automated test identified
- PARTIAL: Additional assertions or execution required
- BLOCKED: End-to-end capability unavailable
- SUPERSEDED: Original expectation replaced by approved P00 decision

AUTO is an evidence candidate, not unconditional
acceptance of every original TC assertion.

## Authentication and Access — TC-001 to TC-013

| TC | Coverage | Evidence / Gap |
|---|---|---|
| TC-001 | PARTIAL | IdentityAccessServiceTest#correctPasswordMatches; verify HTTP login and session |
| TC-002 | PARTIAL | IdentityAccessServiceTest#incorrectPasswordFails; verify HTTP failures |
| TC-003 | PARTIAL | AuthControllerSecurityTest#logoutMustSucceedEvenWhenAuditFails; verify terminated session |
| TC-004 | PARTIAL | Unauthenticated logout HTTP scenario |
| TC-005 | PARTIAL | Protected frontend navigation |
| TC-006 | PARTIAL | Frontend role restrictions |
| TC-007 | PARTIAL | MonitoringApiSecurityIntegrationTest#anonymousUserCannotReadMonitoring; other protected APIs |
| TC-008 | PARTIAL | AuthControllerSecurityTest#sessionPersistenceFailureMustInvalidateSession; expired session |
| TC-009 | AUTO | MonitoringApiSecurityIntegrationTest#analystCanReadAllMonitoringEndpoints |
| TC-010 | AUTO | MonitoringApiSecurityIntegrationTest#administratorCannotAccessMonitoring |
| TC-011 | AUTO | InvestigationReadIntegrationTest#forgedSessionRoleIsRejected |
| TC-012 | AUTO | UserAdministrationOperationsTest#administratorCreatesActiveAccountWithHashedPassword |
| TC-013 | AUTO | UserAdministrationOperationsTest#analystCannotCreateOrListUsers |

## Dataset and Transactions — TC-014 to TC-031

| TC | Coverage | Evidence / Gap |
|---|---|---|
| TC-014 | PARTIAL | SyntheticDatasetServiceTest#generatedRecordsPassTransactionValidation; verify population and retrieval |
| TC-015 | AUTO | SyntheticDatasetServiceTest#sameSeedProducesIdenticalDataset |
| TC-016 | AUTO | SyntheticDatasetServiceTest#invalidRecordIsRejectedWithoutPersistence |
| TC-017 | PARTIAL | TransactionManagementServiceTest#validTransactionIsAccepted; HTTP create/retrieve |
| TC-018 | PARTIAL | Transaction creation HTTP role authorization |
| TC-019 | AUTO | TransactionManagementServiceTest#nullCurrencyIsRejectedWithoutPersistence |
| TC-020 | AUTO | TransactionManagementServiceTest#validTransactionIsAccepted |
| TC-021 | AUTO | TransactionManagementServiceTest#missingAmountIsRejected |
| TC-022 | AUTO | TransactionManagementServiceTest#maximumRepresentableAmountIsAccepted |
| TC-023 | AUTO | TransactionValidationPolicyTest#nonSyntheticAccountIsRejected |
| TC-024 | AUTO | TransactionControllerTest#transactionListIsReturned |
| TC-025 | PARTIAL | Empty list and database retrieval failure |
| TC-026 | AUTO | TransactionControllerTest#existingTransactionDetailsAreReturned |
| TC-027 | PARTIAL | TransactionControllerTest#missingTransactionReturns404; restricted detail authorization |
| TC-028 | PARTIAL | TransactionSearchServiceTest#accountSearchIsAccepted; integrated HTTP search |
| TC-029 | AUTO | TransactionSearchServiceTest#emptySearchResultIsSupported; invalid-search tests |
| TC-030 | PARTIAL | TransactionSearchServiceTest#validAmountRangeIsAccepted; read-only filtering verification |
| TC-031 | AUTO | TransactionSearchServiceTest#reversedAmountRangeIsRejected |

## Fraud Evaluation and Risk Scoring — TC-032 to TC-052

| TC | Coverage | Evidence / Gap |
|---|---|---|
| TC-032 | BLOCKED | Eligible candidate processing tested; automatic completed evaluation workflow not activated |
| TC-033 | AUTO | FraudEvaluationServiceTest#euroTransactionIsIneligible |
| TC-034 | AUTO | FraudEvaluationServiceTest#processingFailureIsNotReportedAsSuccess |
| TC-035 | AUTO | HighAmountBamRuleTest#aboveThresholdTriggers |
| TC-036 | AUTO | HighAmountBamRuleTest#identicalInputsProduceIdenticalResults; belowThresholdDoesNotTrigger |
| TC-037 | AUTO | HighAmountBamRuleTest#exactlyAtThresholdTriggers; SourceVelocity60mIntegrationTest#exactSixtyMinuteBoundaryIsExcluded |
| TC-038 | AUTO | FraudRuleSetServiceTest#allThreeRulesCanTrigger; RiskScoringServiceTest#explanationIncludesTriggeredContributors |
| TC-039 | AUTO | FraudRuleSetServiceTest#noRulesCanTrigger |
| TC-040 | AUTO | FraudEvaluationDuplicateIntegrationTest#competingEvaluationsProduceOneCompletedResult |
| TC-041 | SUPERSEDED | P00 disallows reevaluation; FraudEvaluationDuplicateIntegrationTest#repeatedEvaluationIsRejected |
| TC-042 | AUTO | FraudEvaluationAtomicityIntegrationTest#failureAfterDatabaseInsertsRollsBackEverything |
| TC-043 | AUTO | RiskScoringServiceTest#onlyHighAmountProducesFiftyMedium |
| TC-044 | AUTO | RiskScoringServiceTest#identicalInputsProduceIdenticalAssessment |
| TC-045 | AUTO | RiskScoringServiceTest#scoreAboveOneHundredIsRejected |
| TC-046 | AUTO | RiskScoringServiceTest#explanationIncludesTriggeredContributors |
| TC-047 | AUTO | RiskScoringServiceTest#noTriggerExplanationIsTruthful |
| TC-048 | AUTO | RiskScoringServiceTest#mediumClassificationBoundariesAreCorrect |
| TC-049 | AUTO | RiskScoringServiceTest#highClassificationBoundariesAreCorrect |
| TC-050 | AUTO | RiskScoringServiceTest#unknownRuleIsRejected |
| TC-051 | AUTO | FraudEvaluationPersistenceIntegrationTest#completedEvaluationAndThreeRulesArePersisted |
| TC-052 | AUTO | FraudEvaluationAtomicityIntegrationTest#failureAfterDatabaseInsertsRollsBackEverything |

## Fraud Alert Management — TC-053 to TC-066

| TC | Coverage | Evidence / Gap |
|---|---|---|
| TC-053 | AUTO | AlertUniquenessIntegrationTest#distinctEvaluationsReceiveDistinctAlerts |
| TC-054 | AUTO | AlertUniquenessIntegrationTest#nonqualifyingEvaluationCreatesNoAlert |
| TC-055 | AUTO | FraudAlertReadIntegrationTest#listIncludesStoredAlert |
| TC-056 | AUTO | AlertUniquenessIntegrationTest#concurrentProcessingCreatesExactlyOneAlert |
| TC-057 | AUTO | AlertUniquenessIntegrationTest#distinctEvaluationsReceiveDistinctAlerts |
| TC-058 | AUTO | AlertDecisionServiceTest#exactlyEightyIsCritical |
| TC-059 | AUTO | AlertDecisionServiceTest#invalidScoresAreRejected |
| TC-060 | AUTO | FraudAlertReadIntegrationTest#listIncludesStoredAlert |
| TC-061 | PARTIAL | Empty, failed and unauthorized alert-list retrieval |
| TC-062 | AUTO | FraudAlertManagementIntegrationTest#filterByStatusAndSeverity |
| TC-063 | AUTO | FraudAlertReadIntegrationTest#detailsIncludeTransactionAndThreeRules |
| TC-064 | PARTIAL | FraudAlertManagementIntegrationTest#nonexistentAlertIsRejected; unauthorized details |
| TC-065 | AUTO | FraudAlertManagementIntegrationTest#analystCanMoveNewToInReview |
| TC-066 | AUTO | FraudAlertManagementIntegrationTest#administratorCannotChangeAlertStatus |

## Investigation Management — TC-067 to TC-082

| TC | Coverage | Evidence / Gap |
|---|---|---|
| TC-067 | PARTIAL | InvestigationReadIntegrationTest#analystCanListStoredInvestigations; explicit empty list |
| TC-068 | AUTO | InvestigationReadIntegrationTest#administratorCannotListInvestigations |
| TC-069 | AUTO | InvestigationCreationIntegrationTest#analystCreatesOpenInvestigationWithHistoryAndAudit |
| TC-070 | AUTO | InvestigationCreationIntegrationTest#newAlertCannotBeInvestigated |
| TC-071 | AUTO | InvestigationCreationIntegrationTest#duplicateCreationIsRejected |
| TC-072 | AUTO | InvestigationCreationIntegrationTest#supervisorAndAdministratorCannotCreate |
| TC-073 | AUTO | InvestigationReadIntegrationTest#detailsIncludeAlertTransactionAndRiskRules |
| TC-074 | AUTO | InvestigationReadIntegrationTest#administratorCannotReadInvestigationDetails |
| TC-075 | AUTO | InvestigationNoteIntegrationTest#analystCanStoreAndRetrieveNote |
| TC-076 | AUTO | InvestigationNoteIntegrationTest#blankAndNullNotesAreRejected |
| TC-077 | AUTO | InvestigationNoteIntegrationTest#supervisorCannotCreateNote |
| TC-078 | AUTO | InvestigationStatusIntegrationTest#supervisorCanCloseInProgressInvestigation |
| TC-079 | AUTO | InvestigationStatusIntegrationTest#cannotSkipDirectlyFromOpenToClosed |
| TC-080 | AUTO | InvestigationDecisionHistoryIntegrationTest#supervisorSeesOpeningAndTransitionsWithAudit |
| TC-081 | AUTO | InvestigationDecisionHistoryIntegrationTest#rejectedTransitionCreatesNoSuccessRecords |
| TC-082 | AUTO | InvestigationDecisionHistoryIntegrationTest#fraudAnalystCannotReadDecisionHistory |

## Monitoring — TC-083 to TC-089

| TC | Coverage | Evidence / Gap |
|---|---|---|
| TC-083 | AUTO | MonitoringSummaryIntegrationTest#summaryMatchesIndependentDatabaseCounts |
| TC-084 | PARTIAL | MonitoringAnalyticsServiceTest#emptyDatasetProducesZeroCounts; actual empty DB/UI |
| TC-085 | AUTO | MonitoringApiSecurityIntegrationTest#administratorCannotAccessMonitoring |
| TC-086 | PARTIAL | MonitoringInsightsIntegrationTest#riskAndSeverityDistributionsMatchStoredRecords; empty risk distribution |
| TC-087 | PARTIAL | MonitoringInsightsIntegrationTest#riskAndSeverityDistributionsMatchStoredRecords; empty severity distribution |
| TC-088 | AUTO | MonitoringInsightsIntegrationTest#recentSuspiciousExcludesLowRiskAndOldRecords |
| TC-089 | AUTO | MonitoringInsightsIntegrationTest#dailyTrendsIncludeSevenDaysAndCorrectCounts |

## Audit Logging — TC-090 to TC-098

| TC | Coverage | Evidence / Gap |
|---|---|---|
| TC-090 | PARTIAL | AuthControllerSecurityTest#auditFailureMustPreventLogin; successful/failed authentication audit events |
| TC-091 | PARTIAL | Authentication audit secret-protection assertions not identified |
| TC-092 | AUTO | AuditAuthorizationIntegrationTest#deniedAdminAccessCreatesDeniedAuditNotSuccess |
| TC-093 | PARTIAL | Alert status change audit assertions need confirmation |
| TC-094 | AUTO | InvestigationDecisionHistoryIntegrationTest#supervisorSeesOpeningAndTransitionsWithAudit |
| TC-095 | AUTO | UserAdministrationOperationsTest#duplicateLoginIsRejectedWithoutSecondAudit |
| TC-096 | AUTO | AuditHistoryIntegrationTest#administratorCanReadAuditWithoutChangingRecords |
| TC-097 | AUTO | AuditHistoryIntegrationTest#analystAndSupervisorCannotReadAudit |
| TC-098 | AUTO | AuditHistoryIntegrationTest#emptyHistoryReturnsEmptyList; databaseErrorResponseDoesNotLeakSecrets |

## Reconciliation Totals

| Coverage | Count |
|---|---:|
| AUTO | 72 |
| PARTIAL | 24 |
| BLOCKED | 1 |
| SUPERSEDED | 1 |
| Total | 98 |

## Outstanding Release-Readiness Items

1. Confirm complete authentication and session lifecycle.
2. Verify browser-based navigation and role restrictions.
3. Verify API paths not exercised end-to-end.
4. Complete or explicitly resolve the automatic fraud
   evaluation workflow according to approved P00 rules.
5. Verify empty and failure states with real API responses.
6. Confirm authentication and alert-change audit evidence.
7. Review the source assertions behind AUTO mappings.

## TASK-055 Status

AUTOMATED REGRESSION: PASS

TEST CATALOGUE RECONCILIATION: IN PROGRESS

OVERALL TASK-055: PENDING

No production release is approved by this report.
