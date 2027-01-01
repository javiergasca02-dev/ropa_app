# Pantalones largos: lleva la pierna que mejor se ve en la foto a una plantilla recta de tienda y la refleja al otro lado.
# Uso: python3 pantalones_foto.py <carpeta con u_<clave>.png> <salida> [claves...]
import sys, numpy as np, cv2
from camisas_foto import K, N, curva, tela, pega, trazo, boton
cw = lambda *p: [(1659-y, x) for x, y in p]      # puntos leídos en la foto tumbada (girada a derechas)
ccw = lambda *p: [(y, 2212-x) for x, y in p]
# sup/inf: borde de la cintura (centro -> lateral); ext: costado hasta el bajo; cen: costura central hasta el tiro; int: entrepierna hasta el bajo
P = dict(
slaz=dict(id='pantalon-slazenger-marino',sup=[(884,196),(1040,180),(1188,136)],inf=[(892,270),(1050,252),(1213,216)],ext=[(1213,216),(1288,400),(1338,580),(1383,900),(1408,1150),(1438,1450),(1486,1750),(1538,2025)],cen=[(892,270),(886,450),(872,650),(856,790)],int=[(858,800),(908,1000),(988,1200),(1053,1400),(1103,1650),(1133,1850),(1148,2025)],
 mi=.08,lab=(24,3,-12),tipo='recto',ancho=12,logo=(1160,525,1285,615),goma=1),
zlino=dict(id='pantalon-zara-lino-blanco',sup=cw((402,772),(395,620),(322,466)),inf=cw((470,760),(455,600),(380,452)),ext=cw((380,452),(450,402),(620,362),(850,322),(1120,262),(1500,192),(2010,98)),cen=cw((470,768),(690,768),(800,770),(868,800)),int=cw((890,812),(1030,772),(1200,692),(1400,612),(1700,522),(2058,412)),
 lim=.3,liso=[(480,118,560,300,.25)],lab=(91,0,1),tipo='recto',ancho=6,cordon='#f1f0ec',goma=1),
zcargo=dict(id='pantalon-zara-cargo-piedra',sup=cw((322,785),(318,620),(300,455)),inf=cw((402,790),(400,620),(376,440)),ext=cw((376,440),(560,412),(780,372),(920,325),(1050,302),(1170,308),(1330,312),(1600,277),(1950,238),(2022,234)),cen=cw((402,792),(690,800),(800,815),(850,822)),int=cw((856,822),(1000,768),(1200,683),(1400,626),(1700,568),(1960,513),(2052,490)),
 det=[(596,298,705,506)],lim=.73,liso=[(480,118,545,240,.5)],lab=(68,-1,6),tipo='jogger',cordon='#b3aea2',goma=1),
jack=dict(id='pantalon-jackjones-oliva',sup=cw((285,790),(272,690),(246,590),(202,492)),inf=cw((334,790),(332,700),(312,595),(262,480)),ext=cw((262,480),(500,388),(800,313),(1190,208),(1500,133),(1720,82),(1830,92),(1890,80)),cen=cw((334,792),(540,782),(640,790),(735,795)),int=cw((742,792),(830,787),(1000,712),(1150,642),(1300,553),(1500,473),(1700,393),(1870,303),(1943,272)),
 lim=.35,liso=[(480,110,585,390,.15)],cordon='#4c5344',lab=(34,-1.8,6),tipo='jogger',goma=1),
dockers=dict(id='pantalon-dockers-caqui',sup=ccw((2030,945),(2045,1050),(2078,1180),(2116,1262)),inf=ccw((1952,950),(1964,1050),(1990,1160),(2032,1285)),ext=ccw((2032,1285),(1760,1347),(1500,1382),(1200,1427),(900,1497),(600,1542),(355,1585)),cen=ccw((1952,950),(1750,958),(1620,925),(1545,885)),int=ccw((1535,890),(1470,948),(1400,992),(1220,1053),(1000,1093),(800,1133),(600,1183),(355,1230)),
 mi=.11,lab=(63,3,14.5),tipo='recto',ancho=0,bragueta=1,boton='#c9b48e'),
amcargo=dict(id='pantalon-alvaromoreno-cargo',sup=[(1010,190),(1100,180),(1200,142),(1302,82)],inf=[(1006,262),(1080,256),(1200,217),(1316,150)],ext=[(1316,150),(1348,330),(1388,500),(1415,610),(1438,720),(1452,930),(1477,1150),(1502,1400),(1537,1700),(1577,2000),(1570,2172)],cen=[(1006,262),(985,360),(960,500),(945,620),(967,712)],int=[(968,718),(1003,850),(1060,1000),(1115,1200),(1163,1500),(1193,1700),(1208,1900),(1228,2172)],
 det=[(590,254,705,414)],mi=.14,lab=(62,3.5,12),tipo='recto',ancho=0,bragueta=1,boton='#1d1f24',reloj=1),
hm=dict(id='pantalon-hm-arena',sup=cw((210,812),(206,600),(150,462)),inf=cw((290,815),(270,600),(220,452)),ext=cw((220,452),(490,388),(800,333),(1200,298),(1500,265),(1800,225),(1992,235)),cen=cw((290,818),(550,820),(660,830)),int=cw((672,834),(790,815),(900,786),(1100,713),(1300,648),(1500,608),(1800,558),(1962,530)),
 lim=.17,lab=(76,3,11),tipo='recto',ancho=-10,bragueta=1,boton='#2a211b'),
amchino=dict(id='pantalon-alvaromoreno-chino',sup=[(856,186),(1000,188),(1226,148)],inf=[(856,246),(1000,246),(1238,213)],ext=[(1238,213),(1277,400),(1304,560),(1300,700),(1312,900),(1316,1150),(1326,1400),(1336,1600),(1332,1850),(1354,2070)],cen=[(856,246),(852,380),(842,495),(828,560),(812,608)],int=[(812,614),(843,720),(893,950),(933,1150),(953,1400),(973,1650),(988,1850),(1008,2088)],
 lim=.16,mi=.03,lab=(64,-1,7.5),tipo='recto',ancho=-6,bragueta=1,boton='#26282c',reloj=1),
zpinza=dict(id='pantalon-zara-pinza-marino',sup=[(885,208),(1060,225),(1150,202),(1262,174)],inf=[(885,300),(1070,298),(1170,275),(1276,250)],ext=[(1276,250),(1300,400),(1325,560),(1345,700),(1363,830),(1370,950),(1400,1200),(1430,1450),(1455,1700),(1480,1900),(1500,2000),(1533,2163)],cen=[(884,300),(878,450),(870,580),(862,750),(852,900)],int=[(852,900),(868,1040),(905,1130),(955,1280),(1005,1480),(1055,1660),(1115,1880),(1155,2050),(1195,2195)],
 lab=(15,.5,-5.5),tipo='recto',ancho=-4,bragueta=1,boton='#15181f'),
primarkp=dict(id='pantalon-primark-negro',sup=[(890,268),(1060,262),(1150,240),(1255,200)],inf=[(892,345),(1060,322),(1150,300),(1268,265)],ext=[(1268,265),(1310,400),(1343,550),(1363,700),(1393,900),(1413,1100),(1425,1250),(1450,1350),(1472,1500),(1508,1650),(1543,1800),(1588,2000),(1618,2195)],cen=[(893,345),(896,500),(902,680),(892,740),(878,812)],int=[(878,812),(902,960),(948,1130),(1003,1300),(1038,1400),(1062,1520),(1103,1660),(1153,1830),(1193,1980),(1228,2195)],
 lab=(14,0,-2),tipo='recto',ancho=0,bragueta=1),
rlchino=dict(id='pantalon-rl-marino',sup=[(912,192),(1030,192),(1110,177),(1200,147),(1290,95)],inf=[(912,272),(1020,270),(1100,262),(1200,225),(1305,170)],ext=[(1305,170),(1340,280),(1383,460),(1418,620),(1453,800),(1478,950),(1498,1150),(1528,1350),(1555,1500),(1577,1700),(1602,1900),(1635,2100),(1650,2195)],cen=[(908,272),(905,400),(905,540),(898,650),(875,815)],int=[(875,815),(933,950),(988,1050),(1053,1200),(1118,1350),(1153,1480),(1193,1700),(1233,1900),(1278,2100),(1298,2195)],
 lab=(23,5,-17),tipo='recto',ancho=2,bragueta=1,boton='#30343c'),
scalpersp=dict(id='pantalon-scalpers-blanco',sup=[(848,278),(930,278),(1060,252),(1150,208),(1240,150)],inf=[(845,345),(940,340),(1060,325),(1150,275),(1253,225)],ext=[(1253,225),(1288,360),(1318,520),(1335,660),(1338,850),(1352,1000),(1362,1150),(1387,1320),(1417,1500),(1447,1680),(1470,1800),(1480,1900),(1525,2062)],cen=[(840,345),(840,480),(835,580),(845,682)],int=[(845,682),(893,830),(943,980),(988,1130),(1023,1280),(1068,1450),(1113,1650),(1153,1850),(1183,2020),(1201,2135)],
 lab=(91,-.3,1.5),tipo='recto',ancho=0,bragueta=1,boton='#e9e6dc',liso=[(572,490,676,700,.2)],reloj=1,lim=.16),
dockersaz=dict(id='pantalon-dockers-azul',sup=[(888,120),(1000,152),(1090,128),(1224,60)],inf=[(888,190),(1000,215),(1100,185),(1232,130)],ext=[(1232,130),(1270,260),(1303,440),(1333,580),(1363,760),(1383,950),(1408,1150),(1438,1350),(1468,1500),(1507,1720),(1547,1930),(1588,2190)],cen=[(885,190),(872,300),(862,480),(850,540),(828,625)],int=[(828,625),(853,760),(908,930),(953,1090),(1003,1280),(1048,1450),(1088,1620),(1133,1820),(1173,2020),(1203,2195)],
 lab=(22,1.5,-11),tipo='recto',ancho=2,bragueta=1,boton='#1b2233'),
hmgris=dict(id='pantalon-hm-gris',sup=[(850,262),(930,267),(1040,257),(1130,232),(1190,196)],inf=[(850,315),(940,318),(1060,310),(1130,290),(1215,262)],ext=[(1215,262),(1250,380),(1288,560),(1318,700),(1367,900),(1407,1050),(1437,1180),(1472,1350),(1497,1500),(1527,1680),(1572,1900),(1607,2060),(1635,2195)],cen=[(847,315),(848,480),(856,600),(850,680),(832,745)],int=[(832,745),(868,900),(903,1030),(953,1180),(1003,1330),(1043,1480),(1088,1650),(1133,1830),(1183,2010),(1223,2195)],
 lab=(47,0,-4),tipo='recto',ancho=0,bragueta=1,boton='#25272c',liso=[(560,415,672,680,.25)],reloj=1,lim=.16),
puma=dict(id='pantalon-puma-marino',sup=[(770,348),(833,330),(1000,292),(1138,246)],inf=[(770,413),(900,392),(1067,333),(1150,287)],ext=[(1150,287),(1208,433),(1250,600),(1308,800),(1353,1000),(1392,1233),(1447,1467),(1508,1717),(1577,2020)],cen=[(770,417),(767,600),(762,800),(758,933)],int=[(758,933),(867,1050),(942,1217),(1017,1433),(1092,1633),(1167,1833),(1237,2097)],
 lab=(18,-1,-7),tipo='recto',ancho=8,logo=(1085,640,1230,765),lbox=(600,695,215,305),goma=1,mi=.06),
hackettp=dict(id='pantalon-hackett-marino',sup=[(842,320),(900,306),(1000,284),(1183,258)],inf=[(843,368),(900,358),(1005,350),(1202,312)],ext=[(1202,312),(1240,520),(1272,780),(1298,950),(1330,1250),(1364,1500),(1394,1750),(1413,1900),(1423,2092)],cen=[(845,368),(846,560),(847,700),(852,850),(872,945)],int=[(872,945),(907,1050),(947,1250),(982,1450),(1013,1650),(1048,1850),(1088,2126)],
 lab=(20,2,-10),tipo='recto',ancho=-6,bragueta=1,raya=1,mi=.07,bols=205,liso=[(588,125,705,275,.3)]),
spcargo=dict(id='pantalon-springfield-cargo-gris',sup=[(828,288),(1010,265),(1100,240),(1178,210)],inf=[(825,350),(1010,345),(1100,325),(1196,285)],ext=[(1196,285),(1240,430),(1285,610),(1315,700),(1330,800),(1345,950),(1353,1100),(1365,1250),(1390,1500),(1415,1700),(1445,1950),(1468,2130)],cen=[(825,350),(815,480),(800,590),(785,690)],int=[(785,690),(830,830),(870,930),(915,1090),(965,1250),(1000,1420),(1025,1600),(1065,1800),(1095,1980),(1110,2140)],
 mi=.07,lab=(32,0,-3),tipo='recto',ancho=0,bragueta=1,boton='#23252a',lim=.2,bols=200,liso=[(560,190,720,475,.25)],bolsillo=(603,703,280,322,468)),
)

