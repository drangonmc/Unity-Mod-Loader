"""Launch the stock 26.2 client on a private Windows desktop. No Unity or test classes enter its JVM."""
import argparse, contextlib, ctypes, hashlib, json, os, platform, re, shutil, socket, subprocess, sys, time, uuid
from ctypes import wintypes as W
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]))
import acceptance

def digest(path,alg='sha256'):
    with path.open('rb') as f:return hashlib.file_digest(f,alg).hexdigest()

def profile(home):
    version=home/'versions/26.2'
    desc=json.loads((version/'26.2.json').read_bytes())
    client=version/'26.2.jar'
    assert desc['mainClass']=='net.minecraft.client.main.Main' and digest(client,'sha1')==desc['downloads']['client']['sha1']
    paths=[]
    for lib in desc['libraries']:
        allowed='rules' not in lib
        for rule in lib.get('rules',[]):
            osrule=rule.get('os',{})
            if osrule.get('name','windows')!='windows' or osrule.get('arch','x86_64') not in ('x86_64','amd64','x64'):continue
            if osrule.get('version') and not re.search(osrule['version'],platform.version()):continue
            if rule.get('features'):continue
            allowed=rule['action']=='allow'
        if not allowed:continue
        info=lib['downloads']['artifact'];jar=home/'libraries'/info['path']
        if digest(jar,'sha1')!=info['sha1']:raise ValueError(f'Changed Mojang library {jar.name}')
        paths.append(jar)
    return desc,[*paths,client]

class Startup(ctypes.Structure):
    _fields_=[('cb',W.DWORD),('lpReserved',W.LPWSTR),('lpDesktop',W.LPWSTR),('lpTitle',W.LPWSTR),
              *[(n,W.DWORD) for n in ('x','y','width','height','cols','rows','fill','flags')],
              ('show',W.WORD),('reservedSize',W.WORD),('reserved',ctypes.c_void_p),
              ('input',W.HANDLE),('output',W.HANDLE),('error',W.HANDLE)]
class Info(ctypes.Structure):
    _fields_=[('process',W.HANDLE),('thread',W.HANDLE),('pid',W.DWORD),('tid',W.DWORD)]
@contextlib.contextmanager
def client(home,game,port,name,desc,paths):
    if os.name!='nt':raise RuntimeError('This hidden-desktop test uses Windows')
    user=ctypes.WinDLL('user32',use_last_error=True);kernel=ctypes.WinDLL('kernel32',use_last_error=True)
    create=user.CreateDesktopW;create.argtypes=[W.LPCWSTR,W.LPCWSTR,ctypes.c_void_p,W.DWORD,W.DWORD,ctypes.c_void_p];create.restype=W.HANDLE
    user.CloseDesktop.argtypes=[W.HANDLE];kernel.CloseHandle.argtypes=[W.HANDLE]
    start=kernel.CreateProcessW;start.argtypes=[W.LPCWSTR,W.LPWSTR,ctypes.c_void_p,ctypes.c_void_p,W.BOOL,W.DWORD,ctypes.c_void_p,W.LPCWSTR,ctypes.POINTER(Startup),ctypes.POINTER(Info)]
    kernel.WaitForSingleObject.argtypes=[W.HANDLE,W.DWORD];kernel.TerminateProcess.argtypes=[W.HANDLE,W.UINT]
    # No SwitchDesktop call. GLFW may show its window only on this private desktop.
    desktop='UnityVanilla'+uuid.uuid4().hex;handle=create(desktop,None,None,0,0x01ff,None)
    if not handle:raise ctypes.WinError(ctypes.get_last_error())
    proc=Info()
    try:
        game.mkdir();(game/'options.txt').write_text('onboardAccessibility:false\nskipMultiplayerWarning:true\npauseOnLostFocus:false\nrenderDistance:4\nsimulationDistance:4\n')
        java=shutil.which('javaw') or shutil.which('java')
        args=[java,'-Xmx1800m','-XX:ActiveProcessorCount=3','--enable-native-access=ALL-UNNAMED','-Dstdout.encoding=UTF-8',
              '-cp',os.pathsep.join(str(p.resolve()) for p in paths),desc['mainClass'],'--username',name,'--uuid',uuid.uuid5(uuid.NAMESPACE_DNS,name).hex,
              '--accessToken','0','--clientId','0','--xuid','0','--version','26.2','--versionType','release','--gameDir',str(game),'--assetsDir',str(home/'assets'),
              '--assetIndex',desc['assetIndex']['id'],'--width','640','--height','360','--quickPlayPath',str(game/'quickplay.json'),'--quickPlayMultiplayer',f'127.0.0.1:{port}']
        env=acceptance.clean_env();env.update(ALSOFT_DRIVERS='null');block=ctypes.create_unicode_buffer('\0'.join(k+'='+v for k,v in sorted(env.items()))+'\0\0')
        si=Startup();si.cb=ctypes.sizeof(si);si.lpDesktop=desktop
        line=ctypes.create_unicode_buffer(subprocess.list2cmdline(args))
        if not start(java,line,None,None,False,0x08000400,block,str(game),ctypes.byref(si),ctypes.byref(proc)):raise ctypes.WinError(ctypes.get_last_error())
        kernel.CloseHandle(proc.thread)
        yield lambda:kernel.WaitForSingleObject(proc.process,0)==0
    finally:
        if proc.process:
            if kernel.WaitForSingleObject(proc.process,0)!=0:kernel.TerminateProcess(proc.process,0);kernel.WaitForSingleObject(proc.process,15000)
            kernel.CloseHandle(proc.process)
        user.CloseDesktop(handle)

