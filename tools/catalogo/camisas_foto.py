# Lleva la foto real de cada camisa (extendida, con percha) a una plantilla simétrica de tienda sobre fondo blanco.
# Uso: python3 camisas_foto.py <carpeta con u_<clave>.png> <salida> [claves...]
import sys, numpy as np, cv2
from scipy.interpolate import RBFInterpolator, LinearNDInterpolator
from camisas_puntos import P
K = 1.6; N = int(1000*K)
ULTIMA = {}
def remuestrea(pts, n):
    p = np.array(pts, float); d = np.r_[0, np.cumsum(np.hypot(*np.diff(p, axis=0).T))]; d /= d[-1]
    if len(p) > 2:
        from scipy.interpolate import PchipInterpolator as C
        return np.c_[C(d, p[:,0])(np.linspace(0,1,n)), C(d, p[:,1])(np.linspace(0,1,n))]
    return np.c_[np.interp(np.linspace(0,1,n), d, p[:,0]), np.interp(np.linspace(0,1,n), d, p[:,1])]

def quita_percha(im, q):
    im = im.copy(); h, w = im.shape[:2]
    for pts, g in q.get('hilo', []):
        m = np.zeros((h,w), np.uint8); cv2.polylines(m, [np.array(pts)], False, 255, g, cv2.LINE_AA)
        im = cv2.inpaint(im, (m>20).astype('uint8'), 5, cv2.INPAINT_TELEA)
    for poly, (dx,dy), k in [q[z] for z in ('madera','barra') if z in q]:
        m = np.zeros((h,w), np.float32); cv2.fillPoly(m, [np.array(poly)], 1); m = cv2.GaussianBlur(m, (0,0), 2.5)[...,None]
        src = cv2.warpAffine(im, np.float32([[1,0,-dx],[0,1,-dy]]), (w,h), flags=cv2.INTER_LINEAR, borderMode=cv2.BORDER_REFLECT)
        im = (im*(1-m) + src*k*m).astype('uint8')
    return im

def sin_fondo(im, q):
    """Todo lo que no es camisa (mármol, percha de fuera) se sustituye por la tela más cercana reflejada."""
    h, w = im.shape[:2]; e = .5; sm = cv2.resize(im, None, fx=e, fy=e, interpolation=cv2.INTER_AREA)
    A = lambda pts: [np.round(np.array(pts,float)*e).astype(int)]
    def zona(polis):
        m = np.zeros(sm.shape[:2], np.uint8)
        for p in polis: cv2.fillPoly(m, A(p), 255)
        return m
    sg = lambda k, z: q[k][z]
    tronco = [sg('pico',0),sg('pico',1),sg('N',1),sg('S',1),sg('A',1),sg('W',1),sg('H',1),sg('Q',1),q['C'],sg('Q',0),sg('H',0),sg('W',0),sg('A',0),sg('S',0),sg('N',0)]
    mang = list(q['so'])+([q['co'],q['ci']] if 'co' in q else [])+list(q['si'])[::-1]
    pol = [tronco, mang]+([q['puno']] if 'puno' in q else [])
    m = zona(pol); k = lambda n: cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(n,n))
    dentro = np.zeros_like(m)
    for p in pol: dentro |= cv2.erode(zona([p]), k(45))
    gc = np.full(m.shape, cv2.GC_PR_FGD, np.uint8); gc[m==0] = cv2.GC_PR_BGD
    fuera = zona(q.get('fuera',[])); dentro[fuera>0] = 0
    gc[cv2.dilate(m,k(61))==0] = cv2.GC_BGD; gc[dentro>0] = cv2.GC_FGD; gc[fuera>0] = cv2.GC_BGD
    cv2.setRNGSeed(1); cv2.grabCut(cv2.cvtColor(sm,cv2.COLOR_BGR2LAB), gc, None, np.zeros((1,65)), np.zeros((1,65)), 5, cv2.GC_INIT_WITH_MASK)
    fg = ((gc==1)|(gc==3)).astype(np.uint8); fg = cv2.morphologyEx(cv2.morphologyEx(fg,cv2.MORPH_OPEN,k(7)),cv2.MORPH_CLOSE,k(9))
    fg |= (dentro>0).astype(np.uint8); fg[fuera>0] = 0; fg = cv2.erode(fg, k(5)); fg = cv2.resize(fg,(w,h),interpolation=cv2.INTER_NEAREST)
    from scipy.ndimage import distance_transform_edt as edt
    idx = edt(fg==0, return_distances=False, return_indices=True); yy, xx = np.mgrid[0:h,0:w]
    my = np.clip(2*idx[0]-yy,0,h-1); mx = np.clip(2*idx[1]-xx,0,w-1)
    malo = fg[my,mx]==0; my[malo] = idx[0][malo]; mx[malo] = idx[1][malo]
    return np.where((fg>0)[...,None], im, im[my,mx]), fg

