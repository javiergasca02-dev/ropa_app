# Genera ilustraciones "de tienda" (fondo blanco, plano frontal) de camisas en SVG y PNG.
import sys, json
from playwright.sync_api import sync_playwright

def shade(hexc, k):
    h = hexc.lstrip('#'); r, g, b = [int(h[i:i+2], 16) for i in (0, 2, 4)]
    f = lambda v: max(0, min(255, int(v * k)))
    return '#%02x%02x%02x' % (f(r), f(g), f(b))

def camisa(p):
    c = p['color']; d = shade(c, .86); dd = shade(c, .72); l = shade(c, 1.07)
    inner = p.get('inner', d)
    cut = p.get('collar') == 'cutaway'
    # puntas del cuello
    if cut:
        lw = "M304,100 L256,98 L226,144 L314,132 Z"; rw = "M336,100 L384,98 L414,144 L326,132 Z"
        li = "M304,106 L262,104 L238,138 L310,128 Z"; ri = "M336,106 L378,104 L402,138 L330,128 Z"
    else:
        lw = "M304,100 L260,98 L258,162 L316,134 Z"; rw = "M336,100 L380,98 L382,162 L324,134 Z"
        li = "M304,106 L266,104 L266,150 L312,130 Z"; ri = "M336,106 L374,104 L374,150 L328,130 Z"
    body = "M212,126 L202,250 L196,556 Q320,582 444,556 L438,250 L428,126 Q380,108 340,104 L300,104 Q260,108 212,126 Z"
    slL = "M212,126 C186,190 130,340 96,450 L162,478 C178,404 198,324 203,252 Z"
    slR = "M428,126 C454,190 510,340 544,450 L478,478 C462,404 442,324 437,252 Z"
    cfL = "M96,450 L162,478 L152,512 L86,486 Z"; cfR = "M544,450 L478,478 L488,512 L554,486 Z"
    tex = p.get('tex', 'poplin')
    freq = {'poplin': .9, 'oxford': .55, 'denim': .45, 'knit': .35}[tex]
    op = {'poplin': .03, 'oxford': .09, 'denim': .13, 'knit': .08}[tex]
    btn = ''.join(
        f'<circle cx="320" cy="{y}" r="5.6" fill="{p.get("btn", "#f4efe3")}" stroke="#0003" stroke-width=".8"/>'
        f'<circle cx="318.4" cy="{y-1.4}" r=".9" fill="#0005"/><circle cx="321.6" cy="{y-1.4}" r=".9" fill="#0005"/>'
        f'<circle cx="318.4" cy="{y+1.4}" r=".9" fill="#0005"/><circle cx="321.6" cy="{y+1.4}" r=".9" fill="#0005"/>'
        for y in (168, 244, 320, 396, 472, 540))
    plk = p.get('placket')
    plkrect = f'<rect x="306" y="120" width="28" height="444" fill="{plk}" opacity=".55"/>' if plk else ''
    stitch = p.get('stitch', shade(c, .8))
    logo = ''
    if p.get('logo') == 'pony':
        logo = ('<g transform="translate(396,214)" fill="#8a5a2b" opacity=".9"><circle cx="0" cy="-6" r="3"/><rect x="-4" y="-3" width="8" height="8" rx="2"/>'
                '<path d="M-2,5 L-6,14 M2,5 L6,13" stroke="#8a5a2b" stroke-width="2"/><path d="M-9,2 L-1,-2" stroke="#e8e8e8" stroke-width="2"/></g>')
    if p.get('logo') == 'small':
        logo = '<circle cx="396" cy="214" r="3" fill="#0002"/>'
    label = ''
    if p.get('label'):
        label = f'<rect x="298" y="104" width="44" height="13" rx="2" fill="#1d2433"/><text x="320" y="113.5" font-size="6.5" text-anchor="middle" fill="#fff" font-family="serif" letter-spacing=".6">{p["label"]}</text>'
    bd = 'M' if p.get('collar') != 'cutaway' else ''
    bdbtn = '<circle cx="262" cy="150" r="3.4" fill="#f4efe3" stroke="#0003" stroke-width=".6"/><circle cx="378" cy="150" r="3.4" fill="#f4efe3" stroke="#0003" stroke-width=".6"/>' if not cut else ''
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 640" width="640" height="640">
<defs>
 <linearGradient id="g" x1="0" x2="1"><stop offset="0" stop-color="#000" stop-opacity=".10"/><stop offset=".35" stop-color="#fff" stop-opacity=".10"/><stop offset=".7" stop-color="#000" stop-opacity=".02"/><stop offset="1" stop-color="#000" stop-opacity=".12"/></linearGradient>
 <filter id="t" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency="{freq} {freq*0.6 if tex=='knit' else freq}" numOctaves="2" seed="4"/><feColorMatrix values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  {op*2} 0 0 0 0"/></filter>
 <filter id="sh" x="-10%" y="-10%" width="120%" height="125%"><feGaussianBlur stdDeviation="9"/></filter>
 <clipPath id="cb"><path d="{body}"/></clipPath><clipPath id="cl"><path d="{slL}"/></clipPath><clipPath id="cr"><path d="{slR}"/></clipPath>
