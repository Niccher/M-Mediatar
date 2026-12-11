# Engineering: Quality Gates & Pre-Merge Verification

MMediatar is maintained as a clean, standard Git repository with **no `.github/` workflow or Dependabot configuration files**. Instead of hosted CI runners, all quality gates are run locally before pushing to `dev` or opening a Merge/Pull Request into `master`.

## Pre-Merge Verification Pipeline

```mermaid
flowchart TD
    Dev[Local Changes on dev / feature branch] --> Gate1[Gate 1: Compile & Unit Tests\nmvn -B clean test]
    Gate1 --> Gate2[Gate 2: Documentation Linter\npython3 scripts/lint-docs.py .]
    Gate2 --> Gate3[Gate 3: Shell Script Syntax\nbash -n scripts/*.sh]
    Gate3 --> Gate4[Gate 4: Packaging Smoke Test\n./scripts/build-binary.sh --portable]
    Gate4 --> Ready([Ready to Push to dev & Open MR to master])
```

---

## Mandatory Local Checks

Run these commands from the repository root before committing or opening a Merge Request:

### 1. Build & Unit Tests
```bash
mvn -B clean test
```
Compiles all Java 11 sources against `module-info.java` and executes the JUnit 5 test suite (`ExportPipelineTest`, `ProjectSerializerTest`, `TimelineAndStorageTest`).

### 2. Documentation Quality Linter
```bash
python3 scripts/lint-docs.py .
```
Validates:
- `README.md` stays concise ($\le 150$ lines) with zero leaked code-editing instructions.
- All internal relative Markdown links resolve cleanly.
- Every `mermaid` diagram block is syntactically closed.
- Zero accidental API keys, private keys, or hardcoded secrets exist in documentation.

### 3. Shell Script Validation
```bash
bash -n scripts/build-binary.sh
bash -n scripts/install-desktop-launcher.sh
```

### 4. Native Packaging Verification (When Changing Build or Runtime Code)
```bash
./scripts/build-binary.sh --portable
```
Produces a self-contained `.run` executable under `dist/` with embedded `build.properties` metadata and `SHA256SUMS`.

For developer contribution guidelines and the `dev` → `master` branch workflow, see [contributing.md](contributing.md).
