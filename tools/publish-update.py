"""Hands a built Encore to both apps, which then offer it themselves.

    python publish-update.py BUILD --apk Encore.apk --share FOLDER --note "What is new" ...
    python publish-update.py BUILD --pc BUILT_FOLDER --installed INSTALLED_FOLDER --note "What is new" ...

The note is written last, so an app never sees a version that is only half there.
"""
import argparse, hashlib, json, os, shutil
from pathlib import Path


def write_note(path, **fields):
    part = path.with_name(path.name + ".part")
    part.write_text(json.dumps(fields, ensure_ascii=False), encoding="utf-8")
    os.replace(part, path)


a = argparse.ArgumentParser()
a.add_argument("build", type=int)
a.add_argument("--apk", type=Path)
a.add_argument("--share", type=Path)
a.add_argument("--pc", type=Path)
a.add_argument("--installed", type=Path)
a.add_argument("--note", action="append", default=[])
o = a.parse_args()

if o.apk:
    note = o.share / "encore-update.json"
    note.unlink(missing_ok=True)
    target = o.share / "Encore.apk"
    part = o.share / ".encore.apk.tmp"
    shutil.copyfile(o.apk, part)
    digest = hashlib.sha256(part.read_bytes()).hexdigest()
    os.replace(part, target)
    write_note(note, build=o.build, file=target.name, sha256=digest, size=target.stat().st_size, notes=o.note)
    print("phone:", target, target.stat().st_size, digest[:12])

if o.pc:
    assert (o.pc / "Encore.exe").is_file(), "no Encore.exe in the built folder"
    assert next(o.pc.rglob("metro-wv2-helper.exe"), None), "the YouTube sign-in helper is missing"
    staged = o.installed.with_name(o.installed.name + ".update")
    if staged.exists():
        shutil.rmtree(staged)
    shutil.copytree(o.pc, staged / "Encore")
    files = [f for f in (staged / "Encore").rglob("*") if f.is_file()]
    write_note(staged / "encore-update.json", build=o.build, files=len(files), size=sum(f.stat().st_size for f in files), notes=o.note)
    print("PC:", staged, len(files), "files")
