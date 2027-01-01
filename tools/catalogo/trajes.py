# Conjunto por capas: camisa + pantalón + prenda de encima. El cuello se dibuja con la tela real de la camisa y a la medida del escote:
# puntas por dentro y el borde asomando un poco por detrás. Uso: python3 trajes.py <fotos> <catálogo> <salida.png> <camisa> <pantalon> <encima> [cerrado]
import sys, cv2, numpy as np
import camisas_foto as C, pantalones_foto as Q, chaquetas_foto as J
H, W, DX = 1800, 1200, 100
r1 = lambda m: cv2.GaussianBlur(cv2.erode(cv2.resize(m,(1000,1000),interpolation=cv2.INTER_AREA),np.ones((2,2))),(0,0),.6)

def pon(o, img, m, M, f):
    im = cv2.warpAffine(img,M,(W,H),flags=cv2.INTER_LINEAR,borderValue=(255,)*3); mm = cv2.warpAffine(m,M,(W,H)); sh = cv2.GaussianBlur(np.roll(mm,7,0),(0,0),8); o = o*(1-f*sh)[...,None]; return o*(1-mm[...,None])+im*mm[...,None]

def cuello(o, foto, cx, y0, w, cerrado, hondo=None):
    """Cuello de camisa de ancho w con el borde de atrás en y0."""
    E = 4; n = int(w*2.2*E); oy = int(.3*w*E); alto = int(w*3.9*E); P = lambda p: np.round(np.array([(n/2+x*w*E, oy+y*w*E) for x,y in p])).astype(int)
    t = foto[470:690,365:455].astype(np.float32); t = t-cv2.GaussianBlur(t,(0,0),5)+np.median(t.reshape(-1,3),0); t = cv2.resize(t,None,fx=E*1.05,fy=E*1.05,interpolation=cv2.INTER_CUBIC)
    t = np.vstack([np.hstack([t,t[:,::-1]])]*1); t = np.vstack([t,t[::-1]]); ry, rx = int(np.ceil(alto*1.6/t.shape[0])), int(np.ceil(n*1.6/t.shape[1])); g = np.tile(t,(ry,rx,1))
    def tela(an): M = cv2.getRotationMatrix2D((g.shape[1]/2,g.shape[0]/2),an,1); M[:,2] += (n/2-g.shape[1]/2,alto/2-g.shape[0]/2); return cv2.warpAffine(g,M,(n,alto),borderMode=cv2.BORDER_REFLECT)
    im = np.zeros((alto,n,3),np.float32); al = np.zeros((alto,n),np.float32); b = lambda a, s: cv2.GaussianBlur(a,(0,0),s*E)
    def masc(p): m = np.zeros((alto,n),np.float32); cv2.fillPoly(m,[P(p)],1,cv2.LINE_AA); return m
    def capa(m, tx, luz=1., som=.0):
        nonlocal im, al
        if som: im = im*(1-som*b(np.roll(m,int(.018*w*E),0),.022*w))[...,None]
        im = im*(1-m[...,None])+tx*(luz if np.isscalar(luz) else luz[...,None])*m[...,None]; al = np.maximum(al,m)
    def linea(p, f, a=1.): z = np.zeros((alto,n),np.float32); cv2.polylines(z,[P(p)],False,1,max(1,int(a*E*.8)),cv2.LINE_AA); nonlocal_im(z,f)
    def nonlocal_im(z, f):
        nonlocal im
        im = im*(1-f*b(z,.35))[...,None]
    c = lambda p, k=40: C.curva(p,k).tolist(); yy = (np.mgrid[0:alto,0:n][0]-oy)/(w*E); xx = (np.mgrid[0:alto,0:n][1]-n/2)/(w*E)
    v, pu, bx = (.56,(-.27,.97),.012) if cerrado else (.74,(-.33,.98),.055)
    if hondo: v, pu = hondo, (-.31,hondo+.33)      # escote corto: el cuello sube para que se vean las palas
    # por dentro: espalda de la camisa y tirilla de atrás
    capa(masc(c([(-.47,.03),(-.25,-.035),(0,-.05),(.25,-.035),(.47,.03)])+[(.45,.9),(-.45,.9)]),tela(0),np.clip(.93-.26*np.clip(yy/.7,0,1)-.10*(np.abs(xx)/.45)**3,.5,1))
    linea(c([(-.42,.20),(0,.135),(.42,.20)]),.28); linea(c([(-.42,.225),(0,.16),(.42,.225)]),.10,2)
    # delantero, tapeta y botones
    capa(masc([(-.46,.18),(-.2,.5),(0,v),(.2,.5),(.46,.18),(.8,.4),(.8,3.6),(-.8,3.6)]),tela(0),np.clip(1-.10*(np.abs(xx)/.6)**2,.7,1),.35)
    linea([(.085,v-.1),(.085,3.6)],.30); linea([(.10,v-.1),(.10,3.6)],.10,3); linea([(-.07,v+.06),(-.07,3.6)],.14); linea([(.065,v-.06),(.065,3.6)],.12)
    for y in ([v+.07] if cerrado else [v+.17])+[v+.62,v+1.07,v+1.52,v+1.97]:
        for rr,f in ((.034,-.0),): z = np.zeros((alto,n),np.float32); cv2.circle(z,tuple(P([(.005,y)])[0]),int(rr*w*E),1,-1,cv2.LINE_AA); im = im*(1-.35*b(np.roll(z,int(.012*w*E),0),.012*w))[...,None]; im = im*(1-z[...,None])+np.float32([232,236,238])*z[...,None]
        z = np.zeros((alto,n),np.float32); cv2.circle(z,tuple(P([(.005,y)])[0]),int(.024*w*E),1,max(1,int(.006*w*E)),cv2.LINE_AA); [cv2.circle(z,tuple(P([(.005+a,y+d)])[0]),max(1,int(.005*w*E)),1,-1,cv2.LINE_AA) for a in (-.008,.008) for d in (-.008,.008)]; nonlocal_im(z,.45)
    # palas
    for s in (1,-1):
        R = lambda p: [(s*x,y) for x,y in p]
        do = c([(-.47,.0),(-.415,.16),(-.28,.36),(-bx,v-.07)]); ex = c([pu,(-.50,.66),(-.62,.36),(-.56,.10),(-.47,.0)])
        m = masc(R(do+[(-bx-.005,v-.03),pu]+ex)); borde = np.clip(b(m,.03*w)*2-1,0,1)
        capa(m,tela(-24*s),np.clip(.93+.07*borde+.03*np.clip((.35-yy)/.35,0,1),0,1.04),.45)
        d = cv2.distanceTransform((m>.5).astype(np.uint8),cv2.DIST_L2,5)/(w*E); nonlocal_im(((np.abs(d-.032)<.0035)&(yy>.12)).astype(np.float32)*m,.16); nonlocal_im(((d<.006)&(d>0)).astype(np.float32),.16)
    a = cv2.resize(al,(n//E,alto//E),interpolation=cv2.INTER_AREA); i = cv2.resize(im,(n//E,alto//E),interpolation=cv2.INTER_AREA)/np.maximum(a,.05)[...,None]; x0, yt = int(round(cx-n/E/2)), int(round(y0-oy/E)); hh, ww = a.shape
    z = o[yt:yt+hh,x0:x0+ww]; o[yt:yt+hh,x0:x0+ww] = z*(1-a[...,None])+np.clip(i,0,255)*a[...,None]; return o

def capa_de(ent, j):
    a = J.prenda(ent,j).astype(np.float32); hu = cv2.resize(J.ULTIMA['hueco'],(1000,1000),interpolation=cv2.INTER_AREA); ma = r1(J.ULTIMA['mascara']); oy, an = J.ULTIMA['hombro']; e = 228/an; return a, ma*(1-hu), np.float32([[e,0,500-500*e+DX],[0,e,222-oy*e]])

def monta(ent, cat, k, p, j, cerrado=False, medio=None, mangas=False):
    foto = cv2.imread(f"{cat}/{C.P[k]['id']}.png"); t = Q.prenda(cv2.imread(f'{ent}/u_{p}.png'),Q.P[p]).astype(np.float32); mt = r1(Q.ULTIMA['mascara'])
    a = J.prenda(ent,j).astype(np.float32); hu = cv2.resize(J.ULTIMA['hueco'],(1000,1000),interpolation=cv2.INTER_AREA); ma = r1(J.ULTIMA['mascara']); oy, an = J.ULTIMA['hombro']
    e = 228/an; M = np.float32([[e,0,500-500*e+DX],[0,e,222-oy*e]]); hh = cv2.warpAffine(hu*(ma>.3),M,(W,H)); ys, xs = np.where(hh>.5); y0 = ys.min(); fr = ys<y0+.35*(xs.max()-xs.min()); x0, x1 = np.percentile(xs[fr],[.5,99.5]); w = (x1-x0)
    o = cuello(np.full((H,W,3),255,np.float32),foto,(x0+x1)/2,np.median(ys[(ys<y0+30)&(np.abs(xs-(x0+x1)/2)<6)].min() if ((ys<y0+30)&(np.abs(xs-(x0+x1)/2)<6)).any() else y0)-J.P[j].get('asoma',.05)*w,w*1.04,cerrado,J.P[j].get('hondo'))
    if mangas:      # prenda sin mangas: debajo va la camisa entera, por dentro del pantalón
        s = C.camisa(cv2.imread(f'{ent}/u_{k}.png'),C.P[k],False).astype(np.float32); ms = r1(C.ULTIMA['mascara']); gy, gx = np.mgrid[0:1000,0:1000]; ms = ms*(1-((np.abs(gx-500)<225)&(gy>600))); cu = o.copy(); mc = (cu.min(2)<250).astype(np.float32)*0; f = 1.06; o2 = pon(np.full((H,W,3),255,np.float32),s,ms,np.float32([[f,0,500-500*f+DX],[0,f,228-165*f]]),.1)
        zz = cv2.GaussianBlur(hh,(0,0),1.2)[...,None]; yy = int(y0); o2[:yy+4] = np.minimum(cu[:yy+4],255); o = o2*(1-zz)+cu*zz
    if medio: b, mb, Mb = capa_de(ent,medio); lim = cv2.erode((cv2.warpAffine(ma,M,(W,H))>.5).astype(np.uint8),np.ones((9,9),np.uint8)).astype(np.float32); b2 = cv2.warpAffine(b,Mb,(W,H),borderValue=(255,)*3); cx = (x0+x1)/2; ve = np.zeros((H,W),np.float32); cv2.fillPoly(ve,[np.int32([(cx-.60*w,y0-.5*w),(cx+.60*w,y0-.5*w),(cx+.50*w,y0+.25*w),(cx+.03*w,y0+1.45*w),(cx-.03*w,y0+1.45*w),(cx-.50*w,y0+.25*w)])],1,cv2.LINE_AA); m2 = cv2.warpAffine(mb,Mb,(W,H))*lim*(1-cv2.GaussianBlur(ve,(0,0),.8)); ori = cv2.GaussianBlur(cv2.morphologyEx(ve,cv2.MORPH_DILATE,np.ones((7,7)))-ve,(0,0),.8); b2 = b2*(1-.45*ori)[...,None]; o = pon(o,b2,m2,np.float32([[1,0,0],[0,1,0]]),.3)
    e2 = 1.14; o = pon(o,t,mt,np.float32([[e2,0,500-500*e2+DX],[0,e2,690-78*e2]]),.15); return np.clip(pon(o,a,ma*(1-hu),M,.35),0,255).astype(np.uint8)

def deporte(ent, sup, inf):
    """Camiseta por fuera sobre pantalón de deporte, con la cintura a la medida de la camiseta."""
    a = J.prenda(ent,sup).astype(np.float32); ma = r1(J.ULTIMA['mascara']); an = 2*J.ULTIMA['hombro'][1]
    if inf in J.P: t = J.prenda(ent,inf).astype(np.float32); mt = r1(J.ULTIMA['mascara'])
    else: t = Q.prenda(cv2.imread(f'{ent}/u_{inf}.png'),Q.P[inf]).astype(np.float32); mt = r1(Q.ULTIMA['mascara'])
    k = .72*574/an; ys, xs = np.where(mt>.5); yt = ys.min(); fila = xs[(ys>yt+30)&(ys<yt+45)]; e = min(.80*an*k/np.ptp(fila),1.28*an*k/np.ptp(xs)); cx = (fila.min()+fila.max())/2; bajo = np.where(ma[:,500]>.5)[0].max()*k
    o = pon(np.full((H,W,3),255,np.float32),t,mt,np.float32([[e,0,W/2-cx*e],[0,e,60+bajo-52-yt*e]]),0); o = pon(o,a,ma,np.float32([[k,0,W/2-500*k],[0,k,60]]),.35); yy = np.where(o.min((1,2))<235)[0]; return np.clip(o,0,255).astype(np.uint8)[:min(H,yy.max()+50)]

def calza(o, foto, ancho=250):
    """Añade la zapatilla (imagen del catálogo) debajo del pantalón, a su tamaño real respecto a la ropa."""
    z = cv2.imread(foto)[240:760]; z = cv2.resize(z,None,fx=ancho/860,fy=ancho/860,interpolation=cv2.INTER_AREA).astype(np.float32); osc = o.min(2)<200; f = np.where(osc.any(1))[0].max(); xs = np.where(osc[f-60:f-10].any(0))[0]; cx = (xs.min()+xs.max())//2
    y = f+14; x = cx-z.shape[1]//2; r = np.full((y+z.shape[0]+20,o.shape[1],3),255,np.float32); n = min(len(o),len(r)); r[:n] = o[:n]; r[y:y+z.shape[0],x:x+z.shape[1]] = np.minimum(r[y:y+z.shape[0],x:x+z.shape[1]],z); return r.astype(np.uint8)

def suelto(ent, p, j):
    """Sudadera o jersey cerrado sobre pantalón, sin camisa a la vista."""
    t = Q.prenda(cv2.imread(f'{ent}/u_{p}.png'),Q.P[p]).astype(np.float32); mt = r1(Q.ULTIMA['mascara']); a = J.prenda(ent,j).astype(np.float32); ma = r1(J.ULTIMA['mascara']); oy, an = J.ULTIMA['hombro']; e = 228/an; e2 = 1.14; ys = np.where(ma[:,500]>.5)[0]
    oy2 = max(222,40+(oy-ys.min())*e); bajo = oy2+(ys.max()-oy)*e; o = pon(np.full((H,W,3),255,np.float32),t,mt,np.float32([[e2,0,500-500*e2+DX],[0,e2,min(690,bajo-60)-78*e2]]),0); return np.clip(pon(o,a,ma,np.float32([[e,0,500-500*e+DX],[0,e,oy2-oy*e]]),.35),0,255).astype(np.uint8)

if __name__ == '__main__':
    if sys.argv[1] == 'deporte': cv2.imwrite(sys.argv[3],deporte(sys.argv[2],*sys.argv[4:6])); sys.exit()
    ent, cat, sal, k, p, j = sys.argv[1:7]; cv2.imwrite(sal,monta(ent,cat,k,p,j,len(sys.argv)>7))
