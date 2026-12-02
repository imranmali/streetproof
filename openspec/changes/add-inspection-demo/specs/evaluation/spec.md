## ADDED Requirements

### Requirement: D11 Frozen benchmark and comparators

The evaluator SHALL use a separately labelled held-out set of 20 cases and run a nearest-job street rule, Nemotron, and a second approved model. The model runs SHALL share inputs, prompt, tools and budgets. Labels SHALL be frozen before scoring.

#### Scenario: Fair comparison

- **WHEN** the benchmark starts with a frozen manifest
- **THEN** every runner sees identical case IDs, labels stay outside its inputs and output includes prompt, fixture, model and rate-card versions

### Requirement: D12 Honest scorecard

The evaluator SHALL report correct actions, correctly selected job where applicable, unsupported referrals, justified clarifications, latency and cost per correct decision. Failures SHALL stay in denominators.

#### Scenario: Missing usage or zero correct

- **WHEN** a model omits usage or makes zero correct decisions
- **THEN** the scorecard identifies unavailable cost or undefined cost per correct decision and counts failed cases against correctness
