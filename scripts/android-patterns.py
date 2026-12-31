#!/usr/bin/env python3
"""Tries every pattern of the app with ICU, the engine Android reads patterns with. It refuses a few that Java takes.

The unit test PatternsForAndroidTest writes them down first:
    python3 scripts/android-patterns.py android/app/build/android-patterns.txt
"""
import base64
import ctypes
import glob
import re
import sys


class ParseError(ctypes.Structure):
    _fields_ = [("line", ctypes.c_int32), ("offset", ctypes.c_int32), ("before", ctypes.c_uint16 * 16), ("after", ctypes.c_uint16 * 16)]


def icu():
    """(uregex_open, uregex_close, u_errorName) of the newest ICU library on this machine."""
    found = [(int(m.group(1)), p) for p in glob.glob("/usr/lib/*/libicui18n.so.*") for m in [re.search(r"\.so\.(\d+)$", p)] if m]
    if not found:
        sys.exit("The ICU library is missing. On Ubuntu: apt-get install libicu74")
    version, path = max(found)
    regex, common = ctypes.CDLL(path), ctypes.CDLL(path.replace("libicui18n", "libicuuc"))
    start, stop, name = regex[f"uregex_open_{version}"], regex[f"uregex_close_{version}"], common[f"u_errorName_{version}"]
    start.restype, stop.argtypes, name.restype = ctypes.c_void_p, [ctypes.c_void_p], ctypes.c_char_p
    start.argtypes = [ctypes.c_char_p, ctypes.c_int32, ctypes.c_uint32, ctypes.POINTER(ParseError), ctypes.POINTER(ctypes.c_int32)]
    return start, stop, name


def main():
    start, stop, name = icu()
    refused = total = 0
    for line in open(sys.argv[1], encoding="utf-8"):
        where, flags, pattern = line.rstrip("\n").split("\t")
        pattern = base64.b64decode(pattern).decode("utf-8")
        text, at, status = pattern.encode("utf-16-le"), ParseError(), ctypes.c_int32(0)
        # Java's flags for "ignore case", "comments", "multiline" and "dot matches all" have the same numbers in ICU.
        compiled = start(text, len(text) // 2, int(flags) & (2 | 4 | 8 | 32), ctypes.byref(at), ctypes.byref(status))
        total += 1
        if status.value > 0:
            refused += 1
            print(f"::error::Android refuses a pattern in {where} ({name(status.value).decode()} at {at.offset}): ...{pattern[max(0, at.offset - 70):at.offset + 20]}...")
        elif compiled:
            stop(compiled)
    print(f"{total} patterns tried, {refused} refused by Android's engine.")
    sys.exit(1 if refused or not total else 0)


main()