</defs>
<rect width="640" height="640" fill="#fff"/>
<ellipse cx="320" cy="580" rx="190" ry="14" fill="#000" opacity=".16" filter="url(#sh)"/>
<g>
 <path d="{slL}" fill="{c}"/><path d="{slR}" fill="{c}"/>
 <path d="{body}" fill="{c}"/>
 <g clip-path="url(#cb)"><rect x="180" y="90" width="280" height="500" filter="url(#t)"/><rect x="180" y="90" width="280" height="500" fill="url(#g)"/>
   <path d="M212,126 C232,190 228,230 203,252 M428,126 C408,190 412,230 437,252" stroke="{dd}" stroke-width="2" fill="none" opacity=".5"/>
   <path d="M260,300 C300,360 290,420 250,520 M390,290 C350,360 360,430 396,530" stroke="{dd}" stroke-width="5" fill="none" opacity=".10"/>
   <path d="M230,420 C280,430 330,440 410,420" stroke="#fff" stroke-width="6" fill="none" opacity=".12"/>
   {plkrect}
   <path d="M306,120 L306,566 M334,120 L334,566" stroke="{stitch}" stroke-width="1.2" stroke-dasharray="4 3" fill="none"/>
   <path d="M196,548 Q320,574 444,548" stroke="{stitch}" stroke-width="1.2" stroke-dasharray="4 3" fill="none"/>
 </g>
 <g clip-path="url(#cl)"><rect x="90" y="100" width="140" height="400" filter="url(#t)"/><rect x="90" y="100" width="140" height="400" fill="url(#g)"/><path d="M200,200 C170,300 150,380 135,450" stroke="{dd}" stroke-width="6" fill="none" opacity=".10"/></g>
 <g clip-path="url(#cr)"><rect x="410" y="100" width="140" height="400" filter="url(#t)"/><rect x="410" y="100" width="140" height="400" fill="url(#g)"/><path d="M440,200 C470,300 490,380 505,450" stroke="{dd}" stroke-width="6" fill="none" opacity=".10"/></g>
 <path d="{cfL}" fill="{d}"/><path d="{cfR}" fill="{d}"/>
 <path d="M98,458 L158,484 M100,500 L146,504" stroke="{stitch}" stroke-width="1.2" stroke-dasharray="4 3" opacity=".0"/>
 <circle cx="138" cy="492" r="3.6" fill="{p.get('btn', '#f4efe3')}" stroke="#0003" stroke-width=".7"/><circle cx="502" cy="492" r="3.6" fill="{p.get('btn', '#f4efe3')}" stroke="#0003" stroke-width=".7"/>
 <path d="M290,100 Q320,140 350,100 Z" fill="{inner if p.get('inner') else dd}" opacity=".95"/><path d="M290,100 Q320,140 350,100" stroke="{dd}" fill="none" stroke-width="1"/>
 <path d="{lw}" fill="{l}" stroke="{dd}" stroke-width="1"/><path d="{rw}" fill="{l}" stroke="{dd}" stroke-width="1"/>
 <path d="{li}" fill="{inner}" opacity=".9"/><path d="{ri}" fill="{inner}" opacity=".9"/>
 <path d="{lw}" fill="none" stroke="{stitch}" stroke-width="1" stroke-dasharray="3 3" transform="translate(1,2)" opacity=".8"/><path d="{rw}" fill="none" stroke="{stitch}" stroke-width="1" stroke-dasharray="3 3" transform="translate(-1,2)" opacity=".8"/>
 {label}{bdbtn}{logo}{btn}
</g></svg>'''

PRENDAS = [
 dict(id='camisa-cloking-salvia', nombre='Camisa Cloking salvia', color='#9fb3ad', collar='cutaway', tex='knit', label='CLOKING', stitch='#7f948d'),
 dict(id='camisa-lapinta-rosa', nombre='Camisa La Pinta rosa (fina, verano)', color='#f3d2df', collar='buttondown', tex='poplin', inner='#b9d9ef', stitch='#d9a9bd'),
 dict(id='camisa-rl-rosa', nombre='Camisa Ralph Lauren rosa oxford', color='#f0c8d6', collar='buttondown', tex='oxford', logo='pony', stitch='#d4a3b5'),
 dict(id='camisa-cloking-azul', nombre='Camisa Cloking azul vaquera', color='#b3d4ee', collar='cutaway', tex='denim', label='CLOKING', placket='#8fb7d9', stitch='#7ea6c9'),
]

if __name__ == '__main__':
    out = sys.argv[1]
    with sync_playwright() as pw:
        b = pw.chromium.launch(); pg = b.new_page(viewport={'width': 640, 'height': 640})
        for p in PRENDAS:
            svg = camisa(p); open(f'{out}/{p["id"]}.svg', 'w').write(svg)
            pg.set_content(f'<body style="margin:0">{svg}</body>'); pg.screenshot(path=f'{out}/{p["id"]}.png')
        b.close()
