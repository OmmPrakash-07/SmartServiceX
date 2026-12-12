# Repository Development Rules

## Branch and GitHub workflow

- Continue development on the current feature or security-hardening branch. Do not force-push or merge into `main` without explicit approval.
- After each completed and verified task or phase, inspect `git status` and `git diff`, run relevant checks, update `TASKS.md`, stage only intended files, create a descriptive commit, push the current branch, verify the remote commit, and review available CI results.
- Do not push unverified changes. If the environment blocks a check or push, document the exact blocker and continue independent work.
- Never commit `.env` files, credentials, tokens, passwords, generated build output, or unrelated workspace files.

## Safety and implementation

- Preserve existing architecture, UI design, user data, and working functionality. Do not rebuild the project or replace its technology stack.
- Never use production credentials or production databases for local tests. Use disposable development resources only.
- Ask before destructive database operations or production deployment. Do not deploy to production without approval.
- Do not claim a feature works unless it has been tested; distinguish static review from runtime verification.
- Prefer additive, data-preserving migrations. Keep rollback procedures documented and validate migrations against disposable PostgreSQL first.
- Update `TASKS.md`, `PROJECT_AUDIT.md`, `README.md`, and `test-cases/TEST_CASES.md` as applicable. Record phase-level outcomes and blockers in a phase report.
