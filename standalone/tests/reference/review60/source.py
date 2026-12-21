"""Create a deterministic buildable source archive from project inputs only."""
from pathlib import Path
import argparse
import os
import zipfile

ROOT=Path(__file__).resolve().parents[4]
DIRECTORIES=(".github","src","standalone","tests","tools")
ROOT_FILES=(".clang-format",".gitattributes",".gitignore","Install-Unity-Client.cmd","Install-Unity-Fabric-API.cmd",
            "Install-Unity-Samples.cmd","Start-Unity.cmd","Unity-Diagnostics.cmd","LICENSE","NOTICE.md","README.md","MAINTENANCE.md")


def build(target):
    inputs=[ROOT/name for name in ROOT_FILES]
    for directory in DIRECTORIES:
        for path, folders, names in os.walk(ROOT/directory):
            folders[:]=[n for n in folders if n not in ("__pycache__", ".work", ".pytest_cache")]
            inputs.extend(Path(path)/n for n in names if not n.endswith((".pyc",".pyo")))
    with zipfile.ZipFile(target,"w") as archive:
        for file in sorted(inputs):
            relative=file.relative_to(ROOT).as_posix()
            archive.writestr(zipfile.ZipInfo(relative,(2026,1,1,0,0,0)),file.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
    with zipfile.ZipFile(target) as archive:
        assert archive.testzip() is None and len(archive.namelist())==len(inputs)
        for source in inputs:
            assert archive.read(source.relative_to(ROOT).as_posix())==source.read_bytes()
    return len(inputs)


if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("archive",type=Path)
    print(build(parser.parse_args().archive))

