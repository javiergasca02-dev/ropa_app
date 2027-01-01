# Chaquetas, abrigos y chalecos: endereza y hace simétrico el cuerpo real de la foto, deja caer las mangas y pone fondo blanco.
# Uso: python3 chaquetas_foto.py <carpeta con u_<clave>.png> <salida> [claves...]
import sys, numpy as np, cv2
from scipy.interpolate import RBFInterpolator
from scipy.ndimage import distance_transform_edt as edt
from camisas_foto import K, N, curva, tela, pega, trazo, volumen, boton
from chaquetas_puntos import P
ULTIMA = {}
ar = lambda p: np.array(p, float)

def recorta(im, q):
    """Silueta del cuerpo: contorno marcado, afinado con el color salvo en las sisas (ahí manda la costura)."""
    h, w = im.shape[:2]; pol = q['contorno'] if 'contorno' in q else q['cab']+q['sd']+q['ld']+q['bajo']+q['li'][::-1]+q['si'][::-1]
    m = np.zeros((h,w),np.uint8); cv2.fillPoly(m,[np.round(ar(pol)).astype(int)],255); m = (cv2.GaussianBlur(m,(0,0),5)>127).astype(np.uint8)
    if q.get('poli'): return cv2.erode(m,np.ones((2*q.get('mete',0)+1,)*2,np.uint8))      # contorno marcado a mano tal cual
    e = .5; s = cv2.resize(im,None,fx=e,fy=e,interpolation=cv2.INTER_AREA); ms = cv2.resize(m,None,fx=e,fy=e,interpolation=cv2.INTER_NEAREST)
    k = lambda n: cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(n,n)); gc = np.where(ms>0,3,2).astype(np.uint8)
    gc[cv2.erode(ms,k(25),borderValue=1)>0] = 1; gc[cv2.dilate(ms,k(21))==0] = 0
    cv2.setRNGSeed(1); cv2.grabCut(cv2.cvtColor(s,cv2.COLOR_BGR2LAB),gc,None,np.zeros((1,65)),np.zeros((1,65)),4,cv2.GC_INIT_WITH_MASK)
    f = ((gc==1)|(gc==3)).astype(np.uint8); f = cv2.morphologyEx(cv2.morphologyEx(f,cv2.MORPH_CLOSE,k(11)),cv2.MORPH_OPEN,k(15))
    n, lb, st, _ = cv2.connectedComponentsWithStats(f); f = (lb==1+np.argmax(st[1:,4])).astype(np.uint8)
    f = cv2.resize(f*255,(w,h),interpolation=cv2.INTER_LINEAR); f = (cv2.GaussianBlur(f,(0,0),9)>127).astype(np.uint8)
    z = np.zeros((h,w),np.uint8)
    for c in (q.get('sd',[]),q.get('si',[])) if 'contorno' not in q else (): cv2.polylines(z,[np.round(ar(c)).astype(int)],False,1,70)
    f = np.where(z>0,m,f).astype(np.uint8); return cv2.erode(f,np.ones((2*q.get('mete',0)+1,)*2,np.uint8),borderValue=1)

def rellena(im, m):
    """Fuera de la prenda se repite la tela más cercana: así los bordes no arrastran mesa."""
    d = cv2.erode(m,np.ones((9,9),np.uint8),borderValue=1); i = edt(d==0,return_distances=False,return_indices=True); return im[i[0],i[1]]

def medidas(q):
    sl, sr, al, a_ = ar(q['si'][0]), ar(q['cab'][-1]), ar(q['li'][0]), ar(q['ld'][0]); e = 205/((a_[0]-al[0])/2); cx = (sl[0]+sr[0])/2; y0 = (sl[1]+sr[1])/2
    return e, cx, y0

