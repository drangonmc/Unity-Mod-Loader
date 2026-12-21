"""Launch the real script files with a temporary Java argument recorder instead of Minecraft."""
from pathlib import Path
from unittest.mock import patch
import argparse, hashlib, importlib.util, io, json, os, shutil, subprocess, sys, tempfile, zipfile

ROOT=Path(__file__).resolve().parents[4]
VERSION="0.7.1-Beta"
JAVA="""
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
public class Probe {
    public static void main(String[] args) throws Exception {
        var rows=new ArrayList<String>();
        for(var key:List.of("probe.unity","user.dir","mc.unity.argumentBase","mc.unity.pluginsDir"))
            rows.add(System.getProperty(key,""));
        rows.addAll(Arrays.asList(args));
        Files.write(Path.of(System.getenv("UNITY_PROBE_OUT")),rows,StandardCharsets.UTF_8);
        System.exit(Integer.parseInt(System.getenv().getOrDefault("UNITY_PROBE_EXIT","0")));
    }
}
"""
def sha(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()

def install_cases(tmp):
    spec=importlib.util.spec_from_file_location("unity_driver",ROOT/"tools/unity.py")
    driver=importlib.util.module_from_spec(spec)
    spec.loader.exec_module(driver)
    sample=tmp/"original.jar"
    sample.write_bytes(b"isolated bytes")
    lock=dict(size=sample.stat().st_size,sha512=hashlib.sha512(sample.read_bytes()).hexdigest(),url="https://invalid.example/unused.jar")
    target=tmp/"mods"/sample.name
    with patch.object(os,"link",side_effect=OSError("Hard links unavailable")):
        driver.install_original(sample,target,lock)
        assert target.read_bytes()==sample.read_bytes()
        driver.install_original(sample,target,lock)
        target.write_bytes(b"user bytes")
        try:driver.install_original(sample,target,lock)
        except ValueError:pass
        else:raise AssertionError("unexpected replacement")
        assert target.read_bytes()==b"user bytes"
    for name,value in (("oversized",sample.read_bytes()+b"x"*5000),("truncated",b"x"),("corrupt",b"x"*lock["size"])):
        with patch.object(driver.urllib.request,"urlopen",return_value=io.BytesIO(value)):
            try:driver.download_locked(lock,tmp/name)
            except ValueError:pass
            else:raise AssertionError(name)
        assert (tmp/name).stat().st_size<=lock["size"]
    driver.ROOT=tmp
    (tmp/"standalone/vendor").mkdir(parents=True)
    archive=tmp/"standalone/vendor/unused.jar"
    archive.write_bytes(sample.read_bytes())
    with patch.object(driver.urllib.request,"urlopen",side_effect=AssertionError("unexpected download")):
        assert driver.fabric_original(lock,tmp/"cache")==archive
    return ["link-fallback","idempotent-copy","preserve-user-file","oversize","truncation","hash-mismatch","bundled-reuse"]

def run(out):
    out.mkdir(exist_ok=True,parents=True)
    with tempfile.TemporaryDirectory(dir=out) as directory:
        tmp=Path(directory)
        checked=install_cases(tmp)
        dist=tmp/"runtime space"
        dist.mkdir()
        caller=tmp/"caller space"
        caller.mkdir()
        scripts={}
        for suffix in (".sh",".cmd"):
            for path in ROOT.glob("*"+suffix):
                shutil.copyfile(path,dist/path.name)
                scripts[path.name]=sha(path)
        tools=dist/"tools"
        tools.mkdir()
        (tools/"unity.py").write_text("import os,sys,pathlib\npathlib.Path(os.environ['UNITY_PROBE_OUT']).write_text('\\n'.join(sys.argv[1:])+'\\n')\n")
        env=dict(os.environ,UNITY_PROBE_OUT=str(tmp/"receipt.txt"),UNITY_JVM_OPTS="-Xms32m -Xmx128m -Dprobe.unity=yes",
                 TEMP=str(tmp),TMP=str(tmp),JAVA_TOOL_OPTIONS="-XX:-UsePerfData -Djava.io.tmpdir="+str(tmp))
        env.pop("_JAVA_OPTIONS",None)
        env.pop("JDK_JAVA_OPTIONS",None)
        flags=getattr(subprocess,"CREATE_NO_WINDOW",0)
        def invoke(args,folder=caller,expect=0):
            r=subprocess.run(args,cwd=folder,env=env,capture_output=True,creationflags=flags,timeout=60)
            if r.returncode!=expect:
                raise RuntimeError(f"{args[0]} exit {r.returncode}: "+r.stderr.decode("utf8","replace")[-700:])
        (tmp/"Probe.java").write_text(JAVA)
        jar=dist/("unity-loader-"+VERSION+".jar")
        invoke(["javac","-proc:none","Probe.java"],tmp)
        invoke(["jar","--create","--file",jar,"--main-class","Probe","Probe.class"],tmp)
        gitbash=Path("C:/Program Files/Git/bin/bash.exe")
        shell=str(gitbash) if os.name=="nt" and gitbash.exists() else shutil.which("bash")
        if not shell:raise RuntimeError("Bash is required for launcher verification")
        if os.name=="nt":
            # This host has python.exe but no python3. Provide a temporary command alias for the shell probes.
            (tmp/"python3").write_bytes(b'#!/bin/sh\nexec python "$@"\n')
            env["PATH"]=str(tmp)+os.pathsep+env["PATH"]
        for suffix in ([".cmd",".sh"] if os.name=="nt" else [".sh"]):
            def launch(name,*arguments,expect=0):
                path=dist/(name+suffix)
                receipt=Path(env["UNITY_PROBE_OUT"])
                receipt.unlink(missing_ok=True)
                if suffix==".cmd":
                    # Preserve a final backslash literally for cmd; Python's CRT argument encoder doubles it.
                    line='""'+str(path)+'"'+''.join(' "'+x+'"' for x in arguments)+'"'
                    command='cmd.exe /d /s /c '+line
                else:command=[shell,path,*arguments]
                invoke(command,expect=expect)
                return receipt.read_text("utf8").splitlines()
            for entry in ("Start-Unity","Unity-Diagnostics","Install-Unity-Client","Install-Unity-Samples","Install-Unity-Fabric-API"):
                if suffix==".sh":invoke([shell,"-n",dist/(entry+suffix)])
            rows=launch("Start-Unity","--server-jar","file space.jar","--port","24401")
            assert rows[0]=="yes" and rows[4]=="--runtime-dir" and rows[6:]==["nogui","--server-jar","file space.jar","--port","24401"],rows
            for value,target in [(rows[1],dist/"standalone-instance"),(rows[2],caller),(rows[3],dist/"plugins"),(rows[5],dist/"cache"/VERSION)]:
                assert Path(value).resolve()==target.resolve(),(value,target)
            checked.append(suffix+"-server")
            rows=launch("Unity-Diagnostics")
            assert rows[0]=="yes" and rows[4:]==["--diagnose"],rows
            checked.append(suffix+"-diagnostics")
            for launcher in (str(tmp.anchor),str(caller)+os.sep):
                rows=launch("Install-Unity-Client",launcher)
                assert rows[4]=="--install-client" and Path(rows[5]).resolve()==Path(launcher).resolve(),rows
            checked.append(suffix+"-drive-and-spaces")
            assert launch("Install-Unity-Samples","--cache-only")==["samples","--cache-only"]
            assert launch("Install-Unity-Fabric-API","--game-dir","game space")==["fabric-api","--game-dir","game space"]
            checked.append(suffix+"-python-arguments")
            env["UNITY_PROBE_EXIT"]="7"
            launch("Start-Unity","--prepare-only",expect=7)
            env.pop("UNITY_PROBE_EXIT")
            checked.append(suffix+"-exit")
        report={"passed":checked,"scripts":scripts,"installer":sha(ROOT/"tools/unity.py"),"host":sys.platform,"shell":"Git Bash" if os.name=="nt" else "Bash",
                "method":"Temporary Java argument recorder and synthetic files; no game or launcher profile is opened."}
        (out/"result.json").write_text(json.dumps(report,indent=2)+"\n","utf8")
        print("PASS",len(checked),checked)
if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("--out",required=True,type=Path)
    run(parser.parse_args().out.resolve())
