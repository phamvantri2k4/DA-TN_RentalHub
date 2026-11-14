# Spec review - FEAT-ai-chat-history-controls - attempt 3

Verdict: CHANGES_REQUESTED
Checks performed:
- Read `GEMINI.md`, the complete current specification, and spec reviews 1 and 2.
- Verified the corrected scroll boundary in AC-1, all-history DELETE contract and user isolation in AC-4, and the cross-instance ordering requirements in AC-6 and the API contract.
- Checked the existing `UserRepository.findByIdForUpdate`, transactional `AiRoomSearchService.search`, history repositories, authenticated controller routes, and current test dependencies/configuration.
- Checked whether the prescribed concurrency tests have an available reproducible MySQL/InnoDB test setup; the project has a MySQL 8 production dependency/configuration but no Testcontainers dependency or test datasource/profile/resources.

Findings:
- [major] spec.md:64 - The three required cross-instance tests depend on real shared MySQL/InnoDB row-lock behavior, but the test plan does not define how tests provision or connect to that database. The current Maven test setup has no MySQL test container/dependency, test datasource/profile, or test resources; relying on a developer's local database would make the acceptance tests and `mvn -q verify` environment-dependent and not reproducibly runnable. - fix: specify a reproducible test database strategy (for example, a MySQL 8.0.16+ Testcontainers fixture and required test dependency, or an explicitly configured external MySQL test profile with documented required environment and CI provisioning) and require the concurrency tests to run under the project verification gate.

Open questions for the human:
- None; the missing test provisioning contract can be specified without a product decision.
