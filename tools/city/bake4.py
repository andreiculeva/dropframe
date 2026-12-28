# every roof becomes a block standing on whatever is below it: fewer corners, no gaps
import pickle,numpy as np,cv2
import mapbox_earcut as ear
keep=pickle.load(open('/home/claude/city/out/k.pkl','rb')); d=np.load('/home/claude/city/out/hf.npz'); hf,idm,(X0,X1,Z0,Z1,R)=d['hf'],d['idm'],d['ext']; H,W=hf.shape
base=np.array([k[0] for k in keep]+[0.0],np.float32); rel=np.where(idm>=0,np.maximum(hf-base[idm],0),0).astype(np.float32)
def at(x,z,f=rel): i=np.clip(((x-X0)/R).astype(int),0,W-1); j=np.clip(((z-Z0)/R).astype(int),0,H-1); return f[j,i]
rng=np.random.default_rng(3); WA=[];RF=[]; stat=dict(hidden=0,small=0,walls=0,roofs=0,bld=0)
SP=[(2.7,3.4),(3.2,3.9),(1.6,4.0),(2.1,3.8)]
def simple(a,eps): r=cv2.approxPolyDP(a.astype(np.float32).reshape(-1,1,2),eps,True).reshape(-1,2).astype(np.float64); return r
for bi,(b0,top,q) in enumerate(keep):
    h=top-b0; m=q[0][1].mean(0); far=abs(m[0])>1300 or m[2]>2200 or m[2]<-950
    if far and h<30 or abs(m[0])>1560: continue
    roofs=[]
    for k,a,holes in q:
        if k!=2: continue
        ar=cv2.contourArea(a[:,[0,2]].astype(np.float32)); y=float(a[:,1].mean()-b0)
        if y<2.5: continue
        roofs.append((y,ar,a[:,[0,2]].astype(np.float64),[x[:,[0,2]].astype(np.float64) for x in holes]))
    if not roofs: continue
    roofs.sort(key=lambda r:-r[0]); big=max(r[1] for r in roofs); stat['bld']+=1
    levels=len({round(r[0]/6) for r in roofs if r[1]>60}); r=rng.random()
    st=(2 if r<.55 else 1 if r<.8 else 3) if h>110 and levels<=3 else (3 if r<.65 else 0) if h>70 else (1 if r<.35 else 0 if r<.9 else 2) if h>30 else 0
    sx,sy=SP[st]; seed=int(rng.integers(65536)); lim=26 if h>60 else 48; eps=.9 if h>60 else 1.7; seen=0
    for y,ar,a,holes in roofs:
        spire=y>h-1 or (h>120 and y>.8*h)
        if ar<(3 if spire else lim) : stat['small']+=1; continue
        a=simple(a,.4 if spire else eps)
        if len(a)<3: continue
        area=((a[:,0]*np.roll(a[:,1],-1)-np.roll(a[:,0],-1)*a[:,1]).sum())/2
        if area<0: a=a[::-1]
        hs=[simple(x,eps) for x in holes if cv2.contourArea(x.astype(np.float32))>40]; hs=[x for x in hs if len(x)>=3]
        rings=[a]+[x if ((x[:,0]*np.roll(x[:,1],-1)-np.roll(x[:,0],-1)*x[:,1]).sum())<0 else x[::-1] for x in hs]
        for rg in rings:
            e=np.roll(rg,-1,0)
            for p0,p1 in zip(rg,e):
                t=p1-p0; wid=np.hypot(*t)
                if wid<.3: continue
                t/=wid; n=np.array([t[1],-t[0]]); s=np.linspace(.06,.94,max(3,int(wid/5))); g=p0+t*(s*wid)[:,None]+n*2.0; o=at(g[:,0],g[:,1])
                if (o>=y-.8).all(): stat['hidden']+=1; continue
                lo=max(0.0,float(o.min())-.3); cnt=max(1,round(wid/sx)); stat['walls']+=1
                WA.append((p0[0],p0[1],p1[0],p1[1],lo,y,seed,min(cnt,255),st,h,n[0],n[1]))
        f=np.concatenate(rings); tri=ear.triangulate_float64(f,np.cumsum([len(x) for x in rings]).astype(np.uint32)).reshape(-1,3)
        if len(tri)==0: continue
        Y=np.stack([f[:,0],np.full(len(f),y),f[:,1]],1); g=np.cross(Y[tri[:,1]]-Y[tri[:,0]],Y[tri[:,2]]-Y[tri[:,0]])[:,1]; tri=np.where((g<0)[:,None],tri[:,[0,2,1]],tri)
        if len(f)>250: continue
        RF.append((f,y,seed,st,h,tri)); stat['roofs']+=1

def sky(o,n,dirs=12,steps=(3,7,13,22,36,56,85,130,200,300)):
    vis=np.zeros(len(o)); ws=np.zeros(len(o))
    for a in np.arange(dirs)*2*np.pi/dirs+.2:
        dx,dz=np.cos(a),np.sin(a); w=np.ones(len(o)) if n is None else np.maximum(n[:,0]*dx+n[:,1]*dz,0); hor=np.zeros(len(o))
        for t in steps: hor=np.maximum(hor,(at(o[:,0]+dx*t,o[:,2]+dz*t)-o[:,1])/t)
        vis+=w*(1-hor/np.sqrt(1+hor*hor)); ws+=w
    return vis/np.maximum(ws,1e-6)
