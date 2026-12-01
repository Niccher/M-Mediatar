#!/usr/bin/env python3
"""
project-docs Quality Linter (lint-docs.py)

Validates project documentation against the project-docs v3.1 specification:
1. README.md length constraint (<= 150 lines)
2. Leakage of code-editing instructions into user README
3. Internal relative Markdown link resolution (zero broken links)
4. Mermaid syntax block sanity
5. Secret and credential leakage prevention across README.md and docs/
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

MAX_README_LINES = 150

SKIP_DIRS = frozenset({
    ".git",
    "vendor",
    "node_modules",
    "venv",
    ".venv",
    ".agents",
    "target",
    "site",
})

CODE_EDITING_KEYWORDS = [
    r"php\s+spark\s+make:",
    r"bin/rails\s+generate",
    r"alembic\s+revision",
    r"class\s+\w+Controller\s+extends",
    r"class\s+\w+\(BaseModel\):",
    r"interface\s+\w+Dao",
    r"@Entity\s+data\s+class",
]

SECRET_PATTERNS = [
    (r'"type":\s*"service_account"', "GCP Service Account JSON"),
    (r"-----BEGIN\s+(RSA\s+)?PRIVATE\s+KEY-----", "RSA/Private Key"),
    (r"AIza[0-9A-Za-z-_]{35}", "Google API Key"),
    (r"(?i)password\s*=\s*['\"][^'\"]{8,}['\"]", "Hardcoded Password"),
    (r"eyJ[A-Za-z0-9-_=]+\.[A-Za-z0-9-_=]+\.?[A-Za-z0-9-_.+/=]*", "JWT Token"),
]

FENCED_CODE_BLOCK_RE = re.compile(r"```.*?```", re.DOTALL)
MARKDOWN_LINK_RE = re.compile(r"\[([^\]]+)\]\(([^)]+)\)")


def iter_markdown_files(repo_root: Path) -> list[Path]:
    """Return all Markdown files under repo_root, skipping build/vendor directories."""
    result: list[Path] = []
    for md_file in sorted(repo_root.glob("**/*.md")):
        if any(part in SKIP_DIRS for part in md_file.parts):
            continue
        result.append(md_file)
    return result


def lint_readme(repo_root: Path) -> tuple[list[str], list[str]]:
    """Validate README.md line budget and ensure code-editing instructions do not leak."""
    readme_path = repo_root / "README.md"
    errors: list[str] = []
    warnings: list[str] = []

    if not readme_path.exists():
        return ["README.md not found in repository root."], []

    try:
        content = readme_path.read_text(encoding="utf-8")
    except (OSError, UnicodeDecodeError) as exc:
        return [f"README.md: Failed to read file ({exc})."], []

    lines = content.splitlines()

    # Rule 1: Length check
    if len(lines) > MAX_README_LINES:
        warnings.append(
            f"README.md has {len(lines)} lines (recommendation: <= {MAX_README_LINES} lines). "
            f"Move architecture and engineering deep-dives into docs/."
        )

    # Rule 2: Leaked code editing instructions
    for idx, line in enumerate(lines, 1):
        for pattern in CODE_EDITING_KEYWORDS:
            if re.search(pattern, line):
                errors.append(
                    f"Line {idx}: Code-editing instruction leaked into user README: '{line.strip()}'. "
                    f"Move this into docs/services/ or docs/engineering/."
                )

    return errors, warnings


def lint_secrets(repo_root: Path) -> list[str]:
    """Scan README.md and all docs/**/*.md files for accidental secret/credential leakage."""
    errors: list[str] = []
    for md_file in iter_markdown_files(repo_root):
        try:
            lines = md_file.read_text(encoding="utf-8").splitlines()
        except (OSError, UnicodeDecodeError) as exc:
            errors.append(f"{md_file.relative_to(repo_root)}: Failed to read file ({exc}).")
            continue

        rel_path = md_file.relative_to(repo_root)
        for idx, line in enumerate(lines, 1):
            for pattern, desc in SECRET_PATTERNS:
                if re.search(pattern, line):
                    errors.append(
                        f"{rel_path}:{idx}: Potential secret detected ({desc}): {line.strip()[:60]}..."
                    )

    return errors


def lint_markdown_links(repo_root: Path) -> list[str]:
    """Verify all relative Markdown links resolve to existing files, ignoring fenced code blocks."""
    errors: list[str] = []

    for md_file in iter_markdown_files(repo_root):
        try:
            content = md_file.read_text(encoding="utf-8")
        except (OSError, UnicodeDecodeError) as exc:
            errors.append(f"{md_file.relative_to(repo_root)}: Failed to read file ({exc}).")
            continue

        stripped_content = FENCED_CODE_BLOCK_RE.sub("", content)

        for match in MARKDOWN_LINK_RE.finditer(stripped_content):
            link = match.group(2).strip()
            if link.startswith(("http://", "https://", "mailto:", "#")):
                continue

            target_file_str = link.split("#")[0].split("?")[0]
            if not target_file_str:
                continue

            target_path = (md_file.parent / target_file_str).resolve()
            if not target_path.exists():
                errors.append(
                    f"{md_file.relative_to(repo_root)}: Broken link '{link}' "
                    f"(target '{target_path.name}' does not exist)"
                )

    return errors


def lint_mermaid_blocks(repo_root: Path) -> list[str]:
    """Check that every ```mermaid fenced block is properly closed."""
    errors: list[str] = []

    for md_file in iter_markdown_files(repo_root):
        try:
            content = md_file.read_text(encoding="utf-8")
        except (OSError, UnicodeDecodeError) as exc:
            errors.append(f"{md_file.relative_to(repo_root)}: Failed to read file ({exc}).")
            continue

        mermaid_blocks = re.findall(r"```mermaid\s*\n(.*?)\n```", content, re.DOTALL)
        open_count = len(re.findall(r"```mermaid", content))
        if open_count != len(mermaid_blocks):
            errors.append(f"{md_file.relative_to(repo_root)}: Unclosed ```mermaid block detected.")

    return errors


def main() -> None:
    root = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
    print(f"Linting documentation in: {root}")

    readme_errors, readme_warnings = lint_readme(root)
    secret_errors = lint_secrets(root)
    link_errors = lint_markdown_links(root)
    mermaid_errors = lint_mermaid_blocks(root)

    all_errors = readme_errors + secret_errors + link_errors + mermaid_errors

    print("\n--- Linting Results ---")
    if readme_warnings:
        print("\n[WARNINGS]")
        for warning in readme_warnings:
            print(f"  - {warning}")

    if all_errors:
        print("\n[ERRORS]")
        for err in all_errors:
            print(f"  ✗ {err}")
        print(f"\nFailed with {len(all_errors)} error(s).")
        sys.exit(1)

    print("\n✓ Documentation passed all project-docs quality checks!")
    sys.exit(0)


if __name__ == "__main__":
    main()
