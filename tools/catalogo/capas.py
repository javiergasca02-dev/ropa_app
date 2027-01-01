# Capas transparentes para que la app monte los conjuntos (lienzo de 1200 de ancho, guardadas al 60 %).
# Uso: python3 capas.py <fotos u_*.png> <catálogo png> <salida assets/layers>     -> *.webp + layers.json
import sys, json, os, cv2, numpy as np
from PIL import Image
from multiprocessing import Pool
import camisas_foto as C, pantalones_foto as Q, chaquetas_foto as J, calzado_foto as Z, trajes as T
S, W, H = .6, 1200, 2100
FUERA = {'disney','teleco_d','coco_d','orni_d','hawaii_d'}      # espaldas y lo que no va en el repositorio
VAR = {'a':(False,None),'c':(True,None),'28':(False,.28),'34':(False,.34),'42':(False,.42),'50':(False,.50)}
ent, cat, sal = sys.argv[1:4]

def sombra(img, m, f):
    """Color y alfa con la sombra que proyecta sobre lo de debajo ya incluida."""
    sh = f*cv2.GaussianBlur(np.roll(m,7,0),(0,0),8); a = m+(1-m)*sh; return img*(m/np.maximum(a,1e-4))[...,None], a
def guarda(n, img, a, s=S):
    ys, xs = np.where(a>.012); x0, x1, y0, y1 = xs.min(), xs.max()+1, ys.min(), ys.max()+1
    w, h = int(round((x1-x0)*s)), int(round((y1-y0)*s)); pm = np.dstack([img*a[...,None],a*255])[y0:y1,x0:x1].astype(np.float32); pm = cv2.resize(pm,(w,h),interpolation=cv2.INTER_AREA)
    al = pm[...,3:]/255; rgb = np.clip(pm[...,:3]/np.maximum(al,.004),0,255); Image.fromarray(np.dstack([rgb[...,::-1],al*255]).round().astype(np.uint8),'RGBA').save(f'{sal}/{n}.webp',quality=84,method=6)
    return dict(f=f'{n}.webp',x=int(x0),y=int(y0),w=int(x1-x0),h=int(y1-y0))
def lleva(img, m, M): return cv2.warpAffine(img,M,(W,H),flags=cv2.INTER_AREA,borderValue=(255,)*3), cv2.warpAffine(m,M,(W,H))

def camisa(k):
    q = C.P[k]; im = cv2.imread(f'{ent}/u_{k}.png'); i = q['id']; r = {}; M = np.float32([[1,0,100],[0,1,0]])
    for v, dob in (('in',False),('roll',True)):
        s = C.camisa(im,q,dob).astype(np.float32); m = T.r1(C.ULTIMA['mascara']); s, m = lleva(s,m,M)
        if v == 'in':      # por dentro: bajo la cintura solo quedan las mangas
            yy, xx = np.mgrid[0:H,0:W]; d = np.abs(xx-600); ax = q.get('anc2',(200,192,203))[0]; y0 = 655; m = m*(1-((yy>y0+14)&(d<ax+2))); lim = ax-16*np.clip((yy-(y0-95))/95,0,1)**1.8; m = m*(1-((yy>y0-95)&(d>lim)&(d<ax+1))); m = cv2.GaussianBlur(m.astype(np.float32),(0,0),.7)
        r[v] = guarda(f'{i}-{v}',*sombra(s,m,.16 if v=='in' else .3))
        r[v]['hem'] = int(np.where(m[:,600]>.5)[0].max())
    foto = cv2.imread(f'{cat}/{i}.png')
    for v,(cer,hon) in VAR.items():
        fondo = [T.cuello(np.full((700,500,3),b,np.float32),foto,250,80,120,cer,hon) for b in (255.,0.)]      # sobre blanco y sobre negro para sacar el alfa
        a = np.clip(1-(fondo[0]-fondo[1]).mean(2)/255,0,1); r['c'+v] = guarda(f'{i}-c{v}',fondo[1]/np.maximum(a,.01)[...,None],a,1.)
    return i, r
def pantalon(k):
    q = Q.P[k]; t = Q.prenda(cv2.imread(f'{ent}/u_{k}.png'),q).astype(np.float32); m = T.r1(Q.ULTIMA['mascara']); e = 1.14; t, m = lleva(t,m,np.float32([[e,0,600-500*e],[0,e,300-78*e]])); r = guarda(q['id'],*sombra(t,m,.18)); r['y'] -= 300; return q['id'], dict(legs=r)