WA=np.array(WA); n=WA[:,10:12]; t=np.stack([-n[:,1],n[:,0]],1); wid=np.hypot(WA[:,2]-WA[:,0],WA[:,3]-WA[:,1])
tile=((WA[:,1]-Z0)//250).astype(int)*64+((WA[:,0]-X0)//250).astype(int); o=np.argsort(tile,kind='stable'); WA=WA[o]; tile=tile[o]; n=WA[:,10:12]
ao=np.stack([sky(np.stack([WA[:,i]*.96+WA[:,2-i]*.04+n[:,0]*1.6,WA[:,k]*1.0+(-1 if k==5 else 1.5),WA[:,i+1]*.96+WA[:,3-i]*.04+n[:,1]*1.6],1),n) for i,k in((0,4),(2,4),(2,5),(0,5))],1)
print('sky of walls',np.percentile(ao,[5,25,50,75,95]))
D=lambda a,k:np.round(np.asarray(a)*k)
w=np.zeros(len(WA),dtype=[('p','<i2',4),('y','<u2',2),('seed','<u2'),('cnt','u1'),('st','u1'),('h','<u2'),('ao','u1',4)]); w['p']=D(WA[:,:4],10); w['y']=D(WA[:,4:6],10); w['seed']=WA[:,6]; w['cnt']=WA[:,7]; w['st']=WA[:,8]; w['h']=D(WA[:,9],10); w['ao']=D(ao,255)
rt=np.array([int((r[0][:,1].mean()-Z0)//250)*64+int((r[0][:,0].mean()-X0)//250) for r in RF]); ro=np.argsort(rt,kind='stable'); RF=[RF[i] for i in ro]; rt=rt[ro]
allp=np.concatenate([np.stack([r[0][:,0],np.full(len(r[0]),r[1]+1.0),r[0][:,1]],1) for r in RF]); ra=sky(allp,None); k=0; blob=[]
for f,y,seed,st,h,tri in RF:
    m=len(f); blob.append(np.array([int(round(y*10)),seed,int(round(h*10))],'<u2').tobytes()+bytes([st,m,len(tri)%256,len(tri)//256])+D(f,10).astype('<i2').tobytes()+D(ra[k:k+m],255).astype('u1').tobytes()+tri.astype('u1').tobytes()); k+=m
import struct
tiles=sorted(set(tile)|set(rt)); out=struct.pack('<4siii',b'CITY',len(w),len(RF),len(tiles))
out+=struct.pack('<iiii',len(allp),sum(len(r[5]) for r in RF),0,0)
for t in tiles: 
    ii=tile==t; jj=rt==t; top=max([WA[ii,5].max()] if ii.any() else [0]) ; out+=struct.pack('<hhiiHH',int(X0+(t%64)*250),int(Z0+(t//64)*250),int(ii.sum()),int(jj.sum()),int(max(top,max([RF[i][1] for i in np.flatnonzero(jj)] or [0]))),0)
out+=w.tobytes()+b''.join(blob); open('out/city.bin','wb').write(out)
import zlib; print(stat,'walls',len(w),'roof corners',len(allp),'roof tris',sum(len(r[5]) for r in RF),'tiles',len(tiles),'bytes',len(out),'zipped',len(zlib.compress(out,9)))
# ground: how far from the middle of the street, which way it runs, how much sky
gx0,gx1,gz0,gz1=-1600,1600,-1200,2500; S=2.0; cv=rel[int((gz0-Z0)/R):int((gz1-Z0)/R),int((gx0-X0)/R):int((gx1-X0)/R)]>0
def run(b):   # free cells to the left of each cell, along the rows
    n=np.zeros(b.shape,np.int32); c=np.zeros(b.shape[0],np.int32)
    for i in range(b.shape[1]): c=np.where(b[:,i],0,c+1); n[:,i]=c
    return n
L=run(cv); Rr=run(cv[:,::-1])[:,::-1]; Dn=run(cv.T).T; Up=run(cv.T[:,::-1])[:,::-1].T
wx=L+Rr-1; wz=Dn+Up-1; ave=(wx<wz)&(wx<60); street=(wz<=wx)&(wz<60); off=np.where(ave,(L-Rr)/2,np.where(street,(Dn-Up)/2,40)); width=np.where(ave,wx,np.where(street,wz,80))
yy,xx=np.mgrid[0:cv.shape[0],0:cv.shape[1]]; o=np.stack([(xx+gx0+.5).ravel()[::1],np.full(xx.size,1.5),(yy+gz0+.5).ravel()],1)[:]
sub=(slice(None,None,2),slice(None,None,2)); oo=np.stack([(xx[sub]+gx0+.5).ravel(),np.full(xx[sub].size,1.5),(yy[sub]+gz0+.5).ravel()],1); ga=sky(oo,None).reshape(xx[sub].shape)
G=np.zeros(xx[sub].shape+(4,),np.uint8); G[...,0]=np.clip(off[sub]*4+128,0,255); G[...,1]=np.where(cv[sub],0,np.where(ave[sub],255,np.where(street[sub],128,64))); G[...,2]=ga*255; G[...,3]=np.clip(width[sub]*3,0,255)
cv2.imwrite('out/ground.png',cv2.cvtColor(G,cv2.COLOR_RGBA2BGRA)); import os; print('ground',G.shape,os.path.getsize('out/ground.png')); np.save('out/rel.npy',rel)
