#!/usr/bin/env python3
"""Removes the text that the Android tests type from the log files of a run, before the files are uploaded: anyone can download the
results of a public repository, and UiAutomator logs every text it sets and every shell command it runs (a password goes through
`input text`). The tests type secrets without logging them (QuietInput.kt); this is the second safeguard.

Usage: remove-typed-text.py <file or folder>...
Reads the .txt and .log files. Prints the number of removed texts, never a text. A file that can't be cleaned is deleted.
"""
import os
import re
import sys

TYPED = re.compile(rb"(setting text to |\binput (?:\w+ )?text )(?!\(removed\))[^\r\n]*", re.IGNORECASE)


def files(paths):
    for path in paths:
        if os.path.isfile(path):
            yield path
        for folder, _, names in os.walk(path):
            for name in names:
                if name.endswith((".txt", ".log")):
                    yield os.path.join(folder, name)


def main(paths):
    removed = 0
    failed = False
    for path in files(paths):
        try:
            with open(path, "rb") as file:
                cleaned, count = TYPED.subn(rb"\1(removed)", file.read())
            if count:
                with open(path, "wb") as file:
                    file.write(cleaned)
            removed += count
        except OSError as error:
            print(f"{os.path.basename(path)} could not be cleaned ({type(error).__name__}); deleting it.")
            try:
                os.remove(path)
            except OSError:
                failed = True
    print(f"Typed texts removed from the logs: {removed}.")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
