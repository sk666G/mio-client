"""Fail-closed classifier for transient Gradle configuration download failures."""
import pathlib
import re
import sys


def retryable(log: str) -> bool:
    # Once any task has started, a retry could conceal an intermittent test,
    # compilation, or client failure. Never retry a whole build in that case.
    if re.search(r"(?m)^\s*> Task\b", log):
        return False
    if re.search(
        r"(?i)tests? failed|compilation failed|assertionerror|"
        r"minecraft has crashed|crash report saved|mixin\w*error|"
        r"invalidmixinexception|injectionerror|stack overflow|stackoverflowerror",
        log,
    ):
        return False
    if log.count("FAILURE: Build failed with an exception.") != 1:
        return False
    if log.count("* What went wrong:") != 1:
        return False
    failure = log.split("* What went wrong:", 1)
    cause = failure[1].split("* Try:", 1)[0]
    if not re.search(r"(?i)Could not resolve all (?:artifacts|files) for configuration", cause):
        return False
    # Require explicit HTTP status on a dependency GET/HEAD. Generic timeouts,
    # numeric strings, and "could not GET" without a status are not evidence.
    requests = re.findall(r"(?im)^.*Could not (?:GET|HEAD) ['\"]https?://.*$", cause)
    if not requests:
        return False
    if re.search(r"(?i)could not find\b|no matching variant|checksum|verification failed|"
                 r"dependency verification|unsupported class file|could not compile", cause):
        return False
    # The status must describe the response, not appear inside a quoted URL
    # or in unrelated diagnostic text following the request.
    return all(
        re.fullmatch(
            r"""\s*(?:>\s*)?Could not (?:GET|HEAD) (?P<quote>['"])https?://[^'"\r\n]+(?P=quote)\.\s+Received status code (?:429|500|502|503|504) from server:[^\r\n]*\s*""",
            line,
            flags=re.IGNORECASE,
        )
        for line in requests
    )


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(2)
    try:
        log = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8", errors="replace")
    except OSError as exc:
        print(exc, file=sys.stderr)
        sys.exit(2)
    sys.exit(0 if retryable(log) else 1)
