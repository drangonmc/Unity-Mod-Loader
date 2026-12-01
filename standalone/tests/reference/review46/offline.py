"""Check the packaged classes using the same 26.2 Java and libraries as the game."""
import argparse, os, subprocess, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
def verify(o):
    o.out.mkdir(parents=True);classes=o.out/'classes';classes.mkdir()
    client=o.cache/'client-home/versions/26.2/26.2.jar'
    cp=os.pathsep.join(map(str,[classes,o.engine,client,*sorted((o.cache/'client-home/libraries').rglob('*.jar'))]))
    subprocess.run(['javac','-proc:none','--release','25','-cp',cp,'-d',classes,HERE/'ChannelChecks.java',HERE.parent/'review45/HudChecks.java'],check=True)
    log=[]
    for name,args in [('mc.unity.core.ChannelChecks',[]),('mc.unity.bootstrap.HudChecks',[client])]:
        log.append(subprocess.check_output(['java','-cp',cp,name,*args],text=True).strip())
    with zipfile.ZipFile(o.engine) as z:
        names=set(z.namelist())
        assert 'net/fabricmc/fabric/mixin/resource/client/ClientTooltipComponentMixin.class' not in names
        assert 'net/fabricmc/fabric/mixin/client/rendering/ClientTooltipComponentMixin.class' in names
        assert 'ClientTooltipComponentMixin' in z.read('unity-hud.client.mixins.json').decode()
        assert not any(n.startswith('qa/') for n in names)
        log.append('PASS active rendering mixin retained and stray resource mixin absent')
    (o.out/'checks.txt').write_text('\n'.join(log)+'\n','utf8');print('\n'.join(log))
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('engine','cache','out'):p.add_argument('--'+key,type=lambda v:Path(v).resolve(),required=True)
    verify(p.parse_args())

