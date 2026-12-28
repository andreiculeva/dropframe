# ground.png -> streets.webp: marks the crossings and shrinks the map to three metres a dot
import cv2,numpy as np
g=cv2.imread('out/ground.png',cv2.IMREAD_UNCHANGED)[:,:,:3]; k=g[...,1]
closed=cv2.morphologyEx((k>100).astype(np.uint8),cv2.MORPH_CLOSE,cv2.getStructuringElement(cv2.MORPH_RECT,(19,19)))
n,l,s,c=cv2.connectedComponentsWithStats(((closed>0)&(k==64)).astype(np.uint8)); g[...,1][np.isin(l,[i for i in range(1,n) if 20<s[i,4]<900])]=170
h,w=g.shape[:2]; k=cv2.resize(g,(w*2//3,h*2//3),interpolation=cv2.INTER_NEAREST); k[...,0]=cv2.resize(g[...,0],(w*2//3,h*2//3),interpolation=cv2.INTER_AREA)//4*4; k[...,2]=k[...,2]//2*2
cv2.imwrite('out/streets.webp',k,[cv2.IMWRITE_WEBP_QUALITY,101])
