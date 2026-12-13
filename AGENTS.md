# MMediatar — Agent Ground Truth

## Stack & Layout
- **Role:** Linux desktop video editor built with Java 11, Maven (`pom.xml`), and JavaFX.
- **Layout:** `src/` (JavaFX UI & media core), `scripts/` (`build-binary.sh`, `install-desktop-launcher.sh`, `lint-docs.py`), `docs/` (`mkdocs.yml`).

## System Boundaries
- **Standalone Desktop App:** No external backend services or Docker containers; all media processing runs locally.
- **Threading:** Keep all media/I/O operations off the JavaFX Application Thread (`Platform.runLater` for UI updates only).

## Verification Commands (Run Before Finishing)
- **Build & Test:** `mvn -B test`
- **Package:** `mvn -B package` (or `./scripts/build-binary.sh` for native binary)
- **Docs:** `python3 scripts/lint-docs.py` and `mkdocs build --strict`

## Repo-Specific Constraints
- Target JDK 11 (`pom.xml`); do not introduce Java 17+ syntax without updating `pom.xml`.
- Never commit `target/`, `dist/`, or machine-local paths.
