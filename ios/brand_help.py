import re
import sys
from pathlib import Path

SOURCE = re.compile(r"(?<!Comett1225/)AbsentMotion")


def branded(text, name):
    return SOURCE.sub(name, text)


def main(root, name):
    for page in Path(root).rglob("*.html"):
        text = page.read_text(encoding="utf-8")
        page.write_text(branded(text, name), encoding="utf-8")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
