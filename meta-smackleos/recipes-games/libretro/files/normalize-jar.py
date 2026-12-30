# SPDX-License-Identifier: MIT
"""Remove wall-clock timestamps from the locally built, unsigned JAR."""
from pathlib import Path
import sys
import zipfile

jar = Path(sys.argv[1])
tmp = jar.with_suffix(".tmp")
with zipfile.ZipFile(jar) as source, zipfile.ZipFile(tmp, "w") as target:
    for old in source.infolist():
        info = zipfile.ZipInfo(old.filename)
        target.writestr(info, source.read(old), compress_type=old.compress_type)
tmp.replace(jar)