def prenda(k):
    q = J.P[k]; i = q['id']; a = J.prenda(ent,k).astype(np.float32); m = T.r1(J.ULTIMA['mascara']); oy, an = J.ULTIMA['hombro']; e = 228/an; ys, xs = np.where(m>.5); top = ys.min()
    if k in ('ua','adidas'):
        yt = top; fila = xs[(ys>yt+30)&(ys<yt+45)]; e = min(.80*456/np.ptp(fila),1.28*456/np.ptp(xs)); cx = (fila.min()+fila.max())/2; a, m = lleva(a,m,np.float32([[e,0,600-cx*e],[0,e,300-yt*e]])); r = guarda(i,*sombra(a,m,.18)); r['y'] -= 300; return i, dict(legs=r)
    hu = None
    if 'hueco' in q: hu = cv2.resize(J.ULTIMA['hueco'],(1000,1000),interpolation=cv2.INTER_AREA); dy = 222-oy*e
    elif 'mapa' in q: dy = 150-top*e
    else: dy = max(222,40+(oy-top)*e)-oy*e
    M = np.float32([[e,0,600-500*e],[0,e,dy]]); r = {}
    if hu is not None:
        hh = cv2.warpAffine(hu*(m>.3),M,(W,H)); ys, xs = np.where(hh>.5); y0 = ys.min(); fr = ys<y0+.35*np.ptp(xs); x0, x1 = np.percentile(xs[fr],[.5,99.5]); w = x1-x0; cx = (x0+x1)/2; ce = (ys<y0+30)&(np.abs(xs-cx)<6); yb = ys[ce].min() if ce.any() else y0
        ho = q.get('hondo'); v = 'c' if k=='hackett' else 'a' if ho is None else min(VAR,key=lambda z: 9 if VAR[z][1] is None else abs(VAR[z][1]-ho))
        r['neck'] = dict(cx=round(float(cx),1),y=round(float(yb-q.get('asoma',.05)*w),1),w=round(float(w*1.04),1),v=v,top=int(y0))
    b, mb = lleva(a,m if hu is None else m*(1-hu),M); r['top'] = guarda(i,*sombra(b,mb,.35)); r['top']['hem'] = int(np.where(lleva(a,m,M)[1][:,600]>.5)[0].max())
    if k == 'acolchado':      # el mismo chaleco, metido bajo la americana
        ah = J.prenda(ent,'hackett'); mh = T.r1(J.ULTIMA['mascara']); hu2 = cv2.resize(J.ULTIMA['hueco'],(1000,1000),interpolation=cv2.INTER_AREA); oh, nh = J.ULTIMA['hombro']; eh = 228/nh; Mh = np.float32([[eh,0,600-500*eh],[0,eh,222-oh*eh]]); gh = cv2.warpAffine(hu2*(mh>.3),Mh,(W,H)); ys, xs = np.where(gh>.5); y0 = ys.min(); fr = ys<y0+.35*np.ptp(xs); x0, x1 = np.percentile(xs[fr],[.5,99.5]); w = x1-x0; cx = (x0+x1)/2
        lim = cv2.erode((cv2.warpAffine(mh,Mh,(W,H))>.5).astype(np.uint8),np.ones((9,9),np.uint8)); ve = np.zeros((H,W),np.float32); cv2.fillPoly(ve,[np.int32([(cx-.60*w,y0-.5*w),(cx+.60*w,y0-.5*w),(cx+.50*w,y0+.25*w),(cx+.03*w,y0+1.45*w),(cx-.03*w,y0+1.45*w),(cx-.50*w,y0+.25*w)])],1,cv2.LINE_AA)
        ori = cv2.GaussianBlur(cv2.morphologyEx(ve,cv2.MORPH_DILATE,np.ones((7,7)))-ve,(0,0),.8); r['mid'] = guarda(f'{i}-mid',*sombra(b*(1-.45*ori)[...,None],mb*lim*(1-cv2.GaussianBlur(ve,(0,0),.8)),.3))
    return i, r
def zapato(k):
    z = Z.prenda(ent,k).astype(np.float32); m = Z.MASC['m']; e = 250/860; M = np.float32([[e,0,600-500*e],[0,e,300]]); z, m = lleva(z,m,M); r = guarda(Z.P[k]['id'],z,m,.9); r['y'] = 0; return Z.P[k]['id'], dict(shoe=r)
def haz(t):
    f, k = t
    try: return globals()[f](k)
    except Exception as x: import traceback; traceback.print_exc(); return k, None
if __name__ == '__main__':
    os.makedirs(sal,exist_ok=True); solo = sys.argv[4:]
    L = [('camisa',k) for k in C.P]+[('pantalon',k) for k in Q.P]+[('prenda',k) for k in J.P if k not in FUERA]+[('zapato',k) for k in Z.P]; L = [t for t in L if not solo or t[1] in solo]
    f = f'{sal}/layers.json'; R = json.load(open(f)) if os.path.exists(f) else {}
    with Pool(2) as p:
        for i, r in p.imap_unordered(haz,L): print(i,'OK' if r else 'FALLO',flush=True); R.update({i:r} if r else {})
    json.dump(dict(sorted(R.items())),open(f,'w'),separators=(',',':'))
