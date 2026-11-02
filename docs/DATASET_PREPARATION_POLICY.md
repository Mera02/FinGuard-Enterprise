
# FinGuard Enterprise — Synthetic Dataset Preparation Policy

## Status
Implementation baseline for TASK-025.

## Purpose
Prepare deterministic synthetic financial transaction records
for testing, demonstrations, and future fraud evaluation.

No real banking data is permitted.

## Generation Inputs
- seed: deterministic Java long value
- count: number of transactions
- startTimestamp: required UTC-compatible Instant

## Development Configuration
- Minimum batch size: 1
- Maximum batch size: 100
- Supported currencies: BAM, EUR, USD
- Generated amounts: 0.01 to 5000.00
- Precision: two decimal places
- Timestamp interval: 60 seconds
- Accounts: synthetic identifiers beginning with SYNTH-

These values describe the current development generator,
not permanent business limits.

## Reproducibility
Identical seed, count, and startTimestamp values produce
identical transaction input records in the same implementation.

Different seeds produce different synthetic record values.

## Validation
Every generated or supplied record is validated using
TransactionManagementService.validate().

An invalid record rejects the dataset preparation operation.
Invalid records must never be silently accepted.

## Persistence
TASK-025 performs no database writes.

TASK-026 will introduce Administrator-controlled
dataset population.

## Deferred Decisions
- Repeated population and duplicate prevention
- Final batch size policy
- Large-batch persistence behavior
- Idempotency and concurrent population handling

These decisions must be resolved before completing TASK-026.

## Test Coverage
- TC-015: Dataset reproducibility
- TC-016: Invalid dataset record handling
