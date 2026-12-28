import numpy as np,cv2,os
O='/home/claude/city/out/'; rng=np.random.default_rng(5); N=128; S=4; K=N*S   # each window is painted at four times its size
def grain(h,w,s,a): 
    n=cv2.resize(rng.normal(0,1,(h//s+2,w//s+2)).astype(np.float32),(w,h),interpolation=cv2.INTER_CUBIC); return a*n
def rect(m,x0,y0,x1,y1,v): m[int(round(y0*K)):int(round(y1*K)),int(round(x0*K)):int(round(x1*K))]=v
def cell(st,i,j):
    em=np.zeros((K,K),np.float32); gl=np.zeros((K,K),np.float32); al=np.full((K,K),.42,np.float32); yy,xx=np.mgrid[0:K,0:K]/K   # y down from the top of the storey
    def room(x0,y0,x1,y1):
        # what is behind the glass: a bright ceiling with lamps, a wall, things near the window that stand dark against it
        sub=(yy>=y0)&(yy<y1)&(xx>=x0)&(xx<x1); v=(yy-y0)/(y1-y0); u=(xx-x0)/(x1-x0); e=.55+.25*np.cos(u*3+rng.random()*6)*.5; e=np.where(v<.22,1.0+.5*(np.abs(((u*2+rng.random())%1)-.5)<.22),e*(1-.45*v))
        for _ in range(rng.integers(0,3)): a=rng.random(); b=a+rng.uniform(.08,.3); t=rng.uniform(.55,.8); e=np.where((u>a)&(u<b)&(v>t),e*.25,e)
        blind=rng.random()
        if blind<.45: d=rng.uniform(.15,.75); slat=.75+.25*np.sin(yy*K*.35); e=np.where(v<d,.62*slat,e)
        elif blind<.6: d=rng.uniform(.15,.4); e=np.where((u<d)|(u>1-d*.8),.35*(.7+.3*np.sin(u*60)),e)
        em[sub]=e[sub]; gl[sub]=1; al[sub]=.03
    if st==0:
        bx,by=(xx*22+.5*(np.floor(yy*46)%2)),yy*46; mort=((bx%1)<.10)|((by%1)<.16); al=np.where(mort,.30,.42+.10*(cv2.resize(rng.random((46,23)).astype(np.float32),(K,K),interpolation=cv2.INTER_NEAREST)-.5)).astype(np.float32); gl[:]=0
        rect(al,.24,.20,.76,.24,.56); rect(al,.22,.80,.78,.84,.62); rect(al,.26,.24,.74,.80,.55); room(.285,.265,.715,.785)
        for m,v in((em,0),(gl,0),(al,.5)): rect(m,.285,.515,.715,.54,v); rect(m,.49,.265,.51,.785,v) if j%2 else None
    elif st==1:
        al[:]=.50; rect(al,0,.12,1,.16,.30); room(0,.18,1,.76); rect(al,0,.76,1,.80,.62)
        for x in(0,.5): 
            for m,v in((em,0),(gl,0),(al,.55)): rect(m,x,.16,x+.035,.78,v)
        for m,v in((em,0),(gl,0),(al,.55)): rect(m,.965,.16,1,.78,v)
    elif st==2:
        al[:]=.10; gl[:]=.85; room(0,.02,1,.74); rect(al,0,.74,1,1,.08); em[yy>.74]=.06
        for m,v in((em,0),(gl,.1),(al,.45)): rect(m,0,0,.030,1,v); rect(m,.970,0,1,1,v); rect(m,0,.735,1,.755,v); rect(m,0,0,1,.018,v); rect(m,.49,.02,.505,.735,v) if False else None
    else:
        al[:]=.55; rect(al,0,0,.17,1,.66); rect(al,.83,0,1,1,.66); rect(al,.17,0,.21,1,.22); rect(al,.79,0,.83,1,.80); rect(al,.21,.70,.79,1,.26); room(.23,.10,.77,.70)
        for m,v in((em,0),(gl,0),(al,.35)): rect(m,.23,.40,.77,.42,v); rect(m,.49,.10,.51,.70,v)
    al=al*(1+grain(K,K,8,.05)+grain(K,K,64,.06))
    return [cv2.resize(x.astype(np.float32),(N,N),interpolation=cv2.INTER_AREA) for x in(em,gl,al)]
tiles=[]
for st in range(4):
    T=np.zeros((512,512,3),np.float32)
    for j in range(4):
        for i in range(4): e,g,a=cell(st,i,j); T[j*N:j*N+N,i*N:i*N+N]=np.stack([e/1.5,g,a],2)
    tiles.append(T[::-1])      # first row at the bottom, the way GL reads it
R=np.full((512,512),.16,np.float32)+grain(512,512,16,.02)+grain(512,512,96,.03); E=np.zeros((512,512),np.float32)
for _ in range(60):
    x,y=rng.integers(8,460,2); w,h=rng.integers(10,46,2); v=rng.uniform(.10,.42); R[y+4:y+h+7,x+4:x+w+7]*=.5; R[y:y+h,x:x+w]=v; R[y:y+2,x:x+w]=v+.12
    if rng.random()<.3: cv2.circle(R,(int(x+w//2),int(y+h//2)),int(min(w,h)//3),float(.06),-1)
    if rng.random()<.25: E[y+h//2-1:y+h//2+2,x+w//2-1:x+w//2+2]=1
tiles.append(np.stack([E,np.zeros_like(E),R],2))
A=np.clip(np.concatenate(tiles,0),0,1)**(1/2.2); cv2.imwrite(O+'facade.png',(A[...,::-1]*255).astype(np.uint8)); cv2.imwrite(O+'facade.webp',(A[...,::-1]*255).astype(np.uint8),[cv2.IMWRITE_WEBP_QUALITY,88])
# which windows are lit, one dot each: whole floors at work, single lamps, different bulbs
M=256; L=np.zeros((M,M,3),np.float32)
kinds=np.array([[1.0,.80,.52],[1.0,.88,.70],[.88,.95,1.0],[.80,.92,1.0],[1.0,.70,.38]])
for y in range(M):
    r=rng.random(); p=.92 if r<.10 else .55 if r<.30 else .22 if r<.75 else .05; x=0; tone=kinds[rng.integers(0,4)]
    while x<M:
        n=int(rng.integers(1,14)); on=rng.random()<p; c=tone if rng.random()<.7 else kinds[rng.integers(0,5)]; b=np.exp(rng.normal(-.75,.55))
        for q in range(x,min(M,x+n)):
            if on and rng.random()<.93: L[y,q]=c*min(1.4,b*np.exp(rng.normal(0,.28)))
            elif rng.random()<.045: L[y,q]=kinds[rng.integers(0,5)]*np.exp(rng.normal(-1.1,.5))
        x+=n
L=np.clip(L/1.4,0,1)**(1/2.2); cv2.imwrite(O+'lights.png',(L[...,::-1]*255).astype(np.uint8)); print([ (f,os.path.getsize(O+f)) for f in('facade.png','facade.webp','lights.png')],'lit',(L.max(2)>0).mean())
cv2.imwrite('/home/claude/lab/out/fa.jpg',np.hstack([(A[k*512:k*512+512][::-1][...,::-1]*255).astype(np.uint8)[:256,:384] for k in range(5)]))
