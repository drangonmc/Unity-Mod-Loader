"""Developer commands for the independent Unity runtime."""
import argparse
import hashlib
import json
import os
import tempfile
import urllib.request
import zipfile
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[1]
VERSION = "0.7.1-Beta"
DIST = ROOT / "versions" / VERSION
CACHE = ROOT / "cache" / VERSION
JAR = DIST / f"unity-loader-{VERSION}.jar"


def download_locked(spec, destination):
    """Read at most the declared byte count and one extra byte to detect oversized responses."""
    remaining=spec["size"]
    digest=hashlib.sha512()
    with urllib.request.urlopen(spec["url"],timeout=90) as response, destination.open("xb") as output:
        while remaining:
            data=response.read(min(remaining,1024*1024))
            if not data:
                raise ValueError("Truncated download: "+destination.name)
            remaining-=len(data)
            digest.update(data)
            output.write(data)
        if response.read(1) or digest.hexdigest()!=spec["sha512"]:
            raise ValueError("Downloaded archive differs from lock: "+destination.name)


def matches_lock(path,spec):
    if not path.is_file() or path.stat().st_size!=spec["size"]:return False
    with path.open("rb") as stream:
        return hashlib.file_digest(stream,"sha512").hexdigest()==spec["sha512"]


def fabric_original(lock,cache_root,source=None):
    name=lock["url"].rsplit("/",1)[1]
    bundled=ROOT/"standalone/vendor"/name
    if not bundled.is_file():bundled=ROOT/"libraries/baseline/fabric-api.jar"
    if source is None and bundled.is_file():source=bundled
    if source is not None:
        if not matches_lock(source,lock):
            raise ValueError("Fabric API original differs from lock: "+str(source))
        return source
    cached=cache_root/"fabric-api"/name
    if not matches_lock(cached,lock):
        cached.parent.mkdir(exist_ok=True,parents=True)
        with tempfile.TemporaryDirectory(dir=cached.parent) as temp:
            candidate=Path(temp)/name
            download_locked(lock,candidate)
            candidate.replace(cached)
    return cached


def install_original(source, target, spec):
    """Publish a verified copy without replacing another installer or a user-supplied JAR."""
    target.parent.mkdir(parents=True,exist_ok=True)
    if target.exists():
        if not matches_lock(target,spec):
            raise ValueError("Existing user JAR differs: "+str(target))
        return
    with tempfile.TemporaryDirectory(dir=target.parent) as temp:
        staged=Path(temp)/target.name
        shutil.copyfile(source,staged)
        if not matches_lock(staged,spec):
            raise ValueError("Staged JAR differs: "+target.name)
        try:
            try:
                os.link(staged,target)
            except FileExistsError:
                raise
            except OSError:
                if os.name=="nt":
                    # On Windows rename is atomic and refuses to replace an existing file.
                    staged.rename(target)
                else:
                    with staged.open("rb") as original:
                        destination=target.open("xb")
                        identity=os.fstat(destination.fileno())
                        try:
                            with destination:
                                shutil.copyfileobj(original,destination)
                            if not matches_lock(target,spec):
                                raise ValueError("Copy differs from lock: "+target.name)
                        except BaseException:
                            if target.exists() and os.path.samestat(identity,target.stat()):
                                target.unlink()
                            raise
        except FileExistsError:
            if not matches_lock(target,spec):
                raise ValueError("Concurrent installation conflict: "+str(target))


def beta_samples(root):
    spec = json.loads((root/"standalone/beta-gameplay.json").read_bytes())
    return spec["originals"] + spec["fabricModules"]


def install_samples(cache_only=False):
    # A source checkout can have a newer candidate than its currently selected launch scripts.
    state = ROOT/"versions/state.json"
    selected = json.loads(state.read_bytes())["active"]["version"] if state.exists() and not cache_only else VERSION
    cache_root = ROOT/"cache"/selected

    specs=sum((json.loads((ROOT/"standalone"/name).read_bytes()) for name in ("forge-content.json","forge-containers.json","ecosystem.json","creative-content.json")),[])
    commands=json.loads((ROOT/"standalone/forge-samples.json").read_bytes())
    if selected in ("0.1.3-Beta","0.1.4-Beta","0.2.0-Beta","0.2.1-Beta","0.2.2-Beta","0.2.3-Beta","0.2.4-Beta","0.2.5-Beta","0.2.6-Beta","0.2.7-Beta","0.2.8-Beta","0.2.9-Beta","0.3.0-Beta","0.3.1-Beta","0.3.2-Beta","0.3.3-Beta","0.3.4-Beta","0.4.1-Beta","0.4.2-Beta","0.4.3-Beta","0.4.4-Beta","0.4.5-Beta","0.4.6-Beta","0.5.0-Beta","0.5.1-Beta",VERSION):
        specs.extend(beta_samples(ROOT))
    if selected in ("0.2.0-Beta","0.2.1-Beta","0.2.2-Beta","0.2.3-Beta","0.2.4-Beta","0.2.5-Beta","0.2.6-Beta","0.2.7-Beta","0.2.8-Beta","0.2.9-Beta","0.3.0-Beta","0.3.1-Beta","0.3.2-Beta","0.3.3-Beta","0.3.4-Beta","0.4.1-Beta","0.4.2-Beta","0.4.3-Beta","0.4.4-Beta","0.4.5-Beta","0.4.6-Beta","0.5.0-Beta","0.5.1-Beta",VERSION):
        specs.extend(json.loads((ROOT/"standalone/ecology-modules.json").read_bytes()))
    umbrella=None
    for spec in [*specs,*commands]:
        cache=cache_root/"samples"/spec["filename"]
        cache.parent.mkdir(parents=True,exist_ok=True)
        if not matches_lock(cache,spec):
            with tempfile.TemporaryDirectory(dir=cache.parent) as temp:
                candidate=Path(temp)/cache.name
                if "member" in spec:
                    if umbrella is None:
                        lock=json.loads((ROOT/"standalone/beta-gameplay.json").read_bytes())["fabricApi"]
                        umbrella=fabric_original(lock,cache_root)
                    with zipfile.ZipFile(umbrella) as archive:
                        info=archive.getinfo(spec["member"])
                        if info.file_size!=spec["size"]:
                            raise ValueError("Invalid Fabric module size: "+cache.name)
                        candidate.write_bytes(archive.read(info))
                else:
                    download_locked(spec,candidate)
                if not matches_lock(candidate,spec):raise ValueError("Author JAR hash mismatch: "+cache.name)
                os.replace(candidate,cache)
        if cache_only:
            print(cache.name)
            continue
        for game in (["standalone-instance","standalone-client"] if spec in specs else ["standalone-instance"]):
            dest=ROOT/game/"mods"/cache.name
            install_original(cache,dest,spec)
        print(spec["filename"],spec["version"])