def iguala(rgb, mask, q, cuello=None):
    """Aplana las sombras grandes de la luz de la ventana y lleva el color medio al de la prenda."""
    lab = cv2.cvtColor(rgb.astype(np.float32)/255, cv2.COLOR_BGR2LAB); m = mask.astype(np.float32)
    L = lab[...,0].copy(); s = 30*K; col = np.array(q['lab'], float)
    bl = lambda ch, w: cv2.GaussianBlur(ch*w,(0,0),s)/(cv2.GaussianBlur(w,(0,0),s)+1e-4)
    l0 = bl(L,m); dl = L-l0; dab = np.hypot(lab[...,1]-bl(lab[...,1],m), lab[...,2]-bl(lab[...,2],m))
    w = m*(.04+np.exp(-(dl/16)**2-(dab/14)**2)); low = bl(L,w); med = np.median(L[mask>.5]); orig = L-low
    # planchado: la mediana guarda los bordes de los pliegues (que luego se aplanan) y deja fuera lo fino: trama, costuras y botones
    def mediana(ch, n=25):
        return cv2.GaussianBlur(cv2.medianBlur(np.clip(ch*2+128,0,255).astype('uint8'), n).astype(np.float32),(0,0),1.2)/2-64
    g = lambda ch, z: cv2.GaussianBlur(ch*m,(0,0),z*K)/(cv2.GaussianBlur(m,(0,0),z*K)+1e-4)
    prot = np.zeros_like(m)
    if cuello is not None:
        cv2.fillPoly(prot,[np.round(np.array(cuello)*K).astype(int)],1); prot = cv2.GaussianBlur(cv2.dilate(prot,np.ones((7,7))),(0,0),2.5*K)
    fuera_ = (m<.5)
    def plancha(ch, kb, kp=.7):
        ch = np.where(fuera_, 0, ch).astype(np.float32); fija = 0
        if q.get('rayas_anchas'):   # las rayas anchas son dibujo, no arruga
            if cuello is None: return ch*.85
            n = int(70*K)|1; fija = cv2.blur(ch*m,(3,n))/(cv2.blur(m,(3,n))+1e-4); fija = fija-g(fija,30); ch = ch-fija
        base = mediana(ch); d = ch-base; d = d-q.get('plancha',.4)*cv2.GaussianBlur(d,(0,0),1.6*K)*(1-prot)
        return fija+d+base*(kb+(kp-kb)*prot)
    fija = 0
    if q.get('rayas_anchas'): n_r = int(60*K)|1; fija = cv2.blur(orig*m,(3,n_r))/(cv2.blur(m,(3,n_r))+1e-4); fija = (fija-g(fija,30))*1.15; orig = orig-fija
    b1 = g(orig,5); b1 = b1*(1-prot)*q.get('arruga',.42)+b1*prot*.7; det = (orig-g(orig,5))*.92+9*np.tanh(b1/9)+fija
    # solo la etiqueta del cuello y el bordado del pecho conservan su contraste y color originales
    caja = np.zeros_like(m)
    for x0,y0,x1,y1 in ([(460,60,537,190)] + ([q['logo']] if 'logo' in q else [])): cv2.rectangle(caja,(int(x0*K),int(y0*K)),(int(x1*K),int(y1*K)),1,-1)
    osc_ = np.clip((-orig-24)/10,0,1)
    if q.get('logo_negro'): osc_[int(200*K):] = np.clip((-orig-42)/8,0,1)[int(200*K):]
    if 'logo' in q and not q.get('logo_negro'): osc_[int(200*K):] = 0
    raro = caja*np.maximum(osc_,np.clip((dab-9)/7,0,1)); raro = cv2.GaussianBlur(cv2.dilate(raro,np.ones((3,3))),(0,0),1)
    if col[0] < 40: raro = caja*np.clip((orig-18)/10,0,1)
    k = q.get('detalle',.85); d2 = np.where(det>0, det*k*.75, det*k); fuerte = raro
    d2 = d2*(1-fuerte)+orig*fuerte
    L2 = col[0] + (low-med)*q.get('sombra',.12) + d2
    lim = 97.; L2 = np.where(L2>90, 90+(lim-90)*(1-np.exp(-(L2-90)/(lim-90))), L2); lab[...,0] = np.clip(L2,0,lim)
    for c in (1,2):
        ch = lab[...,c]; l2 = bl(ch,w); d = ch-l2; lab[...,c] = ((d if q.get('rayas_anchas') else d-g(d,5)+g(d,5)*.25)*(1-raro)+d*raro)*np.maximum(q.get('croma',1.0),raro) + col[c] + (l2-np.median(l2[mask>.5]))*.04
    return np.clip(cv2.cvtColor(lab, cv2.COLOR_LAB2BGR)*255, 0, 255)

