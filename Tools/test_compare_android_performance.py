"""Host checks for the Android performance collector's parsers and pairing."""

import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import compare_android_performance as perf


class CollectorTests(unittest.TestCase):
    def test_only_successful_cold_start(self):
        self.assertEqual(perf.startup_time("Status: ok\nLaunchState: COLD\nTotalTime: 450"), 450)
        self.assertEqual(perf.startup_time("Status: ok\nTotalTime: 481"), 481)
        for invalid in ("Status: timeout\nTotalTime: 450", "Status: ok\nTotalTime: 0",
                        "Status: ok\nLaunchState: WARM\nTotalTime: 80"):
            with self.subTest(result=invalid), self.assertRaises(ValueError):
                perf.startup_time(invalid)

    def test_frames_exclude_flagged_and_incomplete_rows(self):
        gfxinfo = """Total frames rendered: 4
Janky frames: 1 (25.00%)
Number Missed Vsync: 1
---PROFILEDATA---
Flags,FrameCompleted,IntendedVsync,Vsync,
0,1010000000,1000000000,1000000000,
0,2050000000,2000000000,2016666667,
1,3000000100,3000000000,3000000000,
0,9223372036854775807,4000000000,4000000000,
---PROFILEDATA---
"""
        result = perf.frame_metrics(gfxinfo)
        self.assertEqual(result["frame_samples"], 2)
        self.assertEqual(result["excluded_frame_rows"], 2)
        self.assertEqual(result["frame_p50_ms"], 10)
        self.assertEqual(result["frame_p95_ms"], 50)
        self.assertEqual(result["janky_frames"], 1)
        self.assertEqual(result["missed_vsync_frames"], 1)
        self.assertEqual(result["jank_percent"], 25)
        with self.assertRaises(ValueError):
            perf.frame_metrics(gfxinfo.replace("0,", "1,"))

    def test_pss_sums_processes_and_understands_old_output(self):
        self.assertEqual(perf.memory_metrics("TOTAL PSS: 100\n TOTAL PSS: 25"), {
            "pss_kib": 125, "processes": 2,
        })
        self.assertEqual(perf.memory_metrics("    TOTAL   940    0    0")["pss_kib"], 940)
        with self.assertRaises(ValueError):
            perf.memory_metrics("No process found")

    def test_search_uses_video_timestamps_not_nominal_fps(self):
        frames = json.dumps({"frames": [
            {"best_effort_timestamp_time": t} for t in ("0", "0.017", "0.051", "0.068")
        ]})
        with patch.object(perf, "run", return_value=frames):
            self.assertEqual(perf.video_metrics(Path("fixture.mp4"), 1, 3), {
                "visible_search_ms": 51, "max_video_frame_step_ms": 34,
            })
            self.assertEqual(perf.video_metrics(Path("fixture.mp4"), 1, 1)["visible_search_ms"], 0)
            with self.assertRaises(ValueError):
                perf.video_metrics(Path("fixture.mp4"), 3, 1)

    def test_paired_statistics_and_environment_validation(self):
        with tempfile.TemporaryDirectory() as temp:
            old, new = (Path(temp) / name for name in ("reference", "candidate"))
            old.mkdir()
            new.mkdir()

            def save(folder, apk, trial, ms, device="test"):
                (folder / f"{trial}.json").write_text(json.dumps({
                    "schema": perf.SCHEMA, "apk_sha256": apk, "environment": {"device": device},
                    "protocol": {"fixture": "test"}, "thermal_status": [0, 0],
                    "metric": "startup", "scenario": "chats", "trial": trial,
                    "values": {"ttid_ms": ms},
                }))

            for trial, before, after in (("01", 100, 120), ("02", 400, 200), ("03", 200, 190)):
                save(old, "old", trial, before)
                save(new, "new", trial, after)
            report = perf.compare(old, new)
            scenario, = report["scenarios"]
            self.assertEqual((report["reference_sha256"], report["candidate_sha256"]), ("old", "new"))
            self.assertEqual(scenario["pairs"], 3)
            self.assertEqual(scenario["reference"], {"ttid_ms": 200, "ttid_p95_ms": 400})
            self.assertEqual(scenario["median_paired_difference"]["ttid_ms"], -10)

            save(new, "new", "01", 120, device="different")
            with self.assertRaisesRegex(ValueError, "Different environment"):
                perf.compare(old, new)
            save(old, "old", "01", 100, device="different")
            with self.assertRaisesRegex(ValueError, "changed across trials"):
                perf.compare(old, new)
            (new / "01.json").unlink()
            with self.assertRaisesRegex(ValueError, "same metric"):
                perf.compare(old, new)

    def test_rejects_emulators_before_reading_package_data(self):
        for replies in (["emulator-5554"], ["physical-looking-test-id", "1"]):
            with self.subTest(replies=replies), patch.object(perf, "run", side_effect=replies) as run:
                with self.assertRaisesRegex(ValueError, "physical device"):
                    perf.Device("adb", None)
                self.assertEqual(run.call_count, len(replies))

    def test_wrong_installed_apk_fails_before_sending_input(self):
        replies = ["test-id", "", "", "package:/data/app/test/base.apk", "abc  /data/app/test/base.apk"]
        with patch.object(perf, "run", side_effect=replies) as run:
            device = perf.Device("adb", None)
            with self.assertRaisesRegex(ValueError, "does not match"):
                device.verify_apk("def")
            self.assertEqual(run.call_count, len(replies))


if __name__ == "__main__":
    unittest.main()