def install_fabric_api(games, source):
    lock = json.loads((ROOT/"standalone/beta-gameplay.json").read_bytes())["fabricApi"]
    name = lock["url"].rsplit("/",1)[1]
    source=fabric_original(lock,CACHE,source)
    targets=[]
    for game in dict.fromkeys(games):
        mods=game/"mods"
        mods.mkdir(parents=True,exist_ok=True)
        installed=[]
        for file in mods.glob("*.jar"):
            with zipfile.ZipFile(file) as archive:
                if "fabric.mod.json" in archive.namelist() and json.loads(archive.read("fabric.mod.json")).get("id")=="fabric-api":
                    installed.append(file)
        if installed:
            if len(installed)!=1 or not matches_lock(installed[0],lock): raise ValueError("Conflicting Fabric API in "+str(mods))
        elif (mods/name).exists(): raise ValueError("Existing file at "+str(mods/name))
        else: targets.append(mods/name)
    for target in targets:
        install_original(source,target,lock)
        print(target)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    actions = parser.add_subparsers(dest="action")
    actions.add_parser("samples").add_argument("--cache-only",action="store_true",help="Prepare the source candidate without changing any installed game")
    fabric=actions.add_parser("fabric-api")
    fabric.add_argument("--game-dir",type=Path,action="append")
    fabric.add_argument("--from-jar",type=Path)
    run = actions.add_parser("run")
    run.add_argument("--server-jar", type=Path)
    build = actions.add_parser("build")
    build.add_argument("--server-jar", type=Path, default=CACHE / "mojang-server-26.2.jar")
    build.add_argument("--client-home", type=Path)
    prepare = actions.add_parser("prepare")
    prepare.add_argument("--server-jar", type=Path)
    client = actions.add_parser("install-client")
    client.add_argument("launcher_root", type=Path)
    options = parser.parse_args()
    if options.action=="fabric-api":
        install_fabric_api(options.game_dir or [ROOT/"standalone-instance",ROOT/"standalone-client"],options.from_jar)
        return 0
    if options.action=="samples":
        install_samples(options.cache_only);return 0
    if options.action == "build":
        args = ["java", ROOT / "standalone/Build.java", ROOT, options.server_jar.resolve()]
        if options.client_home:
            args.append(options.client_home.resolve())
        return subprocess.call(args)
    state=ROOT/"versions/state.json"
    selected=json.loads(state.read_bytes())["active"]["version"] if state.exists() else VERSION
    if Path(selected).name!=selected or selected in ("",".",".."):
        raise ValueError("Invalid active version")
    distribution=ROOT/"versions"/selected
    executable=distribution/f"unity-loader-{selected}.jar"
    if selected==VERSION and (ROOT/executable.name).is_file():executable=ROOT/executable.name
    runtime_cache=ROOT/"cache"/selected
    if options.action == "install-client":
        return subprocess.call(["java", "-jar", executable, "--install-client", options.launcher_root.resolve()])
    jvm_options=os.environ.get("UNITY_JVM_OPTS","").split() or ["-Xms256m","-Xmx2g"]
    args = ["java", *jvm_options, "-jar", executable, "--runtime-dir", runtime_cache]
    if getattr(options, "server_jar", None):
        args.extend(["--server-jar", options.server_jar.resolve()])
    if options.action == "prepare":
        return subprocess.call([*args, "--prepare-only"])
    game = ROOT / "standalone-instance"
    game.mkdir(exist_ok=True)
    args.insert(1, "-Dmc.unity.pluginsDir="+str(ROOT/"plugins"))
    return subprocess.call([*args, "nogui"], cwd=game)


if __name__ == "__main__":
    raise SystemExit(main())
