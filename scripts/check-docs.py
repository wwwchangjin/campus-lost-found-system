"""Check tracked Markdown, relative inline links, and editable architecture diagrams."""
import re
import subprocess
import sys
from pathlib import Path
from urllib.parse import unquote, urlsplit
from xml.etree import ElementTree

ROOT = Path.cwd().resolve()


def check_markdown(file):
    fence = None
    for n, line in enumerate(file.read_text(encoding="utf-8-sig").splitlines(), 1):
        if fence:
            if re.fullmatch(fence[0] + r"{" + str(len(fence)) + r",}\s*", line.strip()):
                fence = None
            continue
        start = re.match(r"^ {0,3}(\x60{3,}|~{3,})", line)
        if start:
            fence = start[1]
            continue
        prose = re.sub(r"\x60[^\x60]*\x60", "", line)
        for link in re.finditer(r"\]\((?:<([^>]+)>|([^\s)]+))(?:\s+\"[^\"]*\")?\)", prose):
            target = urlsplit(link[1] or link[2])
            if target.scheme or target.netloc or not target.path:
                continue
            path = (file.parent / unquote(target.path)).resolve()
            if not path.is_relative_to(ROOT) or not path.exists():
                yield f"{file}:{n} missing local target {target.path}"
    if fence:
        yield f"{file} unterminated code fence"


def check_model(file):
    for suffix, expected in [(".drawio", "mxfile"), (".svg", "svg")]:
        path = file.with_suffix(suffix)
        try:
            tag = ElementTree.parse(path).getroot().tag.split("}")[-1]
            if tag != expected:
                yield f"{path} expected {expected}, found {tag}"
        except (OSError, ElementTree.ParseError) as error:
            yield f"{path} {error}"


def main():
    files = subprocess.check_output(["git", "ls-files", "-z"], encoding="utf-8").split("\0")
    docs = [Path(f) for f in files if f.endswith(".md")]
    models = {Path(f).with_suffix("") for f in files
              if f.startswith(("models/component/", "models/deployment/", "models/architecture/"))
              and f.endswith((".svg", ".drawio"))}
    errors = [error for doc in docs for error in check_markdown(doc)]
    errors.extend(error for model in sorted(models) for error in check_model(model))
    print(f"{len(docs)} Markdown files, {len(models)} diagram pairs, {len(errors)} problems")
    for error in errors:
        print(error, file=sys.stderr)
    return int(bool(errors))


if __name__ == "__main__":
    sys.exit(main())
