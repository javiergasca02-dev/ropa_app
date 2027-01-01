# Monta conjuntos camisa + pantalón sobre fondo blanco. Uso: python3 conjuntos.py <fotos u_*.png> <salida>
import sys, cv2, numpy as np
import camisas_foto as C, pantalones_foto as Q
L = [ # título, camisa, pantalón, mangas dobladas, por dentro, subtítulo
 ('Oficina clásica','spagnolo','dockers',0,1,'Spagnolo azul + Dockers caqui'),
 ('Oficina arreglada','c','rlchino',0,1,'Ralph Lauren rosa + Ralph Lauren marino'),
 ('Viernes en la oficina','koopey','dockersaz',1,0,'Koopey cuadros + Dockers azul'),
 ('Fin de semana','cedar','amcargo',1,0,'Cedar Wood vaquera + Álvaro Moreno cargo'),
 ('Paseo o terraza','a','jack',1,0,'Cloking azul + Jack & Jones oliva'),
 ('Comida familiar','gansor','hm',1,0,'El Ganso rosa + H&M arena'),
 ('Cena o salida de noche','kiabi','hmgris',1,0,'Kiabi negra + H&M gris'),
 ('Boda o evento','fabrica','zpinza',0,1,'La Fábrica blanca + Zara pinza'),
 ('Playa en verano','alvaro','zlino',1,0,'Álvaro Moreno lino + Zara lino blanco'),
 ('Catering','primarkb','primarkp',0,1,'Primark blanca + Primark negro')]
def pieza(f, mod, im, *a):
    r = f(im, *a).astype(np.float32); m = cv2.resize(mod.ULTIMA['mascara'],(1000,1000),interpolation=cv2.INTER_AREA)
    return r, cv2.GaussianBlur(cv2.erode(m,np.ones((2,2))),(0,0),.6)
def monta(ent, k, p, dob, dentro):
    s, ms = pieza(C.camisa, C, cv2.imread(f'{ent}/u_{k}.png'), C.P[k], bool(dob)); q, mq = pieza(Q.prenda, Q, cv2.imread(f'{ent}/u_{p}.png'), Q.P[p])
    H = 1800; e = 1.14; y0 = 655 if dentro else 690      # altura de la cintura
    A = np.float32([[e,0,500-500*e],[0,e,y0-78*e]])
    q = cv2.warpAffine(q,A,(1000,H),flags=cv2.INTER_AREA,borderValue=(255,)*3); mq = cv2.warpAffine(mq,A,(1000,H))
    S = np.full((H,1000,3),255,np.float32); S[:1000] = s; M = np.zeros((H,1000),np.float32); M[:1000] = ms
    o = np.full((H,1000,3),255,np.float32)
    def pon(o, r, m, f=.20):
        sh = cv2.GaussianBlur(np.roll(m,9,0),(0,0),10); o = o*(1-f*sh)[...,None]; return o*(1-m[...,None])+r*m[...,None]
    if dentro:
        # la camisa se mete en el pantalón: bajo la cintura solo quedan las mangas
        yy, xx = np.mgrid[0:H,0:1000]; ax = C.P[k].get('anc2',(200,192,203))[0]
        M = M*(1-((yy>y0+14)&(np.abs(xx-500)<ax+2)).astype(np.float32)); lim = ax-16*np.clip((yy-(y0-95))/95,0,1)**1.8; M = M*(1-((yy>y0-95)&(np.abs(xx-500)>lim)&(np.abs(xx-500)<ax+1)).astype(np.float32)); M = cv2.GaussianBlur(M,(0,0),.7)
        o = pon(o,S,M,.16); o = pon(o,q,mq,.20)
    else: o = pon(o,q,mq,.16); o = pon(o,S,M,.30)
    return np.clip(o,0,255).astype(np.uint8)
if __name__ == '__main__':
    for i,(t,k,p,d,n,_) in enumerate(L): cv2.imwrite(f'{sys.argv[2]}/conjunto_{i+1}.png', monta(sys.argv[1],k,p,d,n)); print(t,flush=True)
