import importlib.util
import pathlib
import unittest

PATH = pathlib.Path(__file__).resolve().parents[1] / ".github/scripts/retryable_gradle_failure.py"
SPEC = importlib.util.spec_from_file_location("retryable_gradle_failure", PATH)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)

PREFIX = """FAILURE: Build failed with an exception.

* What went wrong:
> Could not resolve all artifacts for configuration 'classpath'.
"""
REQUEST = "   > Could not GET 'https://repo.maven.apache.org/maven2/example.pom'. Received status code 429 from server: Too Many Requests\n"


class GradleRetryTest(unittest.TestCase):
    def test_observed_maven_rate_limit(self):
        self.assertTrue(MODULE.retryable(PREFIX + REQUEST + "\n* Try:\n"))
        for code in (500, 502, 503, 504):
            self.assertTrue(MODULE.retryable(PREFIX + REQUEST.replace("429", str(code))))

    def test_no_retry_after_task_execution(self):
        for task in ("test FAILED", "compileJava FAILED", "runClientGameTest", "clean"):
            self.assertFalse(MODULE.retryable("> Task :" + task + "\n" + PREFIX + REQUEST))

    def test_no_retry_on_nontransient_http(self):
        for code in (401, 403, 404):
            self.assertFalse(MODULE.retryable(PREFIX + REQUEST.replace("429", str(code))))
            self.assertFalse(MODULE.retryable(PREFIX + REQUEST + REQUEST.replace("429", str(code))))

    def test_no_retry_on_unrelated_errors(self):
        for message in ("Tests failed", "AssertionError", "Minecraft has crashed",
                        "Could not find example:missing:1", "Dependency verification failed",
                        "No matching variant", "Compilation failed"):
            self.assertFalse(MODULE.retryable(PREFIX + REQUEST + message))
        self.assertFalse(MODULE.retryable("client log: 429 Too Many Requests"))
        self.assertFalse(MODULE.retryable(PREFIX + "Could not GET 'https://example.com/a'. Read timed out"))
        self.assertFalse(MODULE.retryable(PREFIX + "HTTP 429"))
        self.assertFalse(MODULE.retryable(REQUEST))
        self.assertFalse(MODULE.retryable(PREFIX + REQUEST + PREFIX + REQUEST))

    def test_status_must_be_an_actual_dependency_response(self):
        for line in (
            "   > Could not GET 'https://example.com/Received status code 503'. Read timed out",
            "   > Could not GET 'https://example.com/a'. Read timed out (previous request Received status code 503)",
            "   > Could not GET 'https://example.com/a'. Received status code 5030 from server: unknown",
            "   > Could not GET 'https://example.com/a'. Received status code 503",
        ):
            self.assertFalse(MODULE.retryable(PREFIX + line + "\n"))
        self.assertTrue(MODULE.retryable(PREFIX + REQUEST.replace("GET", "HEAD")))
        self.assertTrue(MODULE.retryable(PREFIX + REQUEST.replace("'", '"')))

    def test_multiple_failure_sections_are_not_retryable(self):
        self.assertFalse(MODULE.retryable(
            PREFIX + REQUEST + "\n* What went wrong:\n> Another configuration error\n"
        ))

    def test_suggestion_does_not_count_as_failure(self):
        self.assertFalse(MODULE.retryable(PREFIX + "\n* Try:\n" + REQUEST))


if __name__ == "__main__":
    unittest.main()
