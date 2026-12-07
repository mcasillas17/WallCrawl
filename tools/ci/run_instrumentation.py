#!/usr/bin/env python3
"""Install prebuilt debug APKs and run AndroidJUnitRunner directly via adb."""

from __future__ import annotations

import argparse
from collections import defaultdict
from dataclasses import dataclass
import re
import shlex
import subprocess
import sys
import time
from pathlib import Path
from typing import Callable, Iterable
import xml.etree.ElementTree as ET


# Status codes from androidx.test.internal.runner.listener.InstrumentationResultPrinter.
STATUS_START = 1
STATUS_OK = 0
STATUS_ERROR = -1
STATUS_FAILURE = -2
STATUS_IGNORED = -3
STATUS_ASSUMPTION_FAILURE = -4

# Activity.RESULT_OK returned by AndroidJUnitRunner on normal completion.
INSTRUMENTATION_CODE_OK = -1

INVALID_XML_CHARS = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")


def sanitize_xml(value: str) -> str:
    return INVALID_XML_CHARS.sub("", value)


@dataclass
class TestCaseResult:
    classname: str
    name: str
    status: str  # "passed" | "failed" | "error" | "skipped"
    duration: float
    message: str = ""


@dataclass
class InstrumentationRunResult:
    cases: list[TestCaseResult]
    instrumentation_code: int | None
    expected_numtests: int | None
    result_bundle: dict[str, str]
    protocol_errors: list[str]
    unfinished_test: tuple[str, str] | None

    @property
    def passed(self) -> int:
        return sum(1 for c in self.cases if c.status == "passed")

    @property
    def failed(self) -> int:
        return sum(1 for c in self.cases if c.status == "failed")

    @property
    def errors(self) -> int:
        return sum(1 for c in self.cases if c.status == "error")

    @property
    def skipped(self) -> int:
        return sum(1 for c in self.cases if c.status == "skipped")

    def failure_reasons(self) -> list[str]:
        reasons: list[str] = []
        if self.protocol_errors:
            reasons.extend(self.protocol_errors)
        if self.unfinished_test is not None:
            cls, method = self.unfinished_test
            reasons.append(f"Process terminated while running {cls}#{method}")
        for key in ("shortMsg", "longMsg"):
            if self.result_bundle.get(key):
                reasons.append(f"Instrumentation {key}: {self.result_bundle[key]}")
        if self.instrumentation_code != INSTRUMENTATION_CODE_OK:
            reasons.append(
                f"Expected INSTRUMENTATION_CODE {INSTRUMENTATION_CODE_OK}, got {self.instrumentation_code!r}"
            )
        if not self.cases:
            reasons.append("No instrumentation tests were recorded")
        elif self.passed == 0:
            reasons.append(f"No tests passed ({self.skipped} skipped, {self.failed} failed, {self.errors} errors)")
        if self.expected_numtests is not None and len(self.cases) < self.expected_numtests:
            reasons.append(
                f"Incomplete run: recorded {len(self.cases)} of {self.expected_numtests} scheduled tests"
            )
        if self.failed or self.errors:
            reasons.append(f"{self.failed} failed, {self.errors} errored")
        return reasons

    @property
    def ok(self) -> bool:
        return not self.failure_reasons()


