# Copia en Python de OutfitImage.render (la app): para revisar el encaje sin móvil.
# Uso: python3 montaje.py <layers> <scenes> <looks.tsv> <salida.png> i,j,k...
import sys, json
from PIL import Image
L,SC,TSV,OUT,IDX=sys.argv[1:6]
R=json.load(open(L+'/layers.json'))
S=.6
def of(g,p): return (R.get(g.replace('cat-',''),{}) if g and g not in('-','null') else {}).get(p)
def render(base,upper,coat,legs,shoes,tucked,withCoat=True):
    im=Image.new('RGBA',(int(1700*S),int(2250*S)),(0,0,0,0)); B=[9999,0,9999,0]
    def put(l,dx=0,dy=0,k=1,grow=True,clip=None):
        b=Image.open(f"{L}/{l['f']}").convert('RGBA')
        r=[l['x']*k+dx,l['y']*k+dy,(l['x']+l['w'])*k+dx,(l['y']+l['h'])*k+dy]
        b=b.resize((max(1,round((r[2]-r[0])*S)),max(1,round((r[3]-r[1])*S))),Image.LANCZOS)
        t=Image.new('RGBA',im.size,(0,0,0,0)); t.paste(b,(round(r[0]*S),round(r[1]*S)))
        if clip: t.paste((0,0,0,0),(0,0,im.width,round(clip*S)))
        im.alpha_composite(t)
        if grow: B[0]=min(B[0],r[0]);B[1]=max(B[1],r[2]);B[2]=min(B[2],r[1]);B[3]=max(B[3],r[3])
        return r
    if not of(legs,'legs'): return 'sin legs '+str(legs)
    shirt=bool(of(base,'in')); am='americana' in (coat or '')
    lu=of(upper,'top'); lw=of(coat,'top') if am else None
    if upper not in('-','null','') and not lu: return 'sin top '+upper
    own=coat if am else upper; neck=of(own,'neck'); has=own not in('-','null','')
    if shirt and neck:
        if not am and 'chaleco' in upper: put(of(base,'in'),600-636,53,1.06,clip=neck['top']+4)
        c=of(base,'c'+neck['v'])
        if not c: return 'sin cuello '+base
        k=neck['w']/120; put(c,neck['cx']-250*k,neck['y']-80*k,k,False); B[2]=min(B[2],neck['y']-12)
        if am and of(upper,'mid'): put(of(upper,'mid'))
    single=None
    if not has:
        single=(of(base,'in') if tucked else of(base,'roll')) if shirt else of(base,'top')
        if not single: return 'sin base '+str(base)
    hem=(single or lw or lu).get('hem',900)
    waist=655 if single and shirt and tucked else 690 if neck else min(690,hem-55)
    if single and shirt and tucked: put(single)
    lb=put(of(legs,'legs'),0,waist)
    if single and not(shirt and tucked): put(single)
    if not am and lu: put(lu)
    if lw: put(lw)
    if of(shoes,'shoe'): put(of(shoes,'shoe'),0,lb[3]+(50 if 'corto' in legs or 'banador' in legs else 6))
    if withCoat and not am and of(coat,'top'):
        l=of(coat,'top'); put(l,B[1]+20-l['x']*.72,230-l['y']*.72,.72)
    m=14; return im.crop([int(max(0,B[0]-m)*S),int(max(0,B[2]-m)*S),int((B[1]+m)*S),int((B[3]+m)*S)])
if __name__=='__main__':
    T=[x.rstrip('\n').split('\t') for x in open(TSV)]
    if IDX=='all':
        for i,t in enumerate(T):
            r=render(t[4],t[5],t[6],t[7],t[8],t[3]=='true')
            if isinstance(r,str): print(i,t[1],r)
        sys.exit()
    ids=[int(x) for x in IDX.split(',')]; W,H=480,600; n=5
    sh=Image.new('RGB',(W*n,H*((len(ids)+n-1)//n)),'white')
    import unicodedata
    for j,i in enumerate(ids):
        t=T[i]; r=render(t[4],t[5],t[6],t[7],t[8],t[3]=='true')
        sc=Image.open(f'{SC}/{t[1].lower()}.webp').convert('RGBA'); k=max(W/sc.width,H/sc.height)
        sc=sc.resize((round(sc.width*k)+1,round(sc.height*k)+1)); sc=sc.crop(((sc.width-W)//2,(sc.height-H)//2,(sc.width-W)//2+W,(sc.height-H)//2+H))
        if isinstance(r,str): print(i,r)
        else:
            k=min((W-28)/r.width,(H-34)/r.height); r=r.resize((int(r.width*k),int(r.height*k)),Image.LANCZOS); sc.alpha_composite(r,((W-r.width)//2,(H-r.height)//2))
        sh.paste(sc.convert('RGB'),(j%n*W,j//n*H)); print(j,i,t)
    sh.save(OUT)
