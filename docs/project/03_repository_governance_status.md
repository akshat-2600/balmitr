# Repository governance status - Week 1

## Confirmed from the local repository

| Requirement | Evidence | Status |
|---|---|---|
| Monorepo structure | Root contains `android/`, `backend/`, `ml/`, and `docs/` | Present |
| PR template | `.github/pull_request_template.md` | Present |
| Code ownership | `.github/CODEOWNERS` assigns Android, backend, ML, and docs paths | Present; placeholder usernames need replacement |
| ML CI workflow | `.github/workflows/ml-tests.yaml` | Present; ML-focused only |
| Feature-branch convention | Existing `feature/ml-*`, `feature/fe1-*`, and `feature/fe2-*` branches | Present |
| Remote | `origin` points to the BalMitr GitHub repository | Present |

## Remote GitHub settings requiring owner confirmation

The following settings cannot be determined or changed safely from this local checkout. A
repository administrator should configure and record them before implementation work expands:

- Protect `main` and `develop`: require pull requests, block direct pushes, and require at least
  one cross-role review.
- Require successful relevant CI checks before merge and prevent force pushes/deletions.
- Create and document labels: `api-contract`, `android`, `backend`, `ml`, `documentation`,
  `security`, `bug`, and the agreed priority labels.
- Replace placeholder CODEOWNERS handles with actual GitHub usernames.
- Configure repository secrets/environments only when deployment begins; never place credentials
  in versioned files.

## Workflow requirements

- Work starts on a feature-specific branch and is proposed to `develop` through a PR.
- Use Conventional Commit messages and squash merge after review/CI.
- API contract changes are documented through an OpenAPI PR labelled `api-contract` and announced
  to both Android owners before merge.
- Keep user/child data, keystores, local configuration, real research data, and generated build
  artifacts out of Git.
- Cut `release/v1.0` from `develop` in Week 15; only release fixes enter it. Merge to `main` via
  an approved PR and tag the release in Week 16.

## Follow-up note

The current ML workflow's pull-request path refers to `ml-tests.yml`, while the file is named
`ml-tests.yaml`. This should be corrected in a separately reviewed CI-maintenance task, rather
than bundled with Week 1 governance documentation.