class InstrumentationStreamParser:
    """Incrementally parses `am instrument -w -r` lines and tracks per-test durations."""

    def __init__(
        self,
        clock: Callable[[], float] = time.monotonic,
        on_event: Callable[[TestCaseResult], None] | None = None,
    ) -> None:
        self._clock = clock
        self._on_event = on_event
        self._status: dict[str, str] = {}
        self._result: dict[str, str] = {}
        self._active_bundle: dict[str, str] | None = None
        self._active_key: str | None = None
        self._current_test: tuple[str, str] | None = None
        self._current_start: float | None = None
        self._cases: list[TestCaseResult] = []
        self._instrumentation_code: int | None = None
        self._expected_numtests: int | None = None
        self._protocol_errors: list[str] = []

    def feed_line(self, raw_line: str) -> None:
        line = raw_line.rstrip("\r\n")

        if line.startswith("INSTRUMENTATION_STATUS: "):
            self._assign_kv(self._status, line[len("INSTRUMENTATION_STATUS: "):])
            return

        if line.startswith("INSTRUMENTATION_STATUS_CODE: "):
            raw_code = line[len("INSTRUMENTATION_STATUS_CODE: "):].strip()
            self._active_bundle = None
            self._active_key = None
            try:
                code = int(raw_code)
            except ValueError:
                self._protocol_errors.append(f"Non-integer INSTRUMENTATION_STATUS_CODE: {raw_code!r}")
                self._status = {}
                return
            self._commit_status(code)
            self._status = {}
            return

        if line.startswith("INSTRUMENTATION_RESULT: "):
            self._assign_kv(self._result, line[len("INSTRUMENTATION_RESULT: "):])
            return

        if line.startswith("INSTRUMENTATION_CODE: "):
            raw_code = line[len("INSTRUMENTATION_CODE: "):].strip()
            self._active_bundle = None
            self._active_key = None
            try:
                self._instrumentation_code = int(raw_code)
            except ValueError:
                self._protocol_errors.append(f"Non-integer INSTRUMENTATION_CODE: {raw_code!r}")
            return

        if line.startswith("INSTRUMENTATION_FAILED:"):
            self._active_bundle = None
            self._active_key = None
            self._protocol_errors.append(line.strip())
            return

        if self._active_bundle is not None and self._active_key is not None:
            self._active_bundle[self._active_key] += "\n" + line

    def _assign_kv(self, bundle: dict[str, str], payload: str) -> None:
        key, sep, value = payload.partition("=")
        if not sep:
            self._protocol_errors.append(f"Malformed instrumentation key/value line: {payload!r}")
            self._active_bundle = None
            self._active_key = None
            return
        bundle[key] = value
        self._active_bundle = bundle
        self._active_key = key

    def _commit_status(self, code: int) -> None:
        if "numtests" in self._status:
            try:
                total = int(self._status["numtests"].strip())
            except ValueError:
                total = -1
            if total >= 0:
                self._expected_numtests = max(self._expected_numtests or 0, total)

        classname = (self._status.get("class") or "").strip()
        method = (self._status.get("test") or "").strip()
        if not classname and self._current_test is not None:
            classname = self._current_test[0]
        if not method and self._current_test is not None:
            method = self._current_test[1]
        classname = classname or "UnknownClass"
        method = method or "<class-level>"

        now = self._clock()

        if code == STATUS_START:
            if self._current_test is not None:
                prev_cls, prev_method = self._current_test
                self._protocol_errors.append(
                    f"Test {prev_cls}#{prev_method} did not finish before {classname}#{method} started"
                )
            self._current_test = (classname, method)
            self._current_start = now
            return

        duration = 0.0
        if self._current_start is not None:
            duration = max(0.0, now - self._current_start)
        self._current_test = None
        self._current_start = None

        detail = (self._status.get("stack") or self._status.get("stream") or "").strip()
        if code == STATUS_OK:
            result = TestCaseResult(classname=classname, name=method, status="passed", duration=duration)
        elif code == STATUS_FAILURE:
            result = TestCaseResult(
                classname=classname, name=method, status="failed", duration=duration, message=detail
            )
        elif code == STATUS_ERROR:
            result = TestCaseResult(
                classname=classname, name=method, status="error", duration=duration, message=detail
            )
        elif code in (STATUS_IGNORED, STATUS_ASSUMPTION_FAILURE):
            result = TestCaseResult(
                classname=classname, name=method, status="skipped", duration=duration, message=detail
            )
        else:
            self._protocol_errors.append(
                f"Unexpected INSTRUMENTATION_STATUS_CODE {code} for {classname}#{method}"
            )
            result = TestCaseResult(
                classname=classname,
                name=method,
                status="error",
                duration=duration,
                message=detail or f"Unexpected status code {code}",
            )

        self._cases.append(result)
        if self._on_event is not None:
            self._on_event(result)

    def finish(self) -> InstrumentationRunResult:
        return InstrumentationRunResult(
            cases=list(self._cases),
            instrumentation_code=self._instrumentation_code,
            expected_numtests=self._expected_numtests,
            result_bundle=dict(self._result),
            protocol_errors=list(self._protocol_errors),
            unfinished_test=self._current_test,
        )


def parse_instrumentation_lines(
    lines: Iterable[str],
    clock: Callable[[], float] = time.monotonic,
    on_event: Callable[[TestCaseResult], None] | None = None,
) -> InstrumentationRunResult:
    parser = InstrumentationStreamParser(clock=clock, on_event=on_event)
    for line in lines:
        parser.feed_line(line)
    return parser.finish()


def write_junit_xml(result: InstrumentationRunResult, output_path: Path) -> None:
    grouped: dict[str, list[TestCaseResult]] = defaultdict(list)
    for case in result.cases:
        grouped[case.classname].append(case)

    root = ET.Element("testsuites")
    for classname, cases in grouped.items():
        suite_time = sum(c.duration for c in cases)
        suite = ET.SubElement(
            root,
            "testsuite",
            {
                "name": sanitize_xml(classname),
                "tests": str(len(cases)),
                "failures": str(sum(1 for c in cases if c.status == "failed")),
                "errors": str(sum(1 for c in cases if c.status == "error")),
                "skipped": str(sum(1 for c in cases if c.status == "skipped")),
                "time": f"{suite_time:.3f}",
            },
        )
        for case in cases:
            elem = ET.SubElement(
                suite,
                "testcase",
                {
                    "classname": sanitize_xml(case.classname),
                    "name": sanitize_xml(case.name),
                    "time": f"{case.duration:.3f}",
                },
            )
            if case.status == "failed":
                failure = ET.SubElement(elem, "failure", {"message": sanitize_xml(_first_line(case.message))})
                failure.text = sanitize_xml(case.message)
            elif case.status == "error":
                error = ET.SubElement(elem, "error", {"message": sanitize_xml(_first_line(case.message))})
                error.text = sanitize_xml(case.message)
            elif case.status == "skipped":
                attrs = {"message": sanitize_xml(_first_line(case.message))} if case.message else {}
                ET.SubElement(elem, "skipped", attrs)

    output_path.parent.mkdir(parents=True, exist_ok=True)
    tree = ET.ElementTree(root)
    ET.indent(tree, space="  ")
    tree.write(output_path, encoding="utf-8", xml_declaration=True)