ULTIMA = {}
def malla(src_a, src_b, dst_a, dst_b, nu, nv, m=.0, m0=None):
    a, b, c, d = curva(src_a,nu), curva(src_b,nu), curva(dst_a,nu), curva(dst_b,nu); v = np.linspace(0,1,nv)[None,:,None]; m0 = m if m0 is None else m0; vs = m0+(1-m-m0)*v
    return a[:,None]*(1-vs)+b[:,None]*vs, c[:,None]*(1-v)+d[:,None]*v

def prenda(im, q):
    jog = q['tipo'] == 'jogger'; an = q.get('ancho',0); src = im.copy()
    largo = q['ext'][-1][1]-q['sup'][0][1]; yt = 78; yb = 118 if q.get('goma') else 112; yh = 930; f = lambda y: yt+(y-q['sup'][0][1])/largo*(yh-yt)
    yc = float(np.clip(f(q['int'][0][1]), 285, 330)); E = curva(q['ext'],400); k = int(np.argmin(abs(E[:,1]-q['int'][0][1])))
    cen, ext1, ext2, inn = q['cen'], E[:k+1:max(1,k//14)], E[k::max(1,(399-k)//16)], [q['cen'][-1]]+list(q['int'][1:])
    if not np.allclose(ext1[-1],E[k]): ext1 = np.vstack([ext1,E[k]])
    if not np.allclose(ext2[-1],E[-1]): ext2 = np.vstack([ext2,E[-1]])
    if jog:
        D2 = [(684+an,yc),(690+an,470),(688+an,640),(676+an,800),(662+an,885),(655,896),(655,yh)]; DI = [(501,yc),(516,yc+70),(530,500),(546,680),(560,830),(566,885),(570,896),(570,yh)]
    else:
        D2 = [(682+an*.5,yc),(687+an,480),(687+an,700),(684+an,yh)]; DI = [(501,yc),(514,yc+70),(525,500),(535,700),(544-an*.5,yh)]
    D1 = [(660,yb),(673+an*.3,(yb+yc)/2),(682+an*.5,yc)]
    m = .022
    # cintura: si el centro está tapado por el cordón o el ojal, se rellena reflejando el tramo limpio (desde la fracción 'lim')
    st_, dt_ = malla(q['sup'],q['inf'],[(500,yt+5),(580,yt+3),(660,yt)],[(500,yb+5),(580,yb+3),(660,yb)],60,8,.05,.10); st_[-3:] = st_[-3:]*.0+np.linspace(st_[-4],st_[-4]+(st_[-4]-st_[-7])*.6,3); lo = q.get('lim',0)
    if lo: u = np.linspace(0,1,60); t = np.abs((u-lo)/(1-lo)); t = t%2; t = np.where(t>1,2-t,t); u2 = lo+(1-lo)*t; id_ = u2*59; i0 = np.clip(id_.astype(int),0,58); fr = (id_-i0)[:,None,None]; st_ = st_[i0]*(1-fr)+st_[i0+1]*fr
    B = [(st_,dt_), malla(cen,ext1,[(500,yb+4),(500,(yb+yc)/2),(501,yc)],D1,40,26,m,.0), malla(inn,ext2,DI,D2,70,26,m,.0)]
    for S_ in (B[2][0],):       # se mete hacia dentro poco a poco para no coger mesa junto a la entrepierna
        r_ = np.clip(np.arange(70)/8,0,1)[:,None,None]*q.get('mi',.05); vv = np.linspace(1,0,26)[None,:,None]; S_ += (S_[:,-1:]-S_[:,:1])*r_*vv
    def monta(img):
        o = np.zeros((N,N,3),np.float32); mk = np.zeros((N,N),np.float32)
        for S,D in B[::-1]:
            a, mm = tela(img, D, S[...,0]/K, S[...,1]/K); mm = cv2.dilate(mm,np.ones((3,3),np.uint8)); ext = cv2.dilate(a,np.ones((5,5),np.uint8)); a[(mm>0)&(a.sum(-1)==0)] = ext[(mm>0)&(a.sum(-1)==0)]
            o[mm>0] = a[mm>0]; mk[mm>0] = 1
        return o, mk
    der, mk = monta(src)
    izq = der
    if 'logo' in q:       # el bordado solo va en una pierna: en la otra se tapa con tela de al lado
        x0,y0,x1,y1 = q['logo']; s2 = src.copy(); h = y1-y0; a = np.zeros(src.shape[:2],np.float32); a[y0:y1,x0:x1] = 1; a = cv2.GaussianBlur(a,(0,0),7)[...,None]
        s2 = (src*(1-a)+np.roll(src,-(h+30),0)*a).astype(np.uint8); izq,_ = monta(s2)
    LB = q.get('lbox',(600,690,185,270))
    def luz(o, logo=False, lado=0):
        lab = cv2.cvtColor(np.clip(o,0,255).astype(np.float32)/255, cv2.COLOR_BGR2LAB); w = mk.copy(); col = q['lab']
        g = lambda c, s: cv2.GaussianBlur(c*w,(0,0),s*K)/(cv2.GaussianBlur(w,(0,0),s*K)+1e-4)
        L = lab[...,0]; low = g(L,26); d0 = L-low; esc = np.clip(col[0]/60,.6,1); ys, xs = np.mgrid[0:N,0:N]/K
        Lf = np.where(mk>0,L,low); u8 = np.clip(Lf*2.5,0,255).astype('uint8'); base = cv2.medianBlur(cv2.medianBlur(u8,37),21).astype(np.float32)/2.5
        base = cv2.GaussianBlur(base,(0,0),1.5); d = L-base; d -= g(d,7); pb = g(base-low,6)
        ate = np.ones_like(L)                                   # zonas donde la foto trae cordón o bragueta abierta: casi lisas
        for x0,y0,x1,y1,f_ in q.get('liso',[])+([(470,yb+6,540,yb+(yc-yb)*.74,.22)] if q.get('bragueta') else []): ate = np.minimum(ate, 1-(1-f_)*cv2.GaussianBlur(((xs>x0)&(xs<x1)&(ys>y0)&(ys<y1)).astype(np.float32),(0,0),5*K))
        # detalle real solo en lo que es construcción de la prenda; en la pernera queda la trama
        xo = np.interp(ys[:,0],*(lambda c_: (c_[:,1],c_[:,0]))(curva(D1+D2[1:],300)))[:,None]; xn = np.interp(ys[:,0],*(lambda c_: (c_[:,1],c_[:,0]))(curva([(500,yb),(500,yc)]+DI[1:],300)))[:,None]
        zona = (ys<yb+7)|(ys>yh-(40 if jog else 24))|(xs>xo-13)|((xs<xn+11)&(ys>yc+25))
        for x0,y0,x1,y1 in [(592,yb,705,q.get('bols',262))]+q.get('det',[]): zona |= (xs>x0)&(xs<x1)&(ys>y0)&(ys<y1)
        zona = cv2.GaussianBlur(zona.astype(np.float32),(0,0),4*K); fina = d-g(d,1.1); fina = fina*zona+(1-zona)*3.2*np.tanh(fina/3.2); d = fina+(d-fina)*(.10+.90*zona); pb = pb*zona
        rng = np.random.default_rng(len(q['id'])*7+lado); cae = np.zeros_like(L)
        for sx_,sy_,am in ((7,60,1.5),(18,95,2.2),(30,45,1.3)):
            r_ = cv2.resize(rng.standard_normal((N//4,N//4)).astype(np.float32),(N,N)); r_ = cv2.GaussianBlur(r_,(0,0),sigmaX=sx_*K,sigmaY=sy_*K); cae += am*r_/r_.std()
        out = col[0]+14*esc*np.tanh(d*1.0/(14*esc))*ate+5*esc*np.tanh(pb*.22/(5*esc))*ate+cae*esc*.8; res = lab.copy(); blanco = np.zeros_like(L); d = d0
        if 'logo' in q and logo: blanco = np.clip((d-22)/10,0,1); blanco = cv2.GaussianBlur(blanco,(0,0),.7)*((xs>LB[0])&(xs<LB[1])&(ys>LB[2])&(ys<LB[3]))
        res[...,0] = np.clip(np.where(out>92,92+5*np.tanh((out-92)/5),out),2,97)*(1-blanco)+blanco*92
        for c in (1,2): z = lab[...,c]; res[...,c] = ((z-g(z,5))*.08+col[c])*(1-blanco)
        return np.clip(cv2.cvtColor(res,cv2.COLOR_LAB2BGR)*255,0,255)
    R, Lz = luz(der,True,1), luz(izq,False,2)
    # volumen: cada pierna es un cilindro; sombra hacia la entrepierna y el costado
    osc = q['lab'][0] < 45; kk = 1.5 if osc else 1; yy, xx = np.mgrid[0:N,0:N]/K
    Oe = curva(D1+D2[1:],300); Oi = curva([(500,yb),(500,yc)]+DI[1:],300)
    xe = np.interp(yy[:,0],Oe[:,1],Oe[:,0])[:,None]; xi = np.interp(yy[:,0],Oi[:,1],Oi[:,0])[:,None]; v = np.clip((xx-xi)/(xe-xi),0,1); pier = np.clip((yy-yc+70)/110,0,1)
    vol = 1-kk*(.13*np.clip((v-.72)/.28,0,1)**1.6+.10*pier*np.clip((.22-v)/.22,0,1)**1.5)
    vol *= 1+.03*np.exp(-((v-.45)/.2)**2)
    z = np.ones((N,N),np.float32)
    trazo(z,[(501,yb+6),(501,yc+6)],.20*kk,1.1,.6)                         # costura central
    trazo(z,[(500,yb+9),(660,yb+4)],.10*kk,2.5,1.6)
    if not jog: trazo(z,[(DI[-1][0]-4,yh-17),(D2[-1][0]+4,yh-17)],.20*kk,1,0,True)
    zz = []
    for s_ in (0,1):       # tirones suaves que salen del tiro y de la rodilla, distintos en cada pierna
        t_ = z.copy(); e = s_*6
        for p,f_,an_,bl_ in (([(508,yc-6),(560,yc-22-e),(625,yc-20-e)],.085,5,5),([(510,yc+14),(560,yc+22+e),(612,yc+52+e)],.075,5,5),([(512,yc+44),(548,yc+74),(590,yc+128+2*e)],.055,6,6),([(535,598+2*e),(585,612+e),(640,604-e)],.05,7,7),([(550,655-e),(600,640+e),(660,662)],.04,8,7)): trazo(t_,p,f_*kk*.9,an_,bl_); trazo(t_,[(a_+1,b_+9) for a_,b_ in p],-f_*.35,an_,bl_)
        zz.append(t_)
    if 'bolsillo' in q:    # bolsillo cargo: cartera con botón, fuelle central y pespuntes
        a0,a1,b0,bf,b1 = q['bolsillo']
        for t_ in zz:
            trazo(t_,[(a0+4,bf),(a0+5,b1),(a1-6,b1+2)],.34,1.2,.5); trazo(t_,[(a0+1,bf+3),(a0+1,b1+4),(a1-6,b1+6)],.16,5,3); trazo(t_,[(a0+8,bf+2),(a0+9,b1-4),(a1-6,b1-2)],.14,1,0,True)
            trazo(t_,[((a0+a1)/2+2,bf+2),((a0+a1)/2+3,b1)],.30,1.3,.5); trazo(t_,[((a0+a1)/2-2,bf+2),((a0+a1)/2-1,b1)],-.12,2.5,1.5)
            trazo(t_,[(a0,b0),(a1,b0-4)],.34,1.2,.5); trazo(t_,[(a0,b0),(a0+2,bf),(a1,bf-2)],.42,1.4,.5); trazo(t_,[(a0-1,bf+4),(a1,bf+2)],.26,6,3); trazo(t_,[(a0+4,b0+2),(a0+5,bf-4),(a1,bf-6)],.14,1,0,True); trazo(t_,[(a0+17,bf-14),(a0+18,bf-14)],.35,8,.8)
    if q.get('raya'):      # raya planchada del pantalón de traje
        for t_ in zz:
            l_ = curva([(590,yb+62),(596,yc+20),(606,560),(614,yh-3)],80); trazo(t_,l_,.30,1.1,.6); trazo(t_,l_+[3,0],-.20,2.4,1.6); trazo(t_,l_-[5,0],.10,6,4)
    R = R*(vol*zz[0])[...,None]; Lz = Lz*(vol*zz[1])[...,None]
    m2 = mk[:,::-1]; tot = np.maximum(mk,m2); o = np.zeros((N,N,3),np.float32); o[mk>0] = R[mk>0]; c = int(500*K); o[:,:c] = np.where(m2[:,:c,None]>0, Lz[:,::-1][:,:c], o[:,:c])
    if q.get('bragueta'):
        # cierre: a la izquierda tela lisa (la vista real solo está en un lado), solapa de la cintura, pespunte en J y botón
        st = np.ones((N,N),np.float32); yj = yb+(yc-yb)*.66
        J = curva([(529,yb+6),(529,yj-34),(522,yj-10),(502,yj+3)],50); trazo(st,J,.26*kk,1.1,.15,True); trazo(st,J+[3.4,0],.14*kk,1,.15,True); trazo(st,[(504,yb+6),(504,yj)],.10*kk,2.5,1.5)
        trazo(st,[(486,yt+6),(486,yb+4)],.30*kk,1.1,.5); o = o*st[...,None]; o = np.ascontiguousarray(o.astype(np.float32)); 
        if q.get('boton'): boton(o,500,(yt+yb)/2+5,q['boton'],6.2)
        if q.get('reloj'):      # bolsillo de reloj: vivo cosido bajo la cintura, a la izquierda según se mira
            w_ = np.ones((N,N),np.float32); X0,X1,Y0,Y1 = 386,435,yb+10,yb+23
            trazo(w_,[(X0,Y0),(X1,Y0+1),(X1,Y1+1),(X0,Y1),(X0,Y0)],.26*kk,1.1,.3); trazo(w_,[(X0+1,Y0+7),(X1-1,Y0+8)],.34*kk,1.2,.4)
            trazo(w_,[(X0-3,Y0-3),(X1+3,Y0-2),(X1+3,Y1+4),(X0-3,Y1+3),(X0-3,Y0-3)],.16*kk,1,0,True); o = np.clip(o*w_[...,None],0,255)
    if q.get('cordon'):
        h = q['cordon'].lstrip('#'); cc = np.array([int(h[i:i+2],16) for i in (4,2,0)],np.float32); sh = np.ones((N,N),np.float32); cor = np.zeros((N,N),np.float32)
        for s,l in ((-1,92),(1,108)):
            p = curva([(500+s*9,yb-12),(500+s*13,yb+16),(500+s*(17),yb+l*.55),(500+s*(13),yb+l)],60); trazo(sh,p+[2.2,2.5],.34,5,2)
            cv2.polylines(cor,[np.round(p*K*16).astype(int)],False,1,int(4.4*K),cv2.LINE_AA,4); cv2.circle(cor,tuple(np.round(p[-1]*K).astype(int)),int(3.6*K),1,-1,cv2.LINE_AA)
        o = o*sh[...,None]; br = cv2.GaussianBlur(cor,(0,0),1.3*K)[...,None]; o = o*(1-cor[...,None])+cc*(.62+.42*br)*cor[...,None]
    for (xa) in (500,): cv2.ellipse(tot,(c,int(50*K)),(1,1),0,0,360,0,-1)
    a = cv2.GaussianBlur(cv2.erode(tot,np.ones((3,3),np.uint8)),(0,0),.9); ex = cv2.dilate(o,np.ones((5,5),np.uint8)); o[tot==0] = ex[tot==0]
    ULTIMA['mascara'] = tot.copy()      # silueta, para montar conjuntos
    bg = np.full((N,N,3),255,np.float32); so = cv2.GaussianBlur(np.roll(tot,int(6*K),0),(0,0),8*K); bg -= (so*36)[...,None]
    bg = bg*(1-a[...,None])+o*a[...,None]; r = cv2.resize(np.clip(bg,0,255).astype('uint8'),(1000,1000),interpolation=cv2.INTER_AREA)
    return cv2.addWeighted(r,1.25,cv2.GaussianBlur(r,(0,0),1.2),-.25,0)

if __name__ == '__main__':
    ent, sal = sys.argv[1:3]
    for k in (sys.argv[3:] or P): cv2.imwrite(f"{sal}/{P[k]['id']}.png", prenda(cv2.imread(f'{ent}/u_{k}.png'), P[k])); print(k, flush=True)