def cuerpo(im, q):
    sl, sr = map(np.array, (q['S'][0], q['S'][1])); sl=sl.astype(float); sr=sr.astype(float)
    v = sr-sl; esc = 396/np.hypot(*v); a = np.arctan2(v[1], v[0]); c, s = np.cos(-a)*esc, np.sin(-a)*esc
    R = np.array([[c,-s],[s,c]]); mid = (sl+sr)/2
    T = lambda p: R@(np.array(p,float)-mid) + [500,165]
    src, dst = [], []
    def par(k, x=None, y=None):
        l, r = T(q[k][0]), T(q[k][1]); dx = (r[0]-l[0])/2 if x is None else x; yy = (l[1]+r[1])/2 if y is None else y
        for p, t in ((q[k][0],(500-dx,yy)), (q[k][1],(500+dx,yy))): src.append(p); dst.append(t)
        return dx, yy
    par_ = lambda z: ((T(z[1])[0]-T(z[0])[0])/2, (T(z[0])[1]+T(z[1])[1])/2)
    par('S', 198, 165); n = par('N'); pk = par('pico')
    if 'punta' in q: par('punta')
    yc = T(q['C'])[1]; f = lambda y: 165+(y-165)*(818-165)/(yc-165)
    def lado(k, x):
        y = (f(T(q[k][0])[1])+f(T(q[k][1])[1]))/2; return y
    aA, aW, aH = q.get('anc2',(200,192,203))
    ya = float(np.clip(lado('A',0), 345, 385)); par('A', aA, ya)
    yw = float(np.clip(lado('W',0), 500, 560)); par('W', aW, yw)
    par('H', aH, 758); par('Q', 132*aH/231, 803); src.append(q['C']); dst.append((500,818))
    for p in q['cen']: src.append(p); dst.append((500, f(T(p)[1]) if T(p)[1] > 165 else T(p)[1]))
    for t in (.33,.66):
        for z in (0,1): src.append(tuple(np.array(q['S'][z])*(1-t)+np.array(q['A'][z])*t)); dst.append((500+(198+(aA-198)*t)*(2*z-1), 165+(ya-165)*t))
    st = 8; g = np.arange(0, N+st, st); X, Y = np.meshgrid(g, g)
    mp = RBFInterpolator(np.array(dst,float), np.array(src,float), kernel='thin_plate_spline', smoothing=.5)(np.c_[X.ravel(),Y.ravel()]/K).reshape(*X.shape,2).astype(np.float32)
    big = cv2.resize(mp, (len(g)*st, len(g)*st), interpolation=cv2.INTER_LINEAR)
    M = np.float32([[st*1.0,0,(st-1)/2],[0,st,(st-1)/2]])
    yy, xx = np.mgrid[0:N,0:N].astype(np.float32); big = cv2.remap(mp, xx/st, yy/st, cv2.INTER_LINEAR)
    out = cv2.remap(im, big[...,0], big[...,1], cv2.INTER_AREA if False else cv2.INTER_CUBIC, borderMode=cv2.BORDER_REFLECT)
    dip = q.get('dip',15)*esc
    def bez(a,b,c,n=14): t=np.linspace(0,1,n)[:,None]; return ((1-t)**2*np.array(a)+2*t*(1-t)*np.array(b)+t*t*np.array(c)).tolist()
    der = bez((500+pk[0],pk[1]),(500+(pk[0]+n[0])/2+2,(pk[1]+n[1])/2-1),(500+n[0],n[1]))+bez((500+n[0],n[1]),(500+(n[0]+198)/2,(n[1]+165)/2-5),(698,165))+bez((698,165),(700,(165+ya)/2),(500+aA,ya))+bez((500+aA,ya),(500+aW-5,yw),(500+aH,758),24)
    der += bez((500+aH,758),(500+aH*.84,794),(500+132*aH/231,805))+bez((500+132*aH/231,805),(500+70*aH/231,818),(500,818))
    izq = [(1000-x,y) for x,y in der][::-1]
    top = bez((500-pk[0],pk[1]),(500,pk[1]+2*dip),(500+pk[0],pk[1]))
    mask = np.zeros((N*2,N*2),np.uint8); cv2.fillPoly(mask,[np.round(np.array(der+izq+top)*K*2).astype(int)],255)
    mask = cv2.resize(mask,(N,N),interpolation=cv2.INTER_AREA).astype(np.float32)/255
    if q.get('espejo'):
        x0 = int((500+q['espejo'])*K); fl = out[:,::-1]; w = np.clip((np.arange(N)-x0)/2+.5,0,1)[None,:,None]
        sh = 1-.22*np.exp(-np.clip(np.arange(N)-x0,0,None)/5)[None,:,None]
        yl = (np.arange(N) > (n[1]+ (q.get('esp_y',40)))*K)[:,None,None]
        out = np.where(yl, out*(1-w)+fl*sh*w, out)
    pt = par_(q['punta']) if 'punta' in q else (n[0]-4, n[1]+22); cy = max(T(q['cen'][0])[1], n[1]+14)
    cue = [(500-pk[0],pk[1]),(500-n[0],n[1]),(500-pt[0],pt[1]),(500,cy),(500+pt[0],pt[1]),(500+n[0],n[1]),(500+pk[0],pk[1])]
    return out.astype(np.float32), mask, ya, cue