def puntos(q):
    """Puntos de la foto y su sitio en la plantilla (centro 0, hombro y=0, sisa a 205)."""
    if 'mapa' in q:        # prenda entera con sus mangas reales: cada punto lleva su sitio
        s_, d_ = ar([p[:2] for p in q['mapa']]), ar([p[2:] for p in q['mapa']]); return s_, d_, (0,0), (0,0), np.ptp(d_[:,0])/np.ptp(s_[:,0]), 0, 1
    e, cx, y0 = medidas(q); ky = q.get('ky',1.1); hk = q.get('hk',1.); sk = q.get('sk',1.); src, dst = [], []
    def par(l, r, f=1.):
        dx = (r[0]-l[0])/2*e*f; y = ((l[1]+r[1])/2-y0)*e*ky
        for p, t in ((l,(-dx,y)),(r,(dx,y))): src.append(p); dst.append(t)
        return dx, y
    S = par(q['si'][0],q['cab'][-1],sk); par(*q['N'],q.get('nk',sk)); A = par(q['li'][0],q['ld'][0])
    for t in (.33,.66): par(curva(q['li'],100)[int(t*99)],curva(q['ld'],100)[int(t*99)],1+(hk-1)*t)
    par(q['li'][-1],q['ld'][-1],hk)
    i, d = curva(q['si'],50)[25], curva(q['sd'],50)[25]; par(i,d,sk)
    for p in q['cen']: src.append(p[:2]); dst.append((p[2] if len(p)>2 else 0,(p[1]-y0)*e*ky))
    for x, y, dx, dy in q.get('fijos',[]): src.append((x,y)); dst.append((dx,dy))      # puntos con destino a mano (bajos y tiro de un pantalón corto)
    return ar(src), ar(dst), S, A, e, y0, ky

def luz(o, mk, vivo, q, det=None):
    lab = cv2.cvtColor(np.clip(o,0,255).astype(np.float32)/255,cv2.COLOR_BGR2LAB); col = q['lab']; w = mk*(1-vivo)+1e-3*mk
    g = lambda c, s, ww=w: cv2.GaussianBlur(c*ww,(0,0),s*K)/(cv2.GaussianBlur(ww,(0,0),s*K)+1e-5)
    L = lab[...,0]; low = g(L,28); d = L-low; b = g(d,4.5); esc = float(np.clip(col[0]/60,.5,1)); med = np.median(L[(mk>.5)&(vivo<.5)])
    if det is not None:
        dab = np.hypot(lab[...,1]-g(lab[...,1],12),lab[...,2]-g(lab[...,2],12)); dl = L-g(L,12)
        p_ = det*np.clip(np.maximum((dab-q.get('dab',8))/6,(np.abs(dl)-q.get('dlu',20))/10),0,1)
        if 'detabs' in q: p_ = det*np.clip((dl-q['detabs'])/6,0,1)*np.clip((L-63)/8,0,1)      # letras claras: más luz que la tela de alrededor
        vivo = np.maximum(vivo,cv2.GaussianBlur(cv2.dilate(p_.astype(np.float32),np.ones((3,3))),(0,0),.9))
    out = col[0]+(low-med)*q.get('sombra',.14)+15*esc*np.tanh((d-b)*q.get('fino',.85)/(15*esc))+q.get('amp',13)*esc*np.tanh(b*q.get('arruga',.5)/(13*esc))
    r = lab.copy(); r[...,0] = np.where(out>92,92+5*np.tanh((out-92)/5),out)
    for c in (1,2): z = lab[...,c]; r[...,c] = col[c]+(z-g(z,4.5))*.25
    # lo que no es la tela principal (cuello de pana, forro, parches, logos) conserva su color
    lv = L+(q.get('vivo_l',0)); r = r*(1-vivo[...,None])+np.dstack([lv,lab[...,1]*q.get('vivo_c',.95),lab[...,2]*q.get('vivo_c',.95)])*vivo[...,None]
    r[...,0] = np.clip(r[...,0],3,97); return np.clip(cv2.cvtColor(r.astype(np.float32),cv2.COLOR_LAB2BGR)*255,0,255)

