# ADR-0007: agpl-3-0-licensing

Status: Accepted (2026-12-06)

## Context
The PRD commits to an open-source edition where essential functionality stays free, and the project wants improvements to the core to remain available to the community, including for hosted deployments.

## Decision
License Pagewise under AGPL-3.0. A dependency-license audit is required before v1.0 (PW-050), and third-party notices are tracked from the start (PW-003).

## Alternatives considered
MIT/Apache-2.0: more permissive, but allows closed-source hosted forks. GPL-3.0: strong copyleft but does not cover network use, which matters for a sync service.

## Consequences
AGPL covers network use of modified versions. Some potential contributors and companies avoid AGPL; that trade-off is accepted to protect the open-source commitment.