def volumen(mask, oscuro):
    d = cv2.distanceTransform((mask>.5).astype('uint8'), cv2.DIST_L2, 5)
    return 1-(.10 if not oscuro else .25)*np.exp(-d/(9*K))

# ---- Mangas: se cosen con la tela ya planchada del delantero, con patrón de manga real ----
def curva(pts, n=60):
    from scipy.interpolate import PchipInterpolator as C
    p = np.array(pts, float); d = np.r_[0, np.cumsum(np.hypot(*np.diff(p, axis=0).T))]; t = np.linspace(0, d[-1], n)
    return np.c_[C(d,p[:,0])(t), C(d,p[:,1])(t)]

def tela(c, malla, sx, sy):
    """Pinta la malla (nu,nv,2) tomando de la tela c el punto (sx,sy) de cada nudo."""
    x0, y0 = np.floor(malla.min((0,1))*K).astype(int)-2; x1, y1 = np.ceil(malla.max((0,1))*K).astype(int)+3
    yy, xx = np.mgrid[y0:y1, x0:x1]; f = LinearNDInterpolator(malla.reshape(-1,2)*K, np.stack([sx,sy],-1).reshape(-1,2)*K)
    mp = f(np.c_[xx.ravel(),yy.ravel()]).reshape(*xx.shape,2); ok = ~np.isnan(mp[...,0]); mp = np.nan_to_num(mp).astype(np.float32)
    r = cv2.remap(c, mp[...,0], mp[...,1], cv2.INTER_CUBIC, borderMode=cv2.BORDER_REFLECT)
    img = np.zeros((N,N,3),np.float32); img[y0:y1,x0:x1][ok] = r[ok]; m = np.zeros((N,N),np.uint8); m[y0:y1,x0:x1][ok] = 1
    return img, m

def pega(base, mb, img, m):
    """Añade una pieza encima, con borde suave."""
    a = cv2.GaussianBlur(m.astype(np.float32),(0,0),.8); k3 = np.ones((7,7),np.uint8)
    # extiende el color fuera del borde para que el suavizado no meta negro
    ext = cv2.dilate(img,k3); ext[m>0] = img[m>0]
    return base*(1-a[...,None])+ext*a[...,None], np.maximum(mb,a)