def manga_malla(q, S, A, u, org, lado, fuente):
    """Malla origen/destino de una manga; 'fuente' son los contornos exterior e interior en su foto."""
    so, si, e = fuente; n = 70; Ls = q.get('largo',372); an = np.deg2rad(q.get('ang',9)); w = ar([np.sin(an),np.cos(an)]); nn = ar([np.cos(an),-np.sin(an)])
    s, a = ar(S), ar(A); wa, wb = q.get('am',(80,62)); O0 = a+nn*wa; sg = 1 if lado=='d' else -1
    do = [s+(-q.get('ins',32),3), s+(-1,-4), s+((O0[0]-s[0])*.42,(O0[1]-s[1])*.27), s+((O0[0]-s[0])*.78,(O0[1]-s[1])*.62), O0+(0,4), a+w*Ls*.5+nn*(wa*.6+wb*.45), a+w*Ls+nn*wb]
    di = [a+(-q.get('ins',32)-2,-q.get('ins',32)+2), a+nn*-2, a+w*Ls*.25+nn*1, a+w*Ls*.55+nn*3, a+w*Ls+nn*5]
    fo = [ar(so[0])+ar((-q.get('ins',32)*sg,7))/e]+[ar(p) for p in so]; fi = [ar(si[0])+ar((-(q.get('ins',32)-2)*sg,-q.get('ins',32)+6))/e]+[ar(p) for p in si]
    v = np.linspace(0,1,24)[None,:,None]; m = .05; vs = m+(1-2*m)*v
    if q.get('tira'):      # manga hecha con una tira del propio cuerpo: se entra por arriba y se mete bajo la axila
        fo[0] = fo[1]-ar((0,90)); fi[0] = fi[1]-ar((0,90)); di[1] = a+ar((-q['tira'],0)); di[2] = a+w*Ls*.25-nn*q['tira']*.35
    if 'axila' in q: di[1] = a+ar((-q['axila'],0)); di[2] = a+w*Ls*.25-nn*q['axila']*.3
    f1, f2, d1, d2 = curva(fo,n), curva(fi,n), curva(do,n), curva(di,n)
    return f1[:,None]*(1-vs)+f2[:,None]*vs, (d1[:,None]*(1-v)+d2[:,None]*v)*u+org, w, nn

