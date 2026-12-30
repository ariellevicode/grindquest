#!/usr/bin/env bash
# Writes the pictures into the log as text, so they can be looked at where files can't be downloaded.
# The apps only ever hold made-up numbers here. To get the pictures back out of a saved log:
#   python3 tools/ci/read-pictures.py log.txt folder
for picture in "$@"; do
  [ -f "$picture" ] || continue
  echo "PICTURE $(basename "$picture")"
  base64 -w 4000 "$picture" | sed 's/^/PICTUREDATA /'
done
exit 0