def trazo(sh, pts, fuerza, ancho=1.1, blur=.6, punteado=False):
    """Oscurece (fuerza>0) o aclara a lo largo de una línea, en coordenadas de plantilla."""
    l = np.zeros((N,N),np.float32); p = np.array(pts,float)*K
    if punteado:
        d = np.r_[0,np.cumsum(np.hypot(*np.diff(p,axis=0).T))]; t = np.arange(0,d[-1],4.2*K)
        for z in t:
            q = [(np.interp(w,d,p[:,0]),np.interp(w,d,p[:,1])) for w in (z,z+2.4*K)]
            cv2.line(l,tuple(np.round(np.array(q[0])*16).astype(int)),tuple(np.round(np.array(q[1])*16).astype(int)),1,max(1,round(ancho)),cv2.LINE_AA,4)
    else: cv2.polylines(l,[np.round(p*16).astype(int)],False,1,max(1,round(ancho*K)),cv2.LINE_AA,4)
    sh *= 1-fuerza*(cv2.GaussianBlur(l,(0,0),blur*K) if blur else l)

def boton(img, x, y, col, r=4.6):
    h = col.lstrip('#'); c = np.array([int(h[i:i+2],16) for i in (4,2,0)],float); Z = 16; P_ = (int(x*K*Z),int(y*K*Z))
    for rr, cc in ((r+.9,c*.55),(r,c),(r*.66,c*.9),(r*.58,np.minimum(c*1.04,255))): cv2.circle(img,P_,int(rr*K*Z),cc.tolist(),-1,cv2.LINE_AA,4)
    for dx in (-1.2,1.2):
        for dy in (-1.2,1.2): cv2.circle(img,(int((x+dx)*K*Z),int((y+dy)*K*Z)),int(.62*K*Z),(c*.45).tolist(),-1,cv2.LINE_AA,4)

