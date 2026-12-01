"""Execute the shipping rule index with two distinct real archive entries at the same Minecraft identifier."""
import argparse,hashlib,json,os,subprocess,zipfile
from pathlib import Path
def verify(engine,cache,out):
    out.mkdir();folder=out/'mc/unity';folder.mkdir(parents=True);rules=[];inputs=[]
    for revision in (1,2):
        data=json.dumps({'revision':revision},separators=(',',':')).encode();file=out/f'original-{revision}.jar'
        with zipfile.ZipFile(file,'w') as z:z.writestr('META-INF/neoforge.mods.toml','[[mods]]');z.writestr('data/test50/recipe/subject.json',data)
        rules.append({'resource':'test50:recipe/subject.json','sha256':hashlib.sha256(data).hexdigest(),'requiresItem':'test50:absent'});inputs.append(file)
    (folder/'optional-data.json').write_text(json.dumps(rules),'utf8')
    cp=os.pathsep.join(map(str,[out,engine,cache/'versions/26.2/server-26.2.jar',*sorted((cache/'libraries').rglob('*.jar'))]))
    subprocess.run(['javac','--release','25','-proc:none','-cp',cp,'-d',out,Path(__file__).with_name('DataVersions.java'),Path(__file__).with_name('CommentOnly.java')],check=True)
    result=subprocess.run(['java','-cp',cp,'qa.unity50.DataVersions',*inputs],cwd=out,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
    (out/'verification.log').write_bytes(result.stdout);result.check_returncode()
    assert b'PASS both registered' in result.stdout
    config=subprocess.run(['java','-cp',cp,'net.neoforged.fml.config.CommentOnly',out/'config'],cwd=out,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
    (out/'comment-only.log').write_bytes(config.stdout);config.check_returncode()
    assert b'PASS three comment-only edits' in config.stdout
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('engine','cache','out'):p.add_argument('--'+key,type=lambda v:Path(v).resolve(),required=True)
    o=p.parse_args();verify(o.engine,o.cache,o.out)
