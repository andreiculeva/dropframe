# height field, streets, and the list of faces that can be seen
import pickle,numpy as np,cv2,time
B=pickle.load(open('/home/claude/city/out/b.pkl','rb'))
t=np.radians(29.0); c,s=np.cos(t),np.sin(t)
def conv(a): return np.stack([a[:,0]*c-a[:,1]*s, a[:,2], a[:,0]*s+a[:,1]*c],1)
X0,X1,Z0,Z1=-1700,1700,-1300,2700; R=1.0   # metres per cell
W,H=int((X1-X0)/R),int((Z1-Z0)/R)
hf=np.zeros((H,W),np.float32); idm=np.full((H,W),-1,np.int32); keep=[]
def px(a): return np.round(np.stack([(a[:,0]-X0)/R,(a[:,2]-Z0)/R],1)*16).astype(np.int32)
for i,b in enumerate(B):
    if not b: continue
    m=conv(b[0][1]).mean(0)
    if not(X0+100<m[0]<X1-100 and Z0+100<m[2]<Z1-100): continue
    g=[conv(q[1]) for q in b]; base=min(a[:,1].min() for a in g); top=max(a[:,1].max() for a in g)
    q=[(b[k][0],g[k],[conv(h) for h in b[k][2]]) for k in range(len(b))]; keep.append((base,top,q))
for i,(base,top,q) in enumerate(keep):
    for k,a,h in sorted([x for x in q if x[0]==2],key=lambda x:x[1][:,1].mean()):
        m=np.zeros((1,1)); x=px(a); lo=np.maximum(x.min(0)//16-1,0); hi=np.minimum(x.max(0)//16+2,[W,H])
        if (hi<=lo).any(): continue
        sub=np.zeros((hi[1]-lo[1],hi[0]-lo[0]),np.uint8); cv2.fillPoly(sub,[x-lo*16],1,shift=4)
        for r in h: cv2.fillPoly(sub,[px(r)-lo*16],0,shift=4)
        S=(slice(lo[1],hi[1]),slice(lo[0],hi[0])); y=a[:,1].mean(); up=(sub>0)&(hf[S]<y); hf[S][up]=y; idm[S][up]=i
ground=np.array([k[0] for k in keep]); print(len(keep),'kept; ground pct',np.percentile(ground,[1,25,50,75,99]))
np.savez('/home/claude/city/out/hf.npz',hf=hf,idm=idm,ext=np.array([X0,X1,Z0,Z1,R])); pickle.dump(keep,open('/home/claude/city/out/k.pkl','wb'),protocol=5)
free=hf<=0; col=free[int((-600-Z0)/R):int((1900-Z0)/R)].mean(0); rowm=free[:,int((-900-X0)/R):int((900-X0)/R)].mean(1)
def runs(v,th,o):
    out=[];st=None
    for i,x in enumerate(v):
        if x>th and st is None: st=i
        if x<=th and st is not None:
            if i-st>8: out.append((round((st+i)/2*R+o),round((i-st)*R)))
            st=None
    return out
print('avenues',runs(col,.88,X0)); print('streets',runs(rowm,.80,Z0))
im=np.clip(hf/250,0,1); cv2.imwrite('/home/claude/lab/out/hf.png',cv2.resize((255*im**.5).astype(np.uint8)[::-1],None,fx=.4,fy=.4,interpolation=cv2.INTER_AREA))