def mangas(c, q, ya, doblada):
    """Manga derecha de la imagen (la izquierda es su espejo). c: delantero planchado y sin sombrear."""
    ax = 500+q.get('anc2',(200,192,203))[0]; A = np.array([ax, ya]); an_g = np.deg2rad(7.5)
    w = np.array([np.sin(an_g),np.cos(an_g)]); n_ = np.array([np.cos(an_g),-np.sin(an_g)])     # eje de la manga y su perpendicular
    osc = q['lab'][0] < 40; fr = q.get('manga') == 'gemelo'
    largo = 136 if doblada else 378
    dentro = [(ax-34,ya-26), tuple(A-n_*3), tuple(A+w*largo*.5+n_*3), tuple(A+w*largo+n_*(4 if doblada else 9))]
    an = (80,84,85) if doblada else (80,86,80)
    fuera = [(664,172),(696,166),(728,192),(752,246), tuple(A+n_*an[0]+(0,-8)), tuple(A+w*largo*.5+n_*an[1]), tuple(A+w*largo+n_*an[2])]
    O, I = curva(fuera), curva(dentro)
    i0 = int(np.argmax(O[:,0] >= 699)); paso = np.hypot(*(O[20]-O[19]))
    for _ in range(int(70*(9.7/paso)**2)): O[i0:-1] = (O[i0-1:-2]+2*O[i0:-1]+O[i0+1:])/4   # hombro y codo sin esquinas
    nv = 25; v = np.linspace(0,1,nv)
    M = O[:,None]*(1-v)[None,:,None] + I[:,None]*v[None,:,None]
    # el hilo de la tela corre recto a lo largo de la manga: es un giro, no una deformación
    rel = M-A; y = 470+.88*(rel@w); y = np.where(y>672, 1344-y, y); sx = q.get('xtela',362)+(rel@n_-42)*.98; sy = y
    im, m = tela(c, M, sx, sy); mk = np.zeros((N,N),np.float32); base = np.zeros((N,N,3),np.float32); base, mk = pega(base, mk, im, m)
    # volumen de cilindro: luz en el centro-exterior, sombra hacia el cuerpo
    V = np.repeat(v[None,:],len(O),0); gv,_ = tela(np.dstack([np.tile(np.linspace(0,1,N)[None,:],(N,1)).astype(np.float32)]*3), M, V*(N-1)/K, np.full_like(V,500))
    gv = cv2.GaussianBlur(gv[...,0]+(1-m)*.5,(0,0),1.5); k = 1.5 if osc else 1
    sh = (1-k*(.10*np.clip((gv-.55)/.45,0,1)**1.6+.09*np.clip((.22-gv)/.22,0,1)**1.5)).astype(np.float32)
    P2 = lambda u, vv: M[int(np.clip(u,0,1)*(len(O)-1)), int(np.clip(vv,0,1)*(nv-1))]
    # caída natural: unos pocos pliegues muy suaves en codo y sisa
    pl = [((.30,.98),(.36,.62),.10),((.36,1.),(.44,.55),.07)] + ([] if doblada else [((.60,.98),(.66,.55),.09),((.66,.99),(.75,.60),.07),((.62,.03),(.68,.35),.05)])
    for p0,p1,f in pl: trazo(sh,[P2(*p0),P2((p0[0]+p1[0])/2+.012,(p0[1]+p1[1])/2),P2(*p1)],f*k,5,4)
    bc = q.get('boton', '#17191d' if osc else '#efe9da'); st = .20 if not osc else -.28
    fin_o, fin_i = np.array(O[-1]), np.array(I[-1]); ej = w; an2 = np.hypot(*(fin_o-fin_i))
    G = lambda s_, v_, e=0: fin_o+(fin_i-fin_o)*v_ + ej*s_ - n_*e*(v_-.5)*2
    def banda(s0, s1, e0, e1, comba0, comba1, x0, clar=1.):
        """Pieza de puño: hilo girado 90 grados, bordes ligeramente curvos."""
        ss = np.linspace(0,1,14); B = np.zeros((14,nv,2))
        for i,t in enumerate(ss):
            for j,vv in enumerate(v): B[i,j] = G(s0+(s1-s0)*t+(comba0*(1-t)+comba1*t)*(1-(2*vv-1)**2), vv, e0*(1-t)+e1*t)
        S,V_ = np.meshgrid(ss,v,indexing='ij'); im, m = tela(c, B, x0+S*(s1-s0), 400+V_*an2)
        vol = 1-k*(.11*np.clip((V_-.6)/.4,0,1)**1.5+.10*np.clip((.2-V_)/.2,0,1)**1.5)
        g,_ = tela(np.dstack([np.tile(np.linspace(0,1,N)[None,:],(N,1)).astype(np.float32)]*3), B, vol*(N-1)/K, np.full_like(vol,500))
        return np.clip(im*g*clar,0,255), m, B
    base *= sh[...,None]
    def aplica(img, f):
        z = np.ones((N,N),np.float32); f(z); return np.clip(img*z[...,None],0,255)
    if doblada:
        # interior oscuro de la boca de la manga
        boca = np.array([G(46+9*np.sin(t), .5-.5*np.cos(t), 4) for t in np.linspace(0,np.pi,30)]+[G(40,1,4),G(40,0,4)])
        mm = np.zeros((N,N),np.uint8); cv2.fillPoly(mm,[np.round(boca*K).astype(int)],1)
        h = q.get('forro'); colr = np.array([int(h[i:i+2],16) for i in (5,3,1)],np.float32) if h else c[int(430*K):int(520*K),int(350*K):int(440*K)].reshape(-1,3).mean(0)
        base, mk = pega(base, mk, np.tile((colr*.66)[None,None].astype(np.float32),(N,N,1)), mm)
        im, m, B1 = banda(-4,46,3,4.5,3,5,340, 1.0 if osc else .985); base, mk = pega(base, mk, im, m)
        L = lambda t, B=B1: [B[int(t*13),j] for j in range(nv)]
        def f(z):
            up = [p-ej*1.2 for p in L(0)]; trazo(z,up,.30*k,1.6,1.4); trazo(z,[p-ej*5 for p in L(0)],.10*k,6,4)
            trazo(z,L(.47),.24*k,1.,.5); trazo(z,[p+ej*1.6 for p in L(.47)],-.06,1.4,.8); trazo(z,[p-ej*3 for p in L(.47)],.07*k,4,2.5)
            trazo(z,[p-ej*3.5 for p in L(1)],st*.7,1,0,True)
            for a_,b_ in (((-1,.78),(18,.70)),((25,.30),(42,.36))): trazo(z,[G(*a_),G(*b_)],.06*k,3,2)
        base = aplica(base, f)
    else:
        lc = 66 if fr else 50
        im, m, B1 = banda(-1,lc,-1.5,-1.5,0,1.5,352); base, mk = pega(base, mk, im, m)
        L = lambda t: [B1[int(round(t*13)),j] for j in range(nv)]
        def f(z):
            trazo(z,L(0),.30*k,1.1,.5); trazo(z,[p-ej*3 for p in L(0)],.08*k,4,2.5)
            for t in (.10,.92): trazo(z,L(t),st,1,0,True)
            for vv in (.46,.56,.66): trazo(z,[G(-1,vv),G(-26,vv-.012)],.11*k,1.8,1.3)      # tablitas junto al puño
            vb = .30; trazo(z,[G(0,vb),G(lc-7,vb),G(lc,vb-.05)],.22*k,1,.5)                    # solapa del puño
            for vv in (.155,.30): trazo(z,[G(-1,vv),G(-88,vv)],.17*k,.9,.45)                   # tapeta de la manga
            trazo(z,[G(-88,.155),G(-97,.2275),G(-88,.30)],.17*k,.9,.45)
            for vv in (.18,.275): trazo(z,[G(-4,vv),G(-86,vv)],st*.7,1,0,True)
        base = aplica(base, f)
        if not fr: boton(base,*G(lc*.52,.215),bc)
        else:
            z = np.ones((N,N),np.float32)
            for vv in (.16,.40): trazo(z,[G(lc*.45,vv),G(lc*.60,vv)],.4,1.2,.4)
            base = np.clip(base*z[...,None],0,255)
        boton(base,*G(-46,.2275),bc,3.6)
    return base, mk