def _first_line(text: str) -> str:
    for line in text.splitlines():
        stripped = line.strip()
        if stripped:
            return stripped
    return ""


def install_apk(adb: str, apk_path: Path) -> None:
    if not apk_path.is_file() or apk_path.stat().st_size == 0:
        raise RuntimeError(f"Expected non-empty APK at {apk_path}")
    print(f"Installing {apk_path}...", flush=True)
    proc = subprocess.run(
        [adb, "install", "-r", "-t", str(apk_path)],
        capture_output=True,
        text=True,
        check=False,
    )
    combined = "\n".join(part for part in (proc.stdout, proc.stderr) if part)
    lines = [line.strip() for line in combined.splitlines() if line.strip()]
    has_success = any(line == "Success" for line in lines)
    has_failure = any(line.startswith("Failure") for line in lines)
    if proc.returncode != 0 or not has_success or has_failure:
        raise RuntimeError(
            f"adb install failed for {apk_path} (exit {proc.returncode}): {combined.strip() or 'no output'}"
        )


def build_instrument_command(adb: str, runner: str, extra_args: list[tuple[str, str]]) -> list[str]:
    remote_tokens = ["am", "instrument", "-w", "-r"]
    for key, value in extra_args:
        remote_tokens.extend(["-e", key, value])
    remote_tokens.append(runner)
    # `adb shell` joins arguments with spaces for device /system/bin/sh, so quote each token.
    return [adb, "shell", " ".join(shlex.quote(token) for token in remote_tokens)]


def parse_extra_args(raw_args: list[str]) -> list[tuple[str, str]]:
    parsed: list[tuple[str, str]] = []
    for raw in raw_args:
        key, sep, value = raw.partition("=")
        if not sep or not key.strip():
            raise ValueError(f"Expected --arg in key=value form, got: {raw!r}")
        parsed.append((key.strip(), value))
    return parsed


def run_instrumentation(
    adb: str,
    app_apk: Path,
    test_apk: Path,
    runner: str,
    output_dir: Path,
    extra_args: list[tuple[str, str]],
) -> int:
    install_apk(adb, app_apk)
    install_apk(adb, test_apk)

    output_dir.mkdir(parents=True, exist_ok=True)
    for stale in output_dir.glob("TEST-*.xml"):
        stale.unlink()

    cmd = build_instrument_command(adb, runner, extra_args)
    print(f"Running instrumentation: {' '.join(cmd)}", flush=True)

    log_path = output_dir / "instrumentation.log"
    completed = 0

    def on_event(case: TestCaseResult) -> None:
        nonlocal completed
        completed += 1
        if case.status in ("failed", "error"):
            print(f"FAIL {case.classname}#{case.name} ({case.duration:.2f}s)", flush=True)
            if case.message:
                print(case.message, flush=True)
        elif completed % 50 == 0:
            print(f"... {completed} tests finished", flush=True)

    parser = InstrumentationStreamParser(on_event=on_event)
    with log_path.open("w", encoding="utf-8") as log_file, subprocess.Popen(
        cmd,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        encoding="utf-8",
        errors="replace",
        bufsize=1,
    ) as proc:
        assert proc.stdout is not None
        for line in proc.stdout:
            log_file.write(line)
            parser.feed_line(line)
        return_code = proc.wait()

    result = parser.finish()
    xml_path = output_dir / "TEST-instrumentation.xml"
    write_junit_xml(result, xml_path)

    print(
        f"Instrumentation finished: {len(result.cases)} tests "
        f"({result.passed} passed, {result.failed} failed, {result.errors} errors, {result.skipped} skipped)",
        flush=True,
    )

    reasons = result.failure_reasons()
    if return_code != 0:
        reasons.insert(0, f"adb shell am instrument exited with status {return_code}")
    if reasons:
        for reason in reasons:
            print(f"ERROR: {reason}", file=sys.stderr)
        return 1
    return 0


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--app-apk", type=Path, required=True)
    ap.add_argument("--test-apk", type=Path, required=True)
    ap.add_argument("--runner", required=True)
    ap.add_argument("--output-dir", type=Path, required=True)
    ap.add_argument("--arg", action="append", default=[], help="Extra instrumentation -e key=value pair")
    ap.add_argument("--adb", default="adb")
    args = ap.parse_args(argv)

    try:
        extra_args = parse_extra_args(args.arg)
        return run_instrumentation(
            adb=args.adb,
            app_apk=args.app_apk,
            test_apk=args.test_apk,
            runner=args.runner,
            output_dir=args.output_dir,
            extra_args=extra_args,
        )
    except (RuntimeError, ValueError, OSError) as err:
        print(f"ERROR: {err}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
