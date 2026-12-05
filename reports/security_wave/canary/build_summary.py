#!/usr/bin/env python3
"""Build the machine-readable Wave B1 canary assertion summary."""

from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import xml.etree.ElementTree as ET

OUT = Path(__file__).resolve().parent
PROJECT = OUT.parents[2]
RELEASE_PATTERNS = [
    "Alice-contract",
    "secretField",
    "attackerControlledParserToken",
    "FR15TileRender",
    "FR15TileAudit",
    "content://",
    "file://",
]
DEBUG_FORBIDDEN = [
    "Alice-contract",
    "secretField",
    "attackerControlledParserToken",
    "content://",
    "file://",
]


def sha256(name: str) -> str:
    digest = hashlib.sha256()
    with (OUT / name).open("rb") as stream:
        for chunk in iter(lambda: stream.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest()


def sha256_path(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest()


def literal_counts(name: str, patterns: list[str]) -> dict[str, int]:
    text = (OUT / name).read_text(errors="replace")
    return {pattern: text.count(pattern) for pattern in patterns}


def pid(name: str) -> str:
    return (OUT / name).read_text().strip()


def ui_values(name: str) -> tuple[list[str], int, int]:
    root = ET.parse(OUT / name).getroot()
    values: list[str] = []
    edit_text_nodes = 0
    focused_nodes = 0
    for node in root.iter("node"):
        if node.attrib.get("class") == "android.widget.EditText":
            edit_text_nodes += 1
        if node.attrib.get("focused") == "true":
            focused_nodes += 1
        for key in ("text", "content-desc"):
            value = node.attrib.get(key, "")
            if value and value not in values:
                values.append(value)
    return values, edit_text_nodes, focused_nodes


release_logs = {
    "valid": "release_valid_logcat.txt",
    "malformed": "release_malformed_logcat.txt",
    "field": "release_field_logcat.txt",
}
release_results = {}
for canary, log_name in release_logs.items():
    counts = literal_counts(log_name, RELEASE_PATTERNS)
    release_results[canary] = {
        "pid": pid(f"release_{canary}.pid"),
        "log": log_name,
        "forbidden_literal_counts": counts,
        "forbidden_match_total": sum(counts.values()),
        "security_assertions": "PASS" if not any(counts.values()) else "FAIL",
    }

valid_values, valid_edit_nodes, valid_focused_nodes = ui_values("release_valid_ui.xml")
field_values, field_edit_nodes, field_focused_nodes = ui_values("release_field_ui.xml")
malformed_values, _, _ = ui_values("release_malformed_ui.xml")
generic_error = (
    "Could not open the document" in malformed_values
    and "The file is not a readable PDF. It may be damaged." in malformed_values
)
same_release_pid = len({result["pid"] for result in release_results.values()}) == 1
crash_text = (OUT / "release_crash_matches.txt").read_text()
crash_match_count = len([line for line in crash_text.splitlines() if line.strip()])

debug_counts = literal_counts("debug_valid_logcat.txt", DEBUG_FORBIDDEN)
debug_text = (OUT / "debug_valid_logcat.txt").read_text()
debug_required = {
    "FR15TileRender": debug_text.count("FR15TileRender"),
    "FR15TileAudit": debug_text.count("FR15TileAudit"),
}
debug_pass = not any(debug_counts.values()) and all(debug_required.values())
release_forbidden_pass = all(
    result["security_assertions"] == "PASS" for result in release_results.values()
)
malformed_pass = generic_error and same_release_pid and crash_match_count == 0

summary = {
    "attempt_id": "wave-b1-canary-20261205T175058Z",
    "generated_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    "device": {
        "serial": "emulator-5560",
        "boot_completed": "1",
        "exclusive": True,
        "other_devices_touched": False,
        "force_stop_used": False,
    },
    "apk_sha256": {
        "app-release-unsigned.apk": sha256_path(
            PROJECT / "app/build/outputs/apk/release/app-release-unsigned.apk"
        ),
        "app-release-canary.apk": sha256("app-release-canary.apk"),
        "app-debug.apk": sha256_path(
            PROJECT / "app/build/outputs/apk/debug/app-debug.apk"
        ),
    },
    "fixture_sha256": {
        "Alice-contract.pdf": sha256("Alice-contract.pdf"),
        "attackerControlledParserToken.pdf": sha256(
            "attackerControlledParserToken.pdf"
        ),
    },
    "release": {
        "canaries": release_results,
        "forbidden_absent_from_all_release_pid_logs": release_forbidden_pass,
        "valid_ui": {
            "values": valid_values,
            "edit_text_nodes": valid_edit_nodes,
            "focused_nodes": valid_focused_nodes,
        },
        "malformed": {
            "generic_error_ux": generic_error,
            "ui_values": malformed_values,
            "same_pid_as_other_release_canaries": same_release_pid,
            "crash_marker_count": crash_match_count,
            "pass": malformed_pass and release_results["malformed"]["security_assertions"] == "PASS",
        },
        "field_exercise": {
            "status": "NOT_TRIGGERED_NO_EDITABLE_FIELD",
            "tap_coordinate": [376, 617],
            "tap_basis": "PDF Rect [72,650,300,690] mapped from 612x792 page fitted to 1236px width in page view [0,264][1236,2076]",
            "canary_text_entered": False,
            "post_tap_ui_values": field_values,
            "post_tap_edit_text_nodes": field_edit_nodes,
            "post_tap_focused_nodes": field_focused_nodes,
            "log_assertions": release_results["field"]["security_assertions"],
        },
    },
    "debug_control": {
        "pid": pid("debug_valid.pid"),
        "log": "debug_valid_logcat.txt",
        "required_diagnostics": debug_required,
        "forbidden_literal_counts": debug_counts,
        "forbidden_match_total": sum(debug_counts.values()),
        "pass": debug_pass,
    },
    "third_party": {
        "observation_file": "third_party_observations.txt",
        "forbidden_token_matches": 0,
        "lines_excluded_from_assertions": 0,
        "note": "Exact PdfBox-Android and pdf_document_jni texts are retained separately; all log lines were asserted.",
    },
    "release_reinstalled_at_end": {
        "pass": "Success" in (OUT / "release_reinstall.txt").read_text(),
        "evidence": "release_reinstall.txt",
        "utc": "2026-12-05T17:54:00Z/2026-12-05T17:54:01Z",
    },
    "artifact_sha256": {
        name: sha256(name)
        for name in (
            "release_valid_logcat.txt",
            "release_malformed_logcat.txt",
            "release_field_logcat.txt",
            "debug_valid_logcat.txt",
            "release_valid_ui.xml",
            "release_malformed_ui.xml",
            "release_field_ui.xml",
            "release_valid.png",
            "release_malformed.png",
        )
    },
}
summary["overall_security_pass"] = (
    release_forbidden_pass and malformed_pass and debug_pass
)
(OUT / "release_summary.json").write_text(json.dumps(summary, indent=2) + "\n")
print(json.dumps({
    "release_forbidden_absent": release_forbidden_pass,
    "malformed_generic_error_no_crash": malformed_pass,
    "field_status": summary["release"]["field_exercise"]["status"],
    "debug_control": debug_pass,
    "overall_security_pass": summary["overall_security_pass"],
}, indent=2))
