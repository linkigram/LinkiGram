#!/usr/bin/env python3
"""Collect and compare paired measurements from installed LinkiGram APKs."""

import argparse
import hashlib
import json
import math
import re
import shlex
import statistics
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path


PACKAGE = "app.linkigram.messenger"
SCHEMA = 1


def run(argv):
    result = subprocess.run(argv, capture_output=True, text=True, timeout=120)
    if result.returncode:
        # Keep raw output private. adb can include device IDs and install paths in errors.
        raise ValueError(f"{argv[0]} returned exit code {result.returncode}")
    return result.stdout.strip()


def sha256_file(path):
    with open(path, "rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


class Device:
    def __init__(self, adb, serial):
        selected = [adb] + (["-s", serial] if serial else [])
        self.serial = run([*selected, "get-serialno"])
        if not self.serial or self.serial == "unknown":
            raise ValueError("Select one connected physical Android device")
        self.adb = [adb, "-s", self.serial]
        if self.serial.startswith("emulator-") or any(
            self.shell("getprop", prop) == "1" for prop in ("ro.kernel.qemu", "ro.boot.qemu")
        ):
            raise ValueError("Measurements require a physical device")

    def shell(self, *args):
        return run([*self.adb, "shell", shlex.join(str(arg) for arg in args)])

    def verify_apk(self, expected):
        installed = self.shell("pm", "path", PACKAGE).splitlines()
        if len(installed) != 1 or not installed[0].startswith("package:"):
            raise ValueError("One locally available, installed LinkiGram APK is required")
        fields = self.shell("sha256sum", installed[0].removeprefix("package:")).split()
        if not fields or fields[0].lower() != expected:
            raise ValueError("Installed APK does not match the supplied APK SHA-256")

    def environment(self):
        return {
            "device": hashlib.sha256(self.serial.encode()).hexdigest(),
            "android_build": self.shell("getprop", "ro.build.fingerprint"),
            "model": self.shell("getprop", "ro.product.model"),
            "abi": self.shell("getprop", "ro.product.cpu.abi"),
            "size": self.shell("wm", "size"),
            "density": self.shell("wm", "density"),
            **{setting: self.shell("settings", "get", "system", setting)
               for setting in ("peak_refresh_rate", "min_refresh_rate")},
            **{setting: self.shell("settings", "get", "global", setting)
               for setting in ("low_power", "window_animation_scale", "transition_animation_scale",
                               "animator_duration_scale")},
        }

    def thermal_status(self):
        status = re.search(r"^\s*Thermal Status:\s*(\d+)", self.shell("dumpsys", "thermalservice"), re.M)
        return int(status[1]) if status else None


def number(output, key):
    values = re.findall(rf"^\s*{re.escape(key)}:\s*(\d+)\b", output, re.M)
    if len(values) != 1:
        raise ValueError(f"Expected one '{key}' counter")
    return int(values[0])


def startup_time(output):
    if not re.search(r"^Status:\s*ok\s*$", output, re.M):
        raise ValueError("Activity Manager did not report a successful launch")
    launch_type = re.search(r"^LaunchState:\s*(\w+)", output, re.M)
    if launch_type and launch_type[1] != "COLD":
        raise ValueError(f"Activity Manager reported {launch_type[1]} instead of a cold launch")
    launch_ms = number(output, "TotalTime")
    if launch_ms <= 0:
        raise ValueError("Activity Manager did not report a first frame")
    return launch_ms


def percentile(values, fraction):
    """Nearest-rank sample percentile."""
    return sorted(values)[math.ceil(len(values) * fraction) - 1]


def frame_metrics(output):
    columns = None
    samples = []
    skipped_rows = 0
    for line in output.splitlines():
        fields = line.strip().rstrip(",").split(",")
        if fields[0] == "Flags":
            columns = tuple(fields.index(column) for column in ("Flags", "IntendedVsync", "FrameCompleted"))
        elif columns and len(fields) > max(columns) and fields[0].isdigit():
            flags, start, end = (int(fields[index]) for index in columns)
            if flags or not 0 < start < end < 2**63 - 1:
                skipped_rows += 1
            else:
                samples.append((end - start) / 1e6)
        elif fields[0] == "---PROFILEDATA---":
            columns = None
    if not samples:
        raise ValueError("No complete, unflagged Android framestats rows")
    rendered = number(output, "Total frames rendered")
    janky = number(output, "Janky frames")
    if not rendered or janky > rendered:
        raise ValueError("Invalid HWUI jank counters")
    return {
        "frame_p50_ms": round(percentile(samples, .50), 3),
        "frame_p95_ms": round(percentile(samples, .95), 3),
        "frame_samples": len(samples),
        "excluded_frame_rows": skipped_rows,
        "rendered_frames": rendered,
        "janky_frames": janky,
        "jank_percent": round(janky * 100 / rendered, 3),
        "missed_vsync_frames": number(output, "Number Missed Vsync"),
    }


def memory_metrics(output):
    pss = re.findall(r"^\s*TOTAL PSS:\s*(\d+)\b", output, re.M)
    if not pss:
        pss = re.findall(r"^\s*TOTAL\s+(\d+)\s+\d+", output, re.M)
    if not pss or sum(map(int, pss)) == 0:
        raise ValueError("No process PSS data for LinkiGram")
    return {"pss_kib": sum(map(int, pss)), "processes": len(pss)}


def video_metrics(video, entered, result):
    raw = run(["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_frames",
               "-show_entries", "frame=best_effort_timestamp_time", "-of", "json", str(video)])
    times = [float(frame["best_effort_timestamp_time"]) for frame in json.loads(raw)["frames"]]
    if not 0 < entered <= result < len(times):
        raise ValueError("Frame indices are zero-based. Include a frame before query entry")
    window = times[entered - 1:result + 1]
    steps = [right - left for left, right in zip(window, window[1:])]
    if any(not math.isfinite(step) or step <= 0 for step in steps):
        raise ValueError("Selected video timestamps are missing or out of presentation order")
    return {
        "visible_search_ms": round((times[result] - times[entered]) * 1000, 3),
        "max_video_frame_step_ms": round(max(steps) * 1000, 3),
    }


def collect(args):
    if args.out.exists():
        raise ValueError("Choose a new output file for every trial")
    device = Device(args.adb, args.serial)
    apk = sha256_file(args.apk)
    device.verify_apk(apk)
    environment = device.environment()
    thermal_start = device.thermal_status()
    protocol = {"fixture": args.fixture}
    evidence = {}
    captured_at = datetime.now(timezone.utc).isoformat(timespec="seconds")
    if args.metric == "startup":
        intent = ("-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER")
        launcher = device.shell("cmd", "package", "resolve-activity", "--brief", *intent, PACKAGE).splitlines()
        if not launcher or not launcher[-1].startswith(PACKAGE + "/"):
            raise ValueError("No LinkiGram launcher component resolved")
        values = {"ttid_ms": startup_time(device.shell("am", "start", "-S", "-W", *intent, "-n", launcher[-1]))}
    elif args.metric == "frames":
        motion = args.swipe
        if not motion or any(pos < 0 for pos in motion[:4]) or not 50 <= motion[4] <= 1500:
            raise ValueError("Supply --swipe X1 Y1 X2 Y2 MS with a duration from 50 to 1500 ms")
        protocol["swipe"] = motion
        device.shell("dumpsys", "gfxinfo", PACKAGE, "reset")
        device.shell("input", "swipe", *motion)
        time.sleep(1)
        values = frame_metrics(device.shell("dumpsys", "gfxinfo", PACKAGE, "framestats"))
    elif args.metric == "memory":
        values = memory_metrics(device.shell("dumpsys", "meminfo", PACKAGE))
    else:
        if args.video is None or args.entered_frame is None or args.result_frame is None:
            raise ValueError("Search requires --video, --entered-frame and --result-frame")
        values = video_metrics(args.video.resolve(), args.entered_frame, args.result_frame)
        evidence = {"video_sha256": sha256_file(args.video), "entered_frame": args.entered_frame,
                    "result_frame": args.result_frame}
    thermal_end = device.thermal_status()
    device.verify_apk(apk)
    record = {
        "schema": SCHEMA, "apk_sha256": apk, "environment": environment, "protocol": protocol,
        "metric": args.metric, "scenario": args.scenario, "trial": args.trial, "values": values,
        "thermal_status": [thermal_start, thermal_end], "captured_at": captured_at, "evidence": evidence,
    }
    args.out.parent.mkdir(parents=True, exist_ok=True)
    with args.out.open("x", encoding="utf-8") as file:
        json.dump(record, file, ensure_ascii=False, indent=2)
        file.write("\n")


def load_trials(directory):
    trials = {}
    for path in sorted(directory.glob("*.json")):
        record = json.loads(path.read_text(encoding="utf-8"))
        if record["schema"] != SCHEMA:
            raise ValueError(f"Unsupported trial schema in {path.name}")
        key = (record["metric"], record["scenario"], record["trial"])
        if key in trials:
            raise ValueError(f"Duplicate measurement {key}")
        trials[key] = record
    if not trials or len({trial["apk_sha256"] for trial in trials.values()}) != 1:
        raise ValueError(f"Expected measurements from exactly one APK in {directory}")
    return trials


def stats(values, metric):
    summary = {}
    for key in values[0]:
        samples = [trial[key] for trial in values]
        summary[key] = round(statistics.median(samples), 3)
        if metric in ("startup", "search") and key in ("ttid_ms", "visible_search_ms"):
            summary[key.removesuffix("_ms") + "_p95_ms"] = round(percentile(samples, .95), 3)
    return summary


def compare(reference, candidate):
    old, new = load_trials(reference), load_trials(candidate)
    if old.keys() != new.keys():
        raise ValueError("Reference and candidate must have the same metric, scenario and trial IDs")
    if next(iter(old.values()))["apk_sha256"] == next(iter(new.values()))["apk_sha256"]:
        raise ValueError("Reference and candidate are the same APK")
    groups = {}
    setup = {}
    for key, before in sorted(old.items()):
        after = new[key]
        for field in ("environment", "protocol", "thermal_status"):
            if before[field] != after[field]:
                raise ValueError(f"Different {field} in matched trial {key}")
        if before["values"].keys() != after["values"].keys():
            raise ValueError(f"Inconsistent counters in matched trial {key}")
        current_setup = (before["environment"], before["protocol"])
        if setup.setdefault(key[:2], current_setup) != current_setup:
            raise ValueError(f"Device or fixture changed across trials for {key[:2]}")
        groups.setdefault(key[:2], []).append((before["values"], after["values"]))
    scenarios = [
        {"metric": metric, "scenario": scenario, "pairs": len(pairs),
         "reference": stats([a for a, _ in pairs], metric),
         "candidate": stats([b for _, b in pairs], metric),
         "median_paired_difference": {
             key: round(statistics.median(b[key] - a[key] for a, b in pairs), 3)
             for key in pairs[0][0]
         }}
        for (metric, scenario), pairs in groups.items()
    ]
    return {"reference_sha256": next(iter(old.values()))["apk_sha256"],
            "candidate_sha256": next(iter(new.values()))["apk_sha256"],
            "scenarios": scenarios}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    capture = commands.add_parser("collect", help="Capture one trial from an installed APK")
    capture.add_argument("metric", choices=("startup", "frames", "memory", "search"))
    capture.add_argument("--apk", required=True, type=Path)
    capture.add_argument("--scenario", required=True)
    capture.add_argument("--trial", required=True)
    capture.add_argument("--fixture", required=True, help="Name of the shared test data and device setup")
    capture.add_argument("--out", required=True, type=Path)
    capture.add_argument("--adb", default="adb")
    capture.add_argument("--serial")
    capture.add_argument("--swipe", nargs=5, type=int, metavar=("X1", "Y1", "X2", "Y2", "MS"))
    capture.add_argument("--video", type=Path)
    capture.add_argument("--entered-frame", type=int)
    capture.add_argument("--result-frame", type=int)
    report = commands.add_parser("compare", help="Summarize pairs of JSON trials offline")
    report.add_argument("reference", type=Path)
    report.add_argument("candidate", type=Path)
    args = parser.parse_args()
    try:
        if args.command == "collect":
            collect(args)
        else:
            print(json.dumps(compare(args.reference, args.candidate), ensure_ascii=False, indent=2))
    except (OSError, ValueError, KeyError, IndexError, subprocess.SubprocessError) as error:
        print(f"Error: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
