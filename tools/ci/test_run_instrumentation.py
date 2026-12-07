"""Unit tests for tools/ci/run_instrumentation.py."""

from __future__ import annotations

import os
from pathlib import Path
import stat
import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET

sys.path.insert(0, str(Path(__file__).resolve().parent))
import run_instrumentation as ri


class FakeClock:
    def __init__(self, step: float = 0.5) -> None:
        self._now = 0.0
        self._step = step

    def __call__(self) -> float:
        self._now += self._step
        return self._now


class InstrumentationParserTest(unittest.TestCase):
    def test_passing_multi_class_run_writes_xml_compatible_with_summary(self) -> None:
        lines = [
            "INSTRUMENTATION_STATUS: numtests=3\r\n",
            "INSTRUMENTATION_STATUS: stream=\ncom.example.AlphaTest:\r\n",
            "INSTRUMENTATION_STATUS: id=AndroidJUnitRunner\r\n",
            "INSTRUMENTATION_STATUS: test=first\r\n",
            "INSTRUMENTATION_STATUS: class=com.example.AlphaTest\r\n",
            "INSTRUMENTATION_STATUS: current=1\r\n",
            "INSTRUMENTATION_STATUS_CODE: 1\r\n",
            "INSTRUMENTATION_STATUS: numtests=3\r\n",
            "INSTRUMENTATION_STATUS: stream=.\r\n",
            "INSTRUMENTATION_STATUS: id=AndroidJUnitRunner\r\n",
            "INSTRUMENTATION_STATUS: test=first\r\n",
            "INSTRUMENTATION_STATUS: class=com.example.AlphaTest\r\n",
            "INSTRUMENTATION_STATUS: current=1\r\n",
            "INSTRUMENTATION_STATUS_CODE: 0\r\n",
            "INSTRUMENTATION_STATUS: numtests=3\r\n",
            "INSTRUMENTATION_STATUS: test=second\r\n",
            "INSTRUMENTATION_STATUS: class=com.example.AlphaTest\r\n",
            "INSTRUMENTATION_STATUS: current=2\r\n",
            "INSTRUMENTATION_STATUS_CODE: 1\r\n",
            "INSTRUMENTATION_STATUS: numtests=3\r\n",
            "INSTRUMENTATION_STATUS: test=second\r\n",
            "INSTRUMENTATION_STATUS: class=com.example.AlphaTest\r\n",
            "INSTRUMENTATION_STATUS: current=2\r\n",
            "INSTRUMENTATION_STATUS_CODE: -4\r\n",
            "INSTRUMENTATION_STATUS: numtests=3\r\n",
            "INSTRUMENTATION_STATUS: test=third\r\n",
            "INSTRUMENTATION_STATUS: class=com.example.BetaTest\r\n",
            "INSTRUMENTATION_STATUS: current=3\r\n",
            "INSTRUMENTATION_STATUS_CODE: 1\r\n",
            "INSTRUMENTATION_STATUS: numtests=3\r\n",
            "INSTRUMENTATION_STATUS: test=third\r\n",
            "INSTRUMENTATION_STATUS: class=com.example.BetaTest\r\n",
            "INSTRUMENTATION_STATUS: current=3\r\n",
            "INSTRUMENTATION_STATUS_CODE: 0\r\n",
            "INSTRUMENTATION_RESULT: stream=\nTime: 1.5\nOK (2 tests)\r\n",
            "INSTRUMENTATION_CODE: -1\r\n",
        ]
        result = ri.parse_instrumentation_lines(lines, clock=FakeClock(0.5))
        self.assertTrue(result.ok, result.failure_reasons())
        self.assertEqual(result.passed, 2)
        self.assertEqual(result.skipped, 1)
        self.assertEqual(result.failed, 0)
        self.assertEqual(result.errors, 0)

        with tempfile.TemporaryDirectory() as tmp:
            xml_path = Path(tmp) / "TEST-instrumentation.xml"
            ri.write_junit_xml(result, xml_path)
            root = ET.parse(xml_path).getroot()
            suites = {s.attrib["name"]: s for s in root.iter("testsuite")}
            self.assertEqual(set(suites), {"com.example.AlphaTest", "com.example.BetaTest"})
            self.assertEqual(suites["com.example.AlphaTest"].attrib["tests"], "2")
            self.assertEqual(suites["com.example.AlphaTest"].attrib["skipped"], "1")
            summary = subprocess.run(
                [sys.executable, str(Path(__file__).with_name("instrumentation_summary.py")), str(xml_path)],
                capture_output=True,
                text=True,
                check=True,
            )
            self.assertIn("3 tests in 2 classes", summary.stdout)
            self.assertIn("AlphaTest", summary.stdout)

    def test_multiline_failure_stack_and_control_chars_fail_and_serialize(self) -> None:
        lines = [
            "INSTRUMENTATION_STATUS: numtests=1\n",
            "INSTRUMENTATION_STATUS: class=com.example.FailTest\n",
            "INSTRUMENTATION_STATUS: test=broken\n",
            "INSTRUMENTATION_STATUS_CODE: 1\n",
            "INSTRUMENTATION_STATUS: numtests=1\n",
            "INSTRUMENTATION_STATUS: class=com.example.FailTest\n",
            "INSTRUMENTATION_STATUS: test=broken\n",
            "INSTRUMENTATION_STATUS: stack=java.lang.AssertionError: bad\x00value\n",
            "\tat com.example.FailTest.broken(FailTest.kt:42)\n",
            "INSTRUMENTATION_STATUS_CODE: -2\n",
            "INSTRUMENTATION_CODE: -1\n",
        ]
        result = ri.parse_instrumentation_lines(lines, clock=FakeClock(1.0))
        self.assertFalse(result.ok)
        self.assertEqual(result.failed, 1)
        self.assertIn("FailTest.kt:42", result.cases[0].message)

        with tempfile.TemporaryDirectory() as tmp:
            xml_path = Path(tmp) / "TEST-instrumentation.xml"
            ri.write_junit_xml(result, xml_path)
            root = ET.parse(xml_path).getroot()
            failure = root.find(".//failure")
            self.assertIsNotNone(failure)
            assert failure is not None
            self.assertIn("badvalue", failure.attrib["message"])
            self.assertIn("FailTest.kt:42", failure.text or "")

    def test_process_crash_mid_test_is_rejected(self) -> None:
        lines = [
            "INSTRUMENTATION_STATUS: numtests=2\n",
            "INSTRUMENTATION_STATUS: class=com.example.CrashTest\n",
            "INSTRUMENTATION_STATUS: test=boom\n",
            "INSTRUMENTATION_STATUS_CODE: 1\n",
            "INSTRUMENTATION_RESULT: shortMsg=Process crashed.\n",
            "INSTRUMENTATION_CODE: 0\n",
        ]
        result = ri.parse_instrumentation_lines(lines, clock=FakeClock(1.0))
        self.assertFalse(result.ok)
        joined = "\n".join(result.failure_reasons())
        self.assertIn("CrashTest#boom", joined)
        self.assertIn("Process crashed.", joined)
        self.assertIn("got 0", joined)

    def test_truncated_run_below_numtests_is_rejected(self) -> None:
        lines = [
            "INSTRUMENTATION_STATUS: numtests=5\n",
            "INSTRUMENTATION_STATUS: class=com.example.A\n",
            "INSTRUMENTATION_STATUS: test=one\n",
            "INSTRUMENTATION_STATUS_CODE: 1\n",
            "INSTRUMENTATION_STATUS: numtests=5\n",
            "INSTRUMENTATION_STATUS: class=com.example.A\n",
            "INSTRUMENTATION_STATUS: test=one\n",
            "INSTRUMENTATION_STATUS_CODE: 0\n",
            "INSTRUMENTATION_CODE: -1\n",
        ]
        result = ri.parse_instrumentation_lines(lines, clock=FakeClock(1.0))
        self.assertFalse(result.ok)
        self.assertIn("1 of 5", "\n".join(result.failure_reasons()))

    def test_zero_tests_or_all_skipped_is_rejected(self) -> None:
        empty = ri.parse_instrumentation_lines(["INSTRUMENTATION_CODE: -1\n"])
        self.assertFalse(empty.ok)

        all_ignored = ri.parse_instrumentation_lines([
            "INSTRUMENTATION_STATUS: numtests=1\n",
            "INSTRUMENTATION_STATUS: class=com.example.Skipped\n",
            "INSTRUMENTATION_STATUS: test=only\n",
            "INSTRUMENTATION_STATUS_CODE: 1\n",
            "INSTRUMENTATION_STATUS: numtests=1\n",
            "INSTRUMENTATION_STATUS: class=com.example.Skipped\n",
            "INSTRUMENTATION_STATUS: test=only\n",
            "INSTRUMENTATION_STATUS_CODE: -3\n",
            "INSTRUMENTATION_CODE: -1\n",
        ])
        self.assertFalse(all_ignored.ok)
        self.assertIn("No tests passed", "\n".join(all_ignored.failure_reasons()))

    def test_class_level_failure_with_null_method_name_fails_cleanly(self) -> None:
        lines = [
            "INSTRUMENTATION_STATUS: numtests=1\n",
            "INSTRUMENTATION_STATUS: class=com.example.BrokenSuite\n",
            "INSTRUMENTATION_STATUS: test=null\n",
            "INSTRUMENTATION_STATUS_CODE: 1\n",
            "INSTRUMENTATION_STATUS: numtests=1\n",
            "INSTRUMENTATION_STATUS: class=com.example.BrokenSuite\n",
            "INSTRUMENTATION_STATUS: test=null\n",
            "INSTRUMENTATION_STATUS: stack=java.lang.IllegalStateException: BeforeClass failed\n",
            "INSTRUMENTATION_STATUS_CODE: -2\n",
            "INSTRUMENTATION_CODE: -1\n",
        ]
        result = ri.parse_instrumentation_lines(lines, clock=FakeClock(0.2))
        self.assertFalse(result.ok)
        self.assertEqual(result.failed, 1)
        self.assertEqual(result.cases[0].classname, "com.example.BrokenSuite")
        self.assertEqual(result.cases[0].name, "null")