def prenda(ent, k):
    q = P[k]; im = cv2.imread(f'{ent}/u_{k}.png'); h, w = im.shape[:2]; m = recorta(im,q); fu = rellena(im,m)
    src, dst, S, A, e, y0, ky = puntos(q)
    if 'mapa' in q: top, bot = dst[:,1].min()-q.get('sube',22), dst[:,1].max()
    else: cab = ar(q['cab']); top = (cab[:,1].min()-y0)*e*ky; bot = (ar(q['bajo']+[q['ld'][-1]])[:,1].max()-y0)*e*ky
    an = q['an'] if 'an' in q else 205+(0 if q.get('chaleco') else q.get('am',(80,62))[0]+75); u = min(880/(bot-top), 455/an); org = ar([500, 60+(880-(bot-top)*u)/2-top*u])
    st = 8; g = np.arange(0,N+st,st); X, Y = np.meshgrid(g,g)
    mp = RBFInterpolator(dst*u+org,src,kernel='thin_plate_spline',smoothing=.5)(np.c_[X.ravel(),Y.ravel()]/K).reshape(*X.shape,2).astype(np.float32)
    yy, xx = np.mgrid[0:N,0:N].astype(np.float32); big = cv2.remap(mp,xx/st,yy/st,cv2.INTER_LINEAR); rm = lambda a, b=cv2.BORDER_REPLICATE: cv2.remap(a,big[...,0],big[...,1],cv2.INTER_LINEAR,borderMode=b)
    if 'naranja' in q:     # la foto quema el naranja: se le devuelve su tono, salvo en escudos y banderas
        l_ = cv2.cvtColor(im.astype(np.float32)/255,cv2.COLOR_BGR2LAB); hu = np.degrees(np.arctan2(l_[...,2],l_[...,1])); ch = np.hypot(l_[...,1],l_[...,2]); z_ = (np.clip((ch-16)/8,0,1)*((hu>35)&(hu<118))).astype(np.float32)
        for a,b,c_,d_ in q['naranja_no']: z_[b:d_,a:c_] = 0
        z_ = cv2.GaussianBlur(z_,(0,0),1.2)[...,None]; t_ = q['naranja']; n_ = np.dstack([t_[0]+(l_[...,0]-78)*.25,np.full((h,w),t_[1]),np.full((h,w),t_[2])]).astype(np.float32); im = np.clip(cv2.cvtColor((l_*(1-z_)+n_*z_).astype(np.float32),cv2.COLOR_LAB2BGR)*255,0,255).astype(np.uint8); fu = rellena(im,m)
    sig = max(.6,.35/(e*u)/K); c = rm(cv2.GaussianBlur(fu,(0,0),sig)).astype(np.float32); mc = cv2.GaussianBlur(rm(m.astype(np.float32),cv2.BORDER_CONSTANT),(0,0),1.1)
    mc = np.clip((mc-.35)/.3,0,1); vv = np.zeros((h,w),np.float32)
    for p in q.get('vivo',[]): cv2.fillPoly(vv,[np.round(ar(p)).astype(int)],1)
    if 'tinta' in q:       # estampados: todo lo que se aparta del color de la tela conserva el suyo
        t_, tl = q['tinta']; l_ = cv2.cvtColor(cv2.GaussianBlur(im,(0,0),1.2).astype(np.float32)/255,cv2.COLOR_BGR2LAB); md = np.median(l_[cv2.erode(m,np.ones((15,15),np.uint8))>0],0)
        z_ = np.ones((h,w),np.float32)
        if 'tinta_z' in q: z_[:] = 0; [cv2.rectangle(z_,(a,b),(c_,d_),1,-1) for a,b,c_,d_ in q['tinta_z']]
        vv = np.maximum(vv,z_*np.clip(np.maximum((np.hypot(l_[...,1]-md[1],l_[...,2]-md[2])-t_)/8,(l_[...,0]-tl)/8),0,1).astype(np.float32))
    if q.get('crudo'): vv[:] = 1      # estampado entero: se queda con los colores de la foto
    if 'vivo_t' in q:      # del parche solo se queda el bordado, sin la tela de alrededor
        l_ = cv2.cvtColor(im.astype(np.float32)/255,cv2.COLOR_BGR2LAB); l_ = cv2.GaussianBlur(l_,(0,0),1.5); bo = (cv2.dilate(vv,np.ones((25,25)))-vv)>0; d_ = np.linalg.norm(l_-np.median(l_[bo],0),axis=2)
        t_ = cv2.morphologyEx(((d_>q['vivo_t'])&(vv>0)).astype(np.uint8),cv2.MORPH_CLOSE,cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(13,13))); cs_,_ = cv2.findContours(t_,cv2.RETR_EXTERNAL,cv2.CHAIN_APPROX_NONE); vv[:] = 0; cv2.drawContours(vv,[c_ for c_ in cs_ if cv2.contourArea(c_)>300],-1,1,-1)
    vv = rm(cv2.GaussianBlur(vv,(0,0),1.5 if 'vivo_t' in q else (.6 if 'tinta' in q else q.get('vivo_b',4)))); dd = np.zeros((h,w),np.float32)
    for p in q.get('det',[]): cv2.fillPoly(dd,[np.round(ar(p)).astype(int)],1)
    dd = rm(cv2.GaussianBlur(dd,(0,0),4)); osc = q['lab'][0]<45; kk = 1.35 if osc else 1
    cs = c if q.get('crudo') else luz(c,(mc>.5).astype(np.float32),vv,q,dd)
    for pz, lz in q.get('zonas',[]):       # piezas de otra tela (cuello de pana): se igualan con su propio tono
        z_ = np.zeros((h,w),np.float32); cv2.fillPoly(z_,[np.round(ar(pz)).astype(int)],1); z_ = rm(cv2.GaussianBlur(z_,(0,0),2.5)); cz = luz(c,(z_>.5).astype(np.float32),np.zeros((N,N),np.float32),dict(lab=lz,arruga=.35,fino=1.))
        z_ = np.clip((z_-.3)/.4,0,1)[...,None]; cs = cs*(1-z_)+cz*z_
    cs = cs*volumen(mc,osc)[...,None]
    for pz, f_ in q.get('oscuro',[]):      # interior del escote: más oscuro que el delantero
        z_ = np.zeros((h,w),np.float32); cv2.fillPoly(z_,[np.round(ar(pz)).astype(int)],1); z_ = rm(cv2.GaussianBlur(z_,(0,0),2)); z_ = z_*(1-vv); cs = cs*(1-f_*z_)[...,None]
    for pz, f_, g_ in q.get('costura',[]):
        z_ = np.zeros((h,w),np.float32); cv2.polylines(z_,[np.round(curva(pz,80)).astype(int)],False,1,g_,cv2.LINE_AA); z_ = rm(cv2.GaussianBlur(z_,(0,0),1.5)); cs = cs*(1-f_*np.clip(z_,0,1))[...,None]
    if q.get('dobladillo'):
        yb = (org[1]+bot*u); z_ = np.ones((N,N),np.float32); xs_ = np.linspace(200,800,80); trazo(z_,np.c_[xs_,np.full(80,yb-13)],.35,1.1,.2,True); trazo(z_,np.c_[xs_,np.full(80,yb-16)],.18,3,2); cs = cs*z_[...,None]
        mc = np.clip((cv2.GaussianBlur(mc,(0,0),5*K)-.5)*6+.5,0,1)*mc
    bg = np.full((N,N,3),255,np.float32); tot = mc.copy(); capas = []
    if not q.get('chaleco'):
        def manga(lado):
            d = q.get('donante'); qq = P[d] if d else q; ii = cv2.imread(f'{ent}/u_{d}.png') if d else im
            fuente = (*(qq['md'] if lado=='d' or 'mi' not in qq else qq['mi']), medidas(qq)[0])
            if d: q2 = dict(q, lab=q['lab'])
            F, D, w_, nn = manga_malla(q,S,A,u,org,'d' if lado=='d' or 'mi' not in qq else 'i',fuente)
            pol = np.round(np.r_[F[:,0],F[::-1,-1]]).astype(int); mm = np.zeros(ii.shape[:2],np.uint8); cv2.fillPoly(mm,[pol],1); ii = rellena(ii,cv2.erode(mm,np.ones((5,5),np.uint8),borderValue=1))
            a_, ma = tela(ii.astype(np.float32),D,F[...,0]/K,F[...,1]/K); pm = np.zeros((N,N),np.uint8); cv2.fillPoly(pm,[np.round(np.r_[D[:,0],D[-1],D[::-1,-1],D[0,::-1]]*K).astype(int)],1); ma = cv2.morphologyEx(ma,cv2.MORPH_CLOSE,np.ones((5,5),np.uint8))*pm
            vs = np.zeros(ii.shape[:2],np.float32)
            for p in qq.get('vivo_m',[]): cv2.fillPoly(vs,[np.round(ar(p)).astype(int)],1)
            vt, _ = tela(np.dstack([cv2.GaussianBlur(vs,(0,0),3)]*3),D,F[...,0]/K,F[...,1]/K)
            s_ = luz(a_,ma.astype(np.float32),np.zeros((N,N),np.float32),dict(q,arruga=q.get('arruga',.5)*.72,sombra=.06),np.clip(vt[...,0],0,1))
            # volumen de la manga y remate del puño
            V = np.repeat(np.linspace(0,1,24)[None,:],70,0); gv, _ = tela(np.dstack([np.tile(np.linspace(0,1,N)[None,:],(N,1)).astype(np.float32)]*3),D,V*(N-1)/K,np.full_like(V,500))
            gv = cv2.GaussianBlur(gv[...,0]+(1-ma)*.5,(0,0),1.5); sh = (1-kk*(.11*np.clip((gv-.6)/.4,0,1)**1.6+.10*np.clip((.2-gv)/.2,0,1)**1.5)).astype(np.float32)
            fila = lambda t: D[int(round(t*69))]
            if q.get('puno') == 'liso': trazo(sh,fila(.925),.24*kk,1.1,.5); trazo(sh,fila(.985),.14*kk,1,0,True)
            if q.get('puno') == 'dobladillo': trazo(sh,fila(.965),.2*kk,1,0,True)
            s_ = s_*sh[...,None]; base, mk = pega(np.zeros((N,N,3),np.float32),np.zeros((N,N),np.float32),s_,ma)
            if 'canale' in q:      # puño de punto sacado del bajo real
                x0,y1,x1,y2 = q['canale']; ss = np.linspace(0,1,12)[:,None]; vv_ = np.linspace(0,1,24)[None,:]; o1, i1 = D[-1,0], D[-1,-1]; ej = w_*u
                B = (o1+(i1-o1)*.04)[None,None]*(1-vv_[...,None])+(i1-(i1-o1)*.04)[None,None]*vv_[...,None]; B = B+ss[...,None]*ej[None,None]*46-ej*2
                mid = (o1+i1)/2; B = mid+(B-mid)*np.where(True,1-.10*np.sin(np.pi*ss[...,None])*0-.06*ss[...,None],1); B[...,0:2] += 0
                t_, mt = tela(im.astype(np.float32),B,(x0+(x1-x0)*vv_+0*ss)/K,(y1+(y2-y1)*ss+0*vv_)/K); t_ = luz(t_,mt.astype(np.float32),np.zeros((N,N),np.float32),q)
                z = np.ones((N,N),np.float32); trazo(z,B[0],.35,1.6,1); trazo(z,B[:,1],.25,5,4); trazo(z,B[:,-2],.3,5,4); base, mk = pega(base,mk,t_*z[...,None],mt)
            return base, mk
        sd, md = manga('d')
        if 'mi' in q and not q.get('donante'): si, mi = manga('i'); si, mi = si[:,::-1], mi[:,::-1]
        else: si, mi = sd[:,::-1], md[:,::-1]
        capas = [(sd,md),(si,mi)]
    for _, m_ in capas: tot = np.maximum(tot,m_)
    ULTIMA['mascara'] = tot.copy(); so = cv2.GaussianBlur(np.roll(tot,int(7*K),0),(0,0),9*K); bg -= (so*36)[...,None]
    for l, m_ in capas: bg = bg*(1-m_[...,None])+l*m_[...,None]; bg *= (1-.30*kk*cv2.GaussianBlur(mc,(0,0),2.4*K)*m_)[...,None]
    bg = bg*(1-mc[...,None])+cs*mc[...,None]
    if 'hueco' in q:       # escote por el que asoma la camisa al montar el conjunto
        z_ = np.zeros((h,w),np.float32); cv2.fillPoly(z_,[np.round(ar(q['hueco'])).astype(int)],1); ULTIMA['hueco'] = np.clip((rm(cv2.GaussianBlur(z_,(0,0),2))-.3)/.4,0,1)
    ULTIMA['hombro'] = (org[1],205*u)
    if 'botones' in q:
        ida = RBFInterpolator(src,dst*u+org,kernel='thin_plate_spline',smoothing=.5)(ar(q['botones'])); bg = np.ascontiguousarray(bg.astype(np.float32))
        for x_, y_ in ida: boton(bg,x_,y_,'#23262f',7.2*u*1.15)
    r = cv2.resize(np.clip(bg,0,255).astype('uint8'),(1000,1000),interpolation=cv2.INTER_AREA); return cv2.addWeighted(r,1.25,cv2.GaussianBlur(r,(0,0),1.2),-.25,0)

if __name__ == '__main__':
    ent, sal = sys.argv[1:3]
    for k in (sys.argv[3:] or P): cv2.imwrite(f"{sal}/{P[k]['id']}.png",prenda(ent,k)); print(k,flush=True)
