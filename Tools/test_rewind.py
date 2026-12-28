"""Run the production recap engine on the JVM and verify resources and SQLite queries."""
import re
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "TMessagesProj/src/main"
PACKAGE = MAIN / "java/app/linkigram/rewind"
RES = MAIN / "res"


def strings(path):
    return {element.attrib["name"]: element.text for element in ET.parse(path).getroot()}


def resources():
    base = strings(RES / "values/linki_rewind.xml")
    del base["LinkiRewind"]
    locales = re.search(r"localeFilters \+= \[([^]]+)]", (MAIN.parents[1] / "build.gradle").read_text(encoding="utf-8"))
    folders = set()
    for lang in re.findall(r"'([^']+)'", locales[1]):
        if lang == "en":
            continue
        xml = RES / ("values-" + lang) / "linki_rewind.xml"
        if not xml.exists():
            xml = RES / ("values-" + lang.split("-")[0]) / "linki_rewind.xml"
        folders.add(xml)
        translated = strings(xml)
        assert base.keys() == translated.keys(), lang
        for key, value in base.items():
            assert translated[key], (lang, key)
            assert sorted(re.findall(r"%\d+\$[ds]", value)) == sorted(re.findall(r"%\d+\$[ds]", translated[key])), (lang, key)
    source = "\n".join(f.read_text(encoding="utf-8") for f in PACKAGE.glob("*.java"))
    assert set(re.findall(r"R\.string\.(Rewind\w+)", source)) == set(base)
    print(f"Rewind: {len(base)} strings in {len(folders) + 1} locales, placeholders OK", flush=True)


def sql():
    # Exercise the actual production SQL, including >1 page at an identical timestamp.
    analysis = (PACKAGE / "RewindAnalysis.java").read_text(encoding="utf-8")
    store = (PACKAGE / "RewindStore.java").read_text(encoding="utf-8")

    def query(text, start):
        java = text[text.index('"' + start):]
        return "".join(re.findall(r'"([^"]*)"', java[:java.index('",') + 1]))

    page = query(analysis, "SELECT mid,date,data")
    listen = query(store, "INSERT OR REPLACE INTO listening")
    try:
        import sqlite3
    except ImportError:
        sqlite3 = None

    with tempfile.TemporaryDirectory() as folder:
        path = str(Path(folder) / "test.db")
        if sqlite3:
            db = sqlite3.connect(path)

        def execute(statement, *values):
            if sqlite3:
                return db.execute(statement, values).fetchall()
            # Embeddable Python on Windows may lack _sqlite3. Android platform-tools ships the CLI.
            for value in values:
                statement = statement.replace("?", repr(value), 1)
            rows = subprocess.check_output(["sqlite3", path, statement], text=True)
            return [tuple(map(int, row.split("|"))) for row in rows.splitlines()]

        execute("CREATE TABLE messages_v2(uid, mid, date, data, send_state)")
        execute("WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i+1 FROM n WHERE i<250) "
                "INSERT INTO messages_v2 SELECT 7,i,90,1,0 FROM n")
        execute("INSERT INTO messages_v2 VALUES(7,251,91,1,0),(7,252,92,1,0),(7,253,89,1,0),"
                "(8,254,90,1,0),(7,-5,90,1,0),(7,255,90,1,1)")
        before, mid = 92, 0
        ids = []
        while True:
            rows = execute(page, 7, 90, before, before, mid)
            if not rows:
                break
            ids.extend(row[0] for row in rows)
            mid, before, _ = rows[-1]
            assert len(ids) <= 251
        assert ids == list(range(251, 0, -1))
        execute("CREATE TABLE listening(year, month, title, artist, ms, PRIMARY KEY(year, month, title, artist))")
        for year in (2028, 2028, 2029):
            key = (year, 0, "title", "artist")
            execute(listen, *key, 1200, *key)
        assert execute("SELECT ms FROM listening ORDER BY year") == [(2400,), (1200,)]
        if sqlite3:
            db.close()
    print("Rewind: SQLite page boundaries and listening totals passed", flush=True)


def java():
    files = ["YearReport", "YearStats", "RewindYear", "HistoryWindow", "ListeningClock", "RewindDeck"]
    inputs = [PACKAGE / (name + ".java") for name in files]
    refs = set(re.findall(r"R\.string\.(\w+)", (PACKAGE / "RewindDeck.java").read_text(encoding="utf-8")))
    fields = "\n".join(f"public static final int {ref} = {i};" for i, ref in enumerate(sorted(refs), 1))
    stubs = {
        "Keep": "package androidx.annotation; public @interface Keep {}",
        "R": "package org.telegram.messenger; public class R { public static class string {" + fields + "}}",
        "TLRPC": """package org.telegram.tgnet; public class TLRPC {
            public static class User { public String first_name = "Private name"; }
        }""",
        "UserConfig": """package org.telegram.messenger; import org.telegram.tgnet.TLRPC; public class UserConfig {
            public static UserConfig getInstance(int a) { return new UserConfig(); }
            public TLRPC.User getCurrentUser() { return new TLRPC.User(); }
        }""",
        "LocaleController": """package org.telegram.messenger; public class LocaleController {
            public static String getString(int n) { return Integer.toString(n); }
            public static LocaleController getInstance() { return new LocaleController(); }
            public java.util.Locale getCurrentLocale() { return java.util.Locale.US; }
            public static String formatShortDuration(int n) { return Integer.toString(n); }
        }""",
    }
    with tempfile.TemporaryDirectory() as folder:
        for cls, body in stubs.items():
            path = Path(folder) / (cls + ".java")
            path.write_text(body, encoding="utf-8")
            inputs.append(path)
        inputs.append(ROOT / "Tools/rewind/RewindCheck.java")
        subprocess.run(["javac", "-encoding", "UTF-8", "-d", folder, *map(str, inputs)], check=True)
        subprocess.run(["java", "-cp", folder, "app.linkigram.rewind.RewindCheck"], check=True)


if __name__ == "__main__":
    resources()
    sql()
    java()