def camisa(im, q, doblada=False, _cache={}):
    key = q['id']
    if key not in _cache:
        _cache.clear(); im = quita_percha(im, q); im, _ = sin_fondo(im, q); c, mc, ya, cue = cuerpo(im, q)
        _cache[key] = (iguala(c, mc, q, cue), mc, ya)
    c, mc, ya = _cache[key]; osc = q['lab'][0] < 40
    s, ms = mangas(c.astype(np.float32), q, ya, doblada)
    # el delantero se corta por la costura de la sisa
    ax = 500+q.get('anc2',(200,192,203))[0]; yy, xx = np.mgrid[0:N,0:N]/K; sis = curva([(697,140),(697,160),(686,225),(681,290),(686,ya-28),(ax,ya)],80); o = np.argsort(sis[:,1])
    lim = np.interp(yy[:,0],sis[o,1],sis[o,0],left=697,right=999); zona = (yy[:,0]>142)&(yy[:,0]<ya)
    rec = np.clip((lim[:,None]-xx)*K+.5,0,1); rec = np.where(zona[:,None],rec,1); rec = np.minimum(rec,rec[:,::-1]); mc = mc*rec
    c = c*volumen(mc,osc)[...,None]; z = np.ones((N,N),np.float32); kk = 1.5 if osc else 1
    trazo(z,sis-[3.6,0],.16 if not osc else -.25,1,0,True); z = z*z[:,::-1]; c = np.clip(c*z[...,None],0,255)
    des = np.float32([[1,0,0],[0,1,28*K]]); mv = lambda t: cv2.warpAffine(t, des, (N,N)); c,mc,s,ms = map(mv,(c,mc,s,ms)); s2, ms2 = s[:,::-1], ms[:,::-1]
    tot = np.clip(np.maximum(mc,np.maximum(ms,ms2)),0,1)
    ULTIMA['mascara'] = tot.copy()      # silueta, para montar conjuntos
    bg = np.full((N,N,3),255,np.float32); sh = cv2.GaussianBlur(np.roll(tot,int(7*K),0),(0,0),9*K); bg -= (sh*34)[...,None]
    for l, m in ((s,ms),(s2,ms2)): bg = bg*(1-m[...,None])+l*m[...,None]
    somb = cv2.GaussianBlur(mc,(0,0),2.2*K)*np.maximum(ms,ms2); bg *= (1-.26*kk*somb)[...,None]
    mc2 = cv2.GaussianBlur(mc,(0,0),.8)[...,None]; bg = bg*(1-mc2)+c*mc2
    o = cv2.resize(np.clip(bg,0,255).astype('uint8'),(1000,1000),interpolation=cv2.INTER_AREA)
    return cv2.addWeighted(o,1.2,cv2.GaussianBlur(o,(0,0),1.2),-.2,0)

if __name__ == '__main__':
    ent, sal = sys.argv[1:3]
    for k in (sys.argv[3:] or P):
        im = cv2.imread(f'{ent}/u_{k}.png')
        for suf, dob in (('',False),('-doblada',True)): cv2.imwrite(f"{sal}/{P[k]['id']}{suf}.png", camisa(im, P[k], dob))
        print(k, flush=True)
