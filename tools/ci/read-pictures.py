"""Gets the pictures back out of a build log that print-pictures.sh wrote them into."""
import base64
import pathlib
import re
import sys

log, folder = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
folder.mkdir(parents=True, exist_ok=True)
found, name = {}, None
for line in log.read_text(errors="replace").splitlines():
    if match := re.search(r"Z PICTURE ([\w.-]+\.png)$", line):
        name = match[1]
        found[name] = ""
    elif name and (match := re.search(r"Z PICTUREDATA ([A-Za-z0-9+/=]+)$", line)):
        found[name] += match[1]
for name, text in found.items():
    (folder / name).write_bytes(base64.b64decode(text))
    print(name)
