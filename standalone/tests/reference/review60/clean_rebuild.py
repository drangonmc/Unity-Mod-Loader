"""Extract the Source ZIP and build it offline with the licensed Minecraft 26.2 server bundle."""
import hashlib
import json
from pathlib import Path
import subprocess
import tempfile
import zipfile
from source import build


def check(archive, engine, bundle, scratch, receipt):
    count=build(archive)
    with tempfile.TemporaryDirectory(dir=scratch) as folder:
        checkout=Path(folder)/"source"
        checkout.mkdir()
        with zipfile.ZipFile(archive) as source:
            for name in source.namelist():
                parts=Path(name).parts
                if ".work" in parts or "__pycache__" in parts or name.endswith(".pyc"):
                    raise ValueError(name)
            source.extractall(checkout)
        destination=Path(folder)/"dist"
        subprocess.run(["java","-Dmc.unity.buildOutput="+str(destination),checkout/"standalone/Build.java",checkout,bundle],cwd=checkout,check=True)
        built=destination/engine.name
        if built.read_bytes()!=engine.read_bytes():
            raise ValueError("Build from clean source differs from the verified binary")
    info=dict(files=count,sourceSHA256=hashlib.sha256(archive.read_bytes()).hexdigest(),
              loaderSHA256=hashlib.sha256(engine.read_bytes()).hexdigest(),byteIdentical=True)
    receipt.write_text(json.dumps(info,indent=2),"utf8")

