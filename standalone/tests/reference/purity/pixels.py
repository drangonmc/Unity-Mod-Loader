"""Check the rendered JEI search text and iron icon against a known-good Fabric client frame (960x540, scale 2)."""
import argparse,json
from pathlib import Path
from PIL import Image
import numpy as np

def check(frame,reference):
    img=np.array(Image.open(frame).convert('RGB'),dtype=np.int16)
    ref=np.array(Image.open(reference).convert('RGB'),dtype=np.int16)
    assert img.shape==ref.shape==(540,960,3)
    glyphs=(ref[499:518,704:833].min(axis=2)>160)
    seen=img[499:518,704:833].min(axis=2)>160
    score=float((seen & glyphs).sum()/(seen | glyphs).sum())
    tile=ref[59:87,699:728]
    mask=tile.min(axis=2)>100
    candidates=[float(((np.abs(img[y:y+28,699:728]-tile).max(axis=2)<9)&mask).sum()/mask.sum()) for y in range(51,img.shape[0]-80)]
    return {'searchTextIoU':round(score,4),'ironIconMatch':round(max(candidates),4),'ironIconY':51+candidates.index(max(candidates))}
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('frames',type=Path);p.add_argument('reference',type=Path);p.add_argument('out',type=Path);o=p.parse_args()
    rows={f.name:check(f,o.reference) for f in sorted(o.frames.glob('*.png')) if f.stem.endswith(('-search','-recipe'))}
    o.out.write_text(json.dumps(rows,indent=2)+'\n','utf8')
    assert len(rows)==8 and all(v['searchTextIoU']>.94 and v['ironIconMatch']>.94 for v in rows.values()),rows
