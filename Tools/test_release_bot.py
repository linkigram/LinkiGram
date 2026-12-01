#!/usr/bin/env python3
"""Offline checks for Tools/release_bot.py: no network, Telegram and GitHub calls are replaced."""
import contextlib
import io
from pathlib import Path
import sys
import tempfile

sys.path.insert(0, str(Path(__file__).resolve().parent))
import release_bot  # noqa: E402

checks = 0


def check(condition, message):
    global checks
    checks += 1
    if not condition:
        raise AssertionError(message)


def run(argv, release=None, lookup_error=None):
    """Runs main() with the outside world recorded instead of contacted."""
    sent, lookups = [], []

    def read_release(repo, token):
        lookups.append(repo)
        if lookup_error:
            raise lookup_error
        return release

    saved = (release_bot.read_release, release_bot.call_api, release_bot.send_document, sys.argv)
    release_bot.read_release = read_release
    release_bot.call_api = lambda token, method, payload: sent.append((method, payload))
    release_bot.send_document = lambda token, channel, path, caption=None: sent.append(("sendDocument", caption))
    sys.argv = ["release_bot.py", "--token", "1:token", "--channel", "@test"] + argv
    out, err = io.StringIO(), io.StringIO()
    try:
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = release_bot.main()
    finally:
        release_bot.read_release, release_bot.call_api, release_bot.send_document, sys.argv = saved
    return code, sent, lookups, out.getvalue(), err.getvalue()


LATEST = {"version": "v2.5.0", "notes": "old notes", "url": "https://example.test/releases/v2.5.0?a=1&b=2"}

with tempfile.TemporaryDirectory() as directory:
    notes_file = Path(directory) / "notes.md"
    notes_file.write_text("draft <notes> & more\n", encoding="utf-8")

    # A complete draft is posted as written, before the release exists.
    code, sent, lookups, _, _ = run(["--version", "2.5.1", "--notes-file", str(notes_file)],
                                    lookup_error=release_bot.TelegramError("must not be called"))
    check(code == 0 and not lookups, "a full draft must not query GitHub")
    check(len(sent) == 1 and sent[0][0] == "sendMessage", "draft is sent as one message")
    text = sent[0][1]["text"]
    check("2.5.1" in text and "draft &lt;notes&gt; &amp; more" in text, "draft text is escaped and kept")
    check("<a href" not in text, "a draft must not link to the previous release")

    # Without arguments the newest release supplies everything, including the link.
    code, sent, lookups, _, _ = run([], release=LATEST)
    text = sent[0][1]["text"]
    check(code == 0 and len(lookups) == 1, "release is looked up when nothing is supplied")
    check('<a href="https://example.test/releases/v2.5.0?a=1&amp;b=2">' in text, "link is escaped inside href")
    check("old notes" in text and "v2.5.0" in text, "release fields are used")

    # No published release is an explained failure, not a traceback.
    code, sent, _, _, err = run([], release=None)
    check(code == 1 and not sent and "no published release" in err, "missing release is reported")

    # A changelog longer than a message is shortened instead of rejected by Telegram.
    long_notes = "строка изменений 😀\n" * 400
    code, sent, _, _, err = run(["--version", "2.6", "--notes", long_notes])
    payload = sent[0][1]
    visible = release_bot.visible_length("2.6", payload["text"].split("<blockquote expandable>")[1]
                                         .rsplit("</blockquote>", 1)[0], None)
    check(code == 0 and visible <= release_bot.MESSAGE_LIMIT, "message fits the limit: %d" % visible)
    check(visible > release_bot.MESSAGE_LIMIT - 30, "message is not cut more than needed: %d" % visible)
    check(payload["text"].endswith("…</blockquote>") and "shortened" in err, "truncation is marked and reported")
    payload["text"].encode("utf-16-le").decode("utf-16-le")  # no split surrogate pair

    # With an attachment, a changelog that exceeds the caption limit follows as its own message.
    apk = Path(directory) / "app.apk"
    apk.write_bytes(b"apk")
    medium = "x" * 2000
    code, sent, _, _, _ = run(["--version", "2.6", "--notes", medium, "--file", str(apk)])
    check(code == 0 and [item[0] for item in sent] == ["sendDocument", "sendMessage"], "file then text")
    check(sent[0][1] == "<b>LinkiGram 2.6</b>" and medium in sent[1][1]["text"], "caption is the title only")

    code, sent, _, _, _ = run(["--version", "2.6", "--notes", "short", "--file", str(apk)])
    check(code == 0 and len(sent) == 1 and "short" in sent[0][1], "a short changelog stays in the caption")

    # Dry run never sends.
    code, sent, _, out, _ = run(["--version", "2.6", "--notes", "short", "--dry-run"])
    check(code == 0 and not sent and "short" in out, "dry run prints and does not send")

print("PASS: %d release bot checks (draft flow, lookup, escaping, length limits, attachment split)" % checks)
