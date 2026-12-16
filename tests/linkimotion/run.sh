#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
base=TMessagesProj/src/main/java/app/exteraless/motion
javac -d "$classes" "$base/Physics.java" "$base/Contours.java" tests/linkimotion/PhysicsTest.java
java -ea -cp "$classes" app.exteraless.motion.PhysicsTest
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET
base=Path('TMessagesProj/src/main/res')
def strings(path):
    return {entry.attrib['name']:entry.text for entry in ET.parse(path).getroot()}
reference=strings(base/'values/strings_linkimotion.xml')
for path in base.glob('values*/strings_linkimotion.xml'):
    labels=strings(path)
    assert labels.keys()==reference.keys(),path
    for name,count in [('LMModes',5),('LMShapes',14),('LMProfiles',4)]:
        assert len(set(labels[name].split('|')))==count,(path,name)
print('OK: motion settings labels and indices')
PY