class InstrumentationCliTest(unittest.TestCase):
    def _write_fake_adb(self, directory: Path, script_body: str) -> Path:
        adb = directory / "adb"
        adb.write_text("#!/bin/sh\n" + script_body, encoding="utf-8")
        adb.chmod(adb.stat().st_mode | stat.S_IXUSR)
        return adb

    def test_cli_installs_apks_passes_args_and_succeeds(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            app_apk = root / "app-debug.apk"
            test_apk = root / "app-debug-androidTest.apk"
            app_apk.write_bytes(b"apk-bytes")
            test_apk.write_bytes(b"test-apk-bytes")
            out_dir = root / "out"
            out_dir.mkdir()
            (out_dir / "TEST-stale.xml").write_text("<testsuite tests='1'/>", encoding="utf-8")
            args_log = root / "adb.args"

            adb = self._write_fake_adb(
                root,
                f"""
printf '%s\\n' "$*" >> {str(args_log)!r}
if [ "$1" = "install" ]; then
  echo "Performing Streamed Install"
  echo "Success"
  exit 0
fi
cat <<'EOF'
INSTRUMENTATION_STATUS: numtests=1
INSTRUMENTATION_STATUS: class=wallcrawl.elopenmike.com.app.SmokeTest
INSTRUMENTATION_STATUS: test=launches
INSTRUMENTATION_STATUS_CODE: 1
INSTRUMENTATION_STATUS: numtests=1
INSTRUMENTATION_STATUS: class=wallcrawl.elopenmike.com.app.SmokeTest
INSTRUMENTATION_STATUS: test=launches
INSTRUMENTATION_STATUS_CODE: 0
INSTRUMENTATION_CODE: -1
EOF
""",
            )
            rc = ri.main([
                "--adb", str(adb),
                "--app-apk", str(app_apk),
                "--test-apk", str(test_apk),
                "--runner", "wallcrawl.elopenmike.com.test/androidx.test.runner.AndroidJUnitRunner",
                "--output-dir", str(out_dir),
                "--arg", "package=wallcrawl.elopenmike.com.app",
            ])
            self.assertEqual(rc, 0)
            self.assertFalse((out_dir / "TEST-stale.xml").exists())
            self.assertTrue((out_dir / "TEST-instrumentation.xml").is_file())
            self.assertTrue((out_dir / "instrumentation.log").is_file())
            recorded = args_log.read_text(encoding="utf-8")
            self.assertIn("install -r -t", recorded)
            self.assertIn("-e package wallcrawl.elopenmike.com.app", recorded)

    def test_cli_fails_when_adb_install_prints_failure_with_exit_zero(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            app_apk = root / "app-debug.apk"
            test_apk = root / "app-debug-androidTest.apk"
            app_apk.write_bytes(b"apk")
            test_apk.write_bytes(b"test")
            adb = self._write_fake_adb(
                root,
                'echo "Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE]"\nexit 0\n',
            )
            rc = ri.main([
                "--adb", str(adb),
                "--app-apk", str(app_apk),
                "--test-apk", str(test_apk),
                "--runner", "wallcrawl.elopenmike.com.test/androidx.test.runner.AndroidJUnitRunner",
                "--output-dir", str(root / "out"),
            ])
            self.assertEqual(rc, 1)

    def test_cli_fails_when_adb_shell_exits_nonzero_even_with_code_minus_one(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            app_apk = root / "app-debug.apk"
            test_apk = root / "app-debug-androidTest.apk"
            app_apk.write_bytes(b"apk")
            test_apk.write_bytes(b"test")
            adb = self._write_fake_adb(
                root,
                """
if [ "$1" = "install" ]; then
  echo "Success"
  exit 0
fi
cat <<'EOF'
INSTRUMENTATION_STATUS: numtests=1
INSTRUMENTATION_STATUS: class=com.example.SmokeTest
INSTRUMENTATION_STATUS: test=ok
INSTRUMENTATION_STATUS_CODE: 1
INSTRUMENTATION_STATUS: numtests=1
INSTRUMENTATION_STATUS: class=com.example.SmokeTest
INSTRUMENTATION_STATUS: test=ok
INSTRUMENTATION_STATUS_CODE: 0
INSTRUMENTATION_CODE: -1
EOF
exit 1
""",
            )
            rc = ri.main([
                "--adb", str(adb),
                "--app-apk", str(app_apk),
                "--test-apk", str(test_apk),
                "--runner", "wallcrawl.elopenmike.com.test/androidx.test.runner.AndroidJUnitRunner",
                "--output-dir", str(root / "out"),
            ])
            self.assertEqual(rc, 1)


if __name__ == "__main__":
    unittest.main()
