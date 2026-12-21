"""Inspect rendered recipe-book screens and the chat matrix at the actual ChatComponent entry."""
import argparse,importlib.util,json,os,shutil,socket,sys,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parents[1])]
import acceptance,content
from gameplay import eventually
from dual import exited
def run(o):
    out=o.out;out.mkdir();world=out/'server';game=out/'client';world.mkdir();game.mkdir()
    (game/'options.txt').write_text('onboardAccessibility:false\nskipMultiplayerWarning:true\npauseOnLostFocus:false\nrenderDistance:4\nsimulationDistance:4\nlang:en_us\n')
    (game/'mods').mkdir();(game/'unity-mods').mkdir()
    engine,=o.dist.glob('unity-loader-*-Beta.jar');shutil.copy2(o.dist/'unity-client-witness.jar',game/'unity-mods')
    home=o.cache/'client-home';spec=importlib.util.spec_from_file_location('build51',HERE.parent/'review30/run.py');builder=importlib.util.module_from_spec(spec);spec.loader.exec_module(builder);builder.HERE=HERE
    cp=[o.sdk/t for t in ('neo.jar','neo-loader.jar','neo-bus.jar','dist.jar')]+[engine,home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))]
    mod=game/'mods/screen-observer.jar'
    builder.fixture(['Screens.java','ChatMatrix.java'],cp,'fabric.mod.json',json.dumps(dict(schemaVersion=1,id='unity51screens',version='1',environment='client',entrypoints={'client':['qa.unity51.light.Screens']},mixins=['qa51-chat.json'])),mod)
    with zipfile.ZipFile(mod,'a') as z:z.writestr('qa51-chat.json',json.dumps(dict(required=True,package='qa.unity51.light.mixin',compatibilityLevel='JAVA_25',client=['ChatMatrix'],injectors={'defaultRequire':1})))
    probe=out/'limit-test.jar'
    builder.fixture(['RecipeLimit.java','LargeRecipes.java'],cp,'fabric.mod.json',json.dumps(dict(schemaVersion=1,id='unity51limit',version='1',entrypoints=dict(main=['qa.unity51.limit.RecipeLimit'],client=['qa.unity51.limit.RecipeLimit$Client']),mixins=['qa51-limit.json'])),probe)
    with zipfile.ZipFile(probe,'a') as z:z.writestr('qa51-limit.json',json.dumps(dict(required=True,package='qa.unity51.limit.mixin',compatibilityLevel='JAVA_25',mixins=['LargeRecipes'],injectors={'defaultRequire':1})))
    (world/'mods').mkdir()
    for side in (world,game):shutil.copy2(probe,side/'mods')
    bundle=o.cache/'mojang-server-26.2.jar';shutil.copy2(o.eula,world/'eula.txt')
    with socket.socket() as sock:sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
    (world/'server.properties').write_text(f'server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nlevel-type=minecraft:flat\ngenerate-structures=false\nview-distance=2\nsimulation-distance=2\nspawn-protection=0\n')
    acceptance.EVIDENCE=content.EVIDENCE=out;sv=acceptance.Server(world,'screen-server',engine,bundle,o.cache,['java','-Xmx1400m','-XX:ActiveProcessorCount=2','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-jar',str(engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui'])
    screens=['InventoryScreen','CraftingScreen','FurnaceScreen','BlastFurnaceScreen','SmokerScreen'];log=out/'screen-client.log'
    try:
        sv.expect('Standalone ready',170);w=content.Window(home,game,'screen',port,engine,'Screen51')
        try:
            status=w.act('status',timeout=180);assert status['remote'] and not status['visible']
            sv.send('forceload add 64 64');content.observed(sv,'loaded 65 82 65','U51_SCREEN_CHUNK',45)
            sv.send('fill 64 81 64 70 81 70 stone');sv.send('tp Screen51 65.5 82 65.2 0 0','Teleported')
            eventually(lambda:w.act('qaPlayer'),lambda a:abs(a['x']-65.5)<.5)
            def expect(marker):eventually(lambda:marker in log.read_text('utf8',errors='replace'),bool,25)
            import re
            def counts():return list(map(int,re.findall(r'U51 LIMIT RECIPES (\d+)',log.read_text('utf8',errors='replace'))))
            observed=eventually(counts,lambda a:len(a)>0 and a[-1]>0,25);normal=observed[-1]
            sv.send('unity51limit true','U51 LIMIT SENT');eventually(counts,lambda a:a[-1:]==[0],20)
            sv.send('unity51limit false','U51 LIMIT SENT');sizes=eventually(counts,lambda a:a[-2:]==[0,normal],20)
            expect('U51 CHAT MATRIX 4');w.act('qaInventory51');expect('U51 FOREGROUND InventoryScreen');w.act('menuClose')
            for block,screen in zip(('crafting_table','furnace','blast_furnace','smoker'),screens[1:],strict=True):
                sv.send('setblock 65 82 67 '+block);content.observed(sv,'block 65 82 67 '+block,'U51_'+block,15)
                w.act('menuOpen',x=65,y=82,z=67,handSlot=0);expect('U51 FOREGROUND '+screen);w.act('menuClose')
        finally:exited(w)
    finally:sv.close()
    text=log.read_text('utf8',errors='replace');assert 'Selected bundled Fabric API' not in text and 'unity-screens.client.mixins.json' in text
    (out/'result.json').write_text(json.dumps(dict(engine=acceptance.digest(engine),gpu=status['gpu'],mode='light',limitTest=dict(syntheticHolderCount=65537,clientSnapshots=sizes),foreground=screens,chatScales=[0,0,.5,1],offsets=[[0,0],[5,-20],[5,-20],[5,-20]],logSHA256=acceptance.digest(log)),indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','dist','sdk','cache','eula'):p.add_argument('--'+k,type=lambda s:Path(s).resolve(),required=True)
    run(p.parse_args())
