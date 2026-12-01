# Security Policy

## Supported Versions

Security updates are provided for the latest release line:

| Version | Supported |
|---|---|
| `1.0.x` | Yes |
| `< 1.0.0` (Beta) | No |

## Reporting a Vulnerability

**Please do not report security vulnerabilities through public GitHub issues.**

If you discover a security issue (such as command injection in FFmpeg invocation, cryptographic weaknesses in `.mediatar` project serialization, path traversal, or dependency vulnerabilities):

1. Open a private report using [GitHub Security Advisories](https://github.com/Niccher/M-Mediatar/security/advisories/new).
2. Include:
   - Affected MMediatar version / commit hash
   - Clear reproduction steps or proof-of-concept
   - Impact assessment and any suggested mitigation

### What to Expect
- **Acknowledgment:** Within 5 business days of your report.
- **Triage & Fix:** We will investigate, validate the impact, and prepare a patch on a private branch.
- **Disclosure:** Once a fix is released, we will credit reporters (if desired) and document the fix in [CHANGELOG.md](CHANGELOG.md).

For architectural security controls and threat modeling details, see [docs/engineering/security.md](docs/engineering/security.md) and [docs/architecture/threat-model.md](docs/architecture/threat-model.md).