def run(o):
    o.out.mkdir();desc,paths=profile(o.home);cases={}
    for mode in o.cases:
        root=o.out/mode;root.mkdir();server=root/'server';server.mkdir();shutil.copy2(o.eula,server/'eula.txt')
        assert 'eula=true' in (server/'eula.txt').read_text().lower()
        with socket.socket() as sock:sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
        (server/'server.properties').write_text(f'server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\nview-distance=3\nsimulation-distance=3\nlevel-type=minecraft:flat\ngenerate-structures=false\n')
        if mode=='plugin':
            (server/'plugins').mkdir();shutil.copy2(o.plugin,server/'plugins')
        if mode in ('servermod','emptyRequest','required'):
            (server/'mods').mkdir();shutil.copy2(o.servermod,server/'mods')
        acceptance.EVIDENCE=root
        bundle=o.cache/'mojang-server-26.2.jar'
        cmd=['java','-Xmx1500m','-XX:ActiveProcessorCount=3','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8',
             '-Dunity46.requestRecipes='+str(mode=='servermod').lower(),'-jar',str(o.engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui']
        sv=acceptance.Server(server,'dedicated',o.engine,bundle,o.cache,cmd);name='Vanilla46'
        try:
            sv.expect('Standalone ready',150)
            with client(o.home,root/'client',port,name,desc,paths) as exited:
                end=time.monotonic()+100;log=root/'client/logs/latest.log'
                while time.monotonic()<end:
                    text=(root/'dedicated.log').read_text('utf8',errors='replace')
                    if 'logged in with entity id' in text and name in text:break
                    if 'content registry mismatch' in text:
                        if not o.reject:raise AssertionError('stock client rejected by '+mode)
                        cases[mode]={'stockRejected':True};break
                    if exited():raise RuntimeError(f'Stock client exited during login: {log}')
                    time.sleep(.3)
                else:raise TimeoutError(f'Stock login timed out: {log}')
                if o.reject:
                    assert cases.get(mode,{}).get('stockRejected');continue
                if mode=='plugin':assert 'Enabled '+o.plugin.stem.split('-')[0] in text
                if mode in ('emptyRequest','servermod'):
                    sv.expect('U46 RECIPE join requested='+str(mode=='servermod').lower(),20)
                for stage in ('joined','reloaded'):
                    if stage=='reloaded':
                        sv.send('reload','Reloading!',30)
                        if mode in ('servermod','emptyRequest'):sv.expect('U46 RECIPE reload',60)
                        else:sv.expect('Loaded [0-9]+ advancements',60)
                    token='UNITY46_'+uuid.uuid4().hex[:12]
                    sv.send('tellraw '+name+' {"text":"'+token+'"}')
                    for _ in range(150):
                        if log.is_file() and token in log.read_text('utf8',errors='replace'):break
                        if exited():raise RuntimeError('Stock client disconnected')
                        time.sleep(.15)
                    else:raise AssertionError('Client did not receive '+stage+' message')
                cases[mode]={'joined':True,'receivedBeforeAndAfterReload':True,'stockMain':desc['mainClass']}
                sv.send('kick '+name+' end-of-loopback-test','Kicked|lost connection',20)
        finally:sv.close()
    result={'engine':digest(o.engine),'clientSHA1':digest(paths[-1],'sha1'),'verifiedOfficialClasspathEntries':len(paths),'cases':cases}
    (o.out/'result.json').write_text(json.dumps(result,indent=2),'utf8');print(result)
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('engine','cache','home','eula','plugin','servermod','out'):p.add_argument('--'+key,type=lambda v:Path(v).resolve(),required=key not in ('plugin','servermod'))
    p.add_argument('--reject',action='store_true')
    p.add_argument('--cases',nargs='+',choices=['bare','plugin','servermod','emptyRequest','required'],default=['bare','plugin','servermod','emptyRequest'])
    run(p.parse_args())

