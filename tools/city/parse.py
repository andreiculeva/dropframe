# reads the CityGML straight from the zip, writes one compact pickle: buildings -> surfaces (kind, ring, holes), in metres
import zipfile,io,re,sys,pickle,time
import numpy as np
src,out=sys.argv[1:3]; F=0.3048006096
z=zipfile.ZipFile(src); f=io.TextIOWrapper(z.open(z.infolist()[0]),encoding='utf-8'); X0,Y0=988200*F,211900*F
B=[]; cur=None; kind=0; hole=False; t=time.time(); pos=re.compile(r'<gml:posList>([^<]*)</gml:posList>')
for l in f:
    if l.startswith('<gml:posList'):
        a=np.array(pos.search(l).group(1).split(),dtype=np.float64).reshape(-1,3)*F; a[:,0]-=X0; a[:,1]-=Y0; a=a[:-1].astype(np.float32)
        if len(a)<3: continue
        if hole and cur: cur[-1][2].append(a)
        else: cur.append((kind,a,[]))
    elif '<gml:interior>' in l: hole=True
    elif '<gml:exterior>' in l: hole=False
    elif '<bldg:WallSurface' in l: kind=1
    elif '<bldg:RoofSurface' in l: kind=2
    elif '<bldg:GroundSurface' in l: kind=0
    elif l.startswith('<bldg:Building '): cur=[]; B.append(cur)
print(len(B),'buildings',sum(len(b) for b in B),'surfaces',round(time.time()-t),'s')
pickle.dump(B,open(out,'wb'),protocol=5)
S=[max(s[1][:,2].max() for s in b)-min(s[1][:,2].min() for s in b) for b in B if b]; print('tallest',sorted(S)[-12:])
