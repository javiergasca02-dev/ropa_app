# Genera ilustraciones "de tienda" (fondo blanco, plano frontal) de camisas en SVG y PNG.
import sys
from playwright.sync_api import sync_playwright

def shade(hexc, k):
    h = hexc.lstrip('#'); r, g, b = [int(h[i:i+2], 16) for i in (0, 2, 4)]
    f = lambda v: max(0, min(255, int(v * k)))
    return '#%02x%02x%02x' % (f(r), f(g), f(b))

PONY = '''<g transform="translate(396,222) scale(1.15)">
 <path d="M-9,5 C-8,-1 0,-3 5,-1 L8,-8 L12,-8 L10,1 C9,5 7,8 6,14 L3,14 C4,10 2,8 0,9 L-3,15 L-6,15 C-5,11 -8,9 -9,5 Z" fill="#7a4a22"/>
 <path d="M8,-8 L13,-11 L13,-7 Z" fill="#5d3716"/>
 <path d="M-2,-8 L3,-8 L4,-1 L-3,0 Z" fill="#23406f"/><circle cx="0.5" cy="-11" r="2.6" fill="#23406f"/><path d="M-2.4,-12 L3.4,-12" stroke="#fff" stroke-width="1"/>
 <path d="M3,-6 L15,7" stroke="#d9d3c4" stroke-width="1.4" stroke-linecap="round"/><circle cx="16" cy="8" r="1.6" fill="#d9d3c4"/>
 <path d="M-9,4 C-12,2 -13,6 -11,9" stroke="#5d3716" stroke-width="1.3" fill="none"/></g>'''

GANSO = '<g transform="translate(396,214)"><circle r="9" fill="none" stroke="#fff" stroke-width="1.6"/><circle r="9" fill="none" stroke="#7fa6cc" stroke-width=".5"/><path d="M-3,4 C-5,-2 -1,-6 2,-4 C4,-3 3,-1 1,-1 L4,4 Z" fill="#fff" stroke="#7fa6cc" stroke-width=".4"/></g>'


# ---- logos de marca (aproximados, bordados pequeños en el pecho) ----
SKULL = """<g transform="translate(396,218)"><path d="M-9,7 L9,13 M9,7 L-9,13" stroke="#27479a" stroke-width="2.4" stroke-linecap="round"/>
 <circle cx="-9" cy="6.5" r="1.6" fill="#27479a"/><circle cx="9" cy="6.5" r="1.6" fill="#27479a"/><circle cx="-9" cy="13.5" r="1.6" fill="#27479a"/><circle cx="9" cy="13.5" r="1.6" fill="#27479a"/>
 <path d="M-7,-2 C-7,-9 7,-9 7,-2 C7,2 5,3 4,4 L4,7 L-4,7 L-4,4 C-5,3 -7,2 -7,-2 Z" fill="#27479a"/>
 <circle cx="-2.8" cy="-1.5" r="1.8" fill="#fff"/><circle cx="2.8" cy="-1.5" r="1.8" fill="#fff"/><path d="M-1,2 L0,0.5 L1,2 Z" fill="#fff"/><path d="M-2,4.5 V6.5 M0,4.5 V6.5 M2,4.5 V6.5" stroke="#fff" stroke-width=".7"/></g>"""
SPAGNOLO = """<g transform="translate(396,220)"><path d="M-14,-6 Q0,-13 14,-6" fill="none" stroke="#162447" stroke-width="0"/>
 <text x="0" y="-5" font-size="8" font-weight="bold" text-anchor="middle" fill="#162447" font-family="Arial Black,Arial,sans-serif" letter-spacing=".4">SPAGNOLO</text>
 <path d="M-6,13 L6,0 M6,13 L-6,0" stroke="#162447" stroke-width="1.6"/>
 <path d="M-8,1 L-1,-1 L-1,5 L-8,7 Z" fill="#c8102e"/><path d="M-8,3 L-1,1.5 L-1,3.5 L-8,5 Z" fill="#f4c20d"/>
 <path d="M8,1 L1,-1 L1,5 L8,7 Z" fill="#c8102e"/><path d="M8,3 L1,1.5 L1,3.5 L8,5 Z" fill="#f4c20d"/></g>"""
GANSOG = """<g transform="translate(396,216)"><circle r="9.5" fill="none" stroke="#0f5a46" stroke-width="2.2"/><path d="M-3.5,5 C-6,-1 -2,-6 2,-4 C4.5,-3 3.5,-.5 1.5,-.5 L5,5 Z" fill="#0f5a46"/><circle cx="2.4" cy="-4.6" r="1.1" fill="#fff"/></g>"""
KOOPEY = """<g transform="translate(396,224)"><path d="M-9,3 C-9,-3 -3,-5 0,-3 C3,-5 8,-4 9,0 C10,3 8,5 6,5 L6,8 L3,8 L3,5 L-3,5 L-3,8 L-6,8 L-6,5 C-8,5 -9,4 -9,3 Z" fill="#161d33"/></g>"""
FABRICA = """<text x="396" y="222" font-size="8.5" font-weight="bold" text-anchor="middle" fill="#1d3f8f" font-family="Georgia,serif" letter-spacing=".5">J.G.</text>"""

def label_svg(txt, bg, fg='#fff', w=52, size=7.6):
    return (f'<rect x="{320-w/2}" y="88" width="{w}" height="12" rx="2" fill="{bg}" stroke="#0006" stroke-width=".6"/>'
            f'<text x="320" y="96.8" font-size="{size}" text-anchor="middle" fill="{fg}" font-family="Georgia,serif" letter-spacing=".8">{txt}</text>')

def camisa(p):
    c = p['color']; d = shade(c, .86); dd = shade(c, .70); l = shade(c, 1.06)
    inner = p.get('inner', shade(c, .8))
    cut = p.get('collar') == 'cutaway'
    openneck = p.get('open', False)
    body = "M212,124 C206,180 204,230 202,262 C198,360 194,470 192,558 Q320,586 448,558 C446,470 442,360 438,262 C436,230 434,180 428,124 Q380,106 340,102 L300,102 Q260,106 212,124 Z"
    slL = "M212,124 C184,190 128,330 92,452 L160,482 C176,410 196,330 202,262 C206,220 210,170 212,124 Z"
    slR = "M428,124 C456,190 512,330 548,452 L480,482 C464,410 444,330 438,262 C434,220 430,170 428,124 Z"
    cfL = "M92,452 L160,482 L150,518 L80,488 Z"; cfR = "M548,452 L480,482 L490,518 L560,488 Z"
    french = p.get('cuff') == 'french'
    if french:
        cfL = "M90,450 L162,481 L146,534 L70,502 Z"; cfR = "M550,450 L478,481 L494,534 L570,502 Z"
    tex = p.get('tex', 'poplin')
    freq = {'poplin': .9, 'oxford': .6, 'denim': .5, 'knit': .4}[tex]
    op = {'poplin': .03, 'oxford': .08, 'denim': .12, 'knit': .07}[tex]
    pop = p.get('popover', False)
    ys = (152, 182) if pop else ((200, 268, 336, 404, 472, 540) if openneck else (168, 240, 312, 384, 456, 528))
    hl = p.get('hl', 1.0)
    french = p.get('cuff') == 'french'
    bcuff = p.get('btn', '#f2ecdd')
    cuffbtn = ((f'<g><circle cx="116" cy="492" r="5.5" fill="#c9ccd2" stroke="#6a6f78" stroke-width=".8"/><circle cx="114.5" cy="490.5" r="1.6" fill="#fff" opacity=".8"/></g>'
                f'<g><circle cx="524" cy="492" r="5.5" fill="#c9ccd2" stroke="#6a6f78" stroke-width=".8"/><circle cx="522.5" cy="490.5" r="1.6" fill="#fff" opacity=".8"/></g>'
                f'<path d="M94,458 L160,485 M546,458 L480,485" stroke="#0003" stroke-width="1.2"/>') if french else
               (f'<circle cx="142" cy="496" r="3.8" fill="{bcuff}" stroke="#0004" stroke-width=".7"/><circle cx="498" cy="496" r="3.8" fill="{bcuff}" stroke="#0004" stroke-width=".7"/>'))
    stitch = p.get('stitch', shade(c, .78))
    bc = p.get('btn', '#f2ecdd')
    btn = ''.join(
        f'<circle cx="320" cy="{y}" r="5.8" fill="{bc}" stroke="#0004" stroke-width=".8"/><circle cx="320" cy="{y}" r="3.6" fill="none" stroke="#0002" stroke-width=".6"/>'
        f'<circle cx="318.5" cy="{y-1.3}" r=".8" fill="#0006"/><circle cx="321.5" cy="{y-1.3}" r=".8" fill="#0006"/><circle cx="318.5" cy="{y+1.3}" r=".8" fill="#0006"/><circle cx="321.5" cy="{y+1.3}" r=".8" fill="#0006"/>'
        for y in ys)
    plk = p.get('placket'); top = 170 if openneck else 128
    plkrect = f'<rect x="304" y="{top}" width="32" height="440" fill="{plk}" opacity=".6"/>' if plk else ''
    if pop:
        plkrect = (f'<rect x="304" y="116" width="32" height="98" fill="{l}" stroke="{stitch}" stroke-width="1"/>'
                   f'<rect x="309" y="196" width="22" height="16" fill="none" stroke="{stitch}" stroke-width="1.2"/><path d="M309,196 L331,212 M331,196 L309,212" stroke="{stitch}" stroke-width="1.2"/>')
    stitch = p.get('stitch', shade(c, .78))
    bdbtn = '' if cut else f'<circle cx="264" cy="156" r="3.6" fill="{bc}" stroke="#0004" stroke-width=".6"/><circle cx="376" cy="156" r="3.6" fill="{bc}" stroke="#0004" stroke-width=".6"/>'
    leaf = "M305,99 C293,95 280,100 271,109 L270,135 C287,131 304,123 317,115 L316,108 C314,104 310,100 305,99 Z"
    stitchleaf = "M304,102 C293,99 282,103 275,111 L274,129 C288,126 302,119 312,113"
    band = f'<path d="M310,106 L330,106 L330,126 Q320,130 310,126 Z" fill="{l}" stroke="{dd}" stroke-width="1"/>' + (f'<circle cx="320" cy="116" r="3.2" fill="{bc}" stroke="#0004" stroke-width=".7"/>' if not openneck else '')
    backin = f'<path d="M304,100 Q320,94 336,100 L335,110 Q320,116 305,110 Z" fill="{inner}"/><path d="M304,100 Q320,94 336,100" stroke="{dd}" fill="none" stroke-width="1"/>'
    vopen = f'<path d="M310,104 L330,104 L320,142 Z" fill="{inner}"/><path d="M310,104 L320,142 L330,104" stroke="{dd}" fill="none" stroke-width="1"/>' if openneck else ''
    leafgrad = f'<linearGradient id="lg" x1="0" x2="1" y1="0" y2="1"><stop offset="0" stop-color="{shade(c, 1.10)}"/><stop offset="1" stop-color="{shade(c, .93)}"/></linearGradient>'
    lbtn = f'<circle cx="274" cy="125" r="2.4" fill="{bc}" stroke="#0004" stroke-width=".6"/>' if not cut else ''
    bandcollar = (f'<path d="M282,106 Q320,86 358,106 L354,128 Q320,146 286,128 Z" fill="{l}" stroke="{dd}" stroke-width="1"/>'
                  f'<path d="M296,108 Q320,98 344,108 Q320,132 296,108 Z" fill="{inner}" stroke="{dd}" stroke-width=".8"/>'
                  f'<path d="M286,112 Q320,93 354,112" fill="none" stroke="{stitch}" stroke-width="1" stroke-dasharray="3 3"/>')
    collar0 = (f'{backin}{vopen}{band}'
              f'<g><path d="{leaf}" fill="url(#lg)" stroke="{dd}" stroke-width="1"/><path d="{stitchleaf}" fill="none" stroke="{stitch}" stroke-width="1" stroke-dasharray="3 3" opacity=".8"/>{lbtn}</g>'
              f'<g transform="translate(640,0) scale(-1,1)"><path d="{leaf}" fill="url(#lg)" stroke="{dd}" stroke-width="1"/><path d="{stitchleaf}" fill="none" stroke="{stitch}" stroke-width="1" stroke-dasharray="3 3" opacity=".8"/>{lbtn}</g>')
    collar = bandcollar if p.get('collar') == 'band' else collar0
    neck = leafgrad
    # puño doblado (camisa vaquera): se ve el interior más claro
    st = p.get('stripe')
    tile = p.get('tile')
    stripe_defs = ''
    body_st = sl_st = sr_st = ''
    if st:
        col, w, per = st
        stripe_defs = ''.join(f'<pattern id="{i}" width="{per}" height="20" patternUnits="userSpaceOnUse" patternTransform="{tr}"><rect x="{(per-w)/2}" width="{w}" height="20" fill="{col}"/></pattern>'
                              for i, tr in (('sp', ''), ('sl', 'rotate(19.6)'), ('sr', 'rotate(-19.6)')))
        body_st = '<rect x="180" y="90" width="280" height="510" fill="url(#sp)"/>'
        sl_st = '<rect x="70" y="100" width="160" height="430" fill="url(#sl)"/>'
        sr_st = '<rect x="410" y="100" width="160" height="430" fill="url(#sr)"/>'
    if tile:
        tw, th, tsvg = tile
        stripe_defs = ''.join(f'<pattern id="{i}" width="{tw}" height="{th}" patternUnits="userSpaceOnUse" patternTransform="{tr}">{tsvg}</pattern>'
                              for i, tr in (('sp', ''), ('sl', 'rotate(19.6)'), ('sr', 'rotate(-19.6)')))
        body_st = '<rect x="180" y="90" width="280" height="510" fill="url(#sp)"/>'
        sl_st = '<rect x="70" y="100" width="160" height="430" fill="url(#sl)"/>'
        sr_st = '<rect x="410" y="100" width="160" height="430" fill="url(#sr)"/>'
    pocket = ''
    if p.get('pocket'):
        pocket = (f'<path d="M352,198 L400,198 L400,240 L376,250 L352,240 Z" fill="#000" opacity=".05"/>'
                  f'<path d="M352,198 L400,198 L400,240 L376,250 L352,240 Z" fill="none" stroke="{stitch}" stroke-width="1.3"/>'
                  f'<path d="M355,202 L397,202 L397,238 L376,246 L355,238 Z" fill="none" stroke="{stitch}" stroke-width=".8" stroke-dasharray="3 2"/>')
    fold = ''
    if p.get('rolled'):
        fold = (f'<path d="M92,452 L160,482 L156,498 L88,468 Z" fill="{shade(c, 1.12)}"/><path d="M548,452 L480,482 L484,498 L552,468 Z" fill="{shade(c, 1.12)}"/>')
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 640" width="640" height="640">
<defs>
 <linearGradient id="g" x1="0" x2="1"><stop offset="0" stop-color="#000" stop-opacity=".12"/><stop offset=".3" stop-color="#fff" stop-opacity=".12"/><stop offset=".7" stop-color="#000" stop-opacity=".02"/><stop offset="1" stop-color="#000" stop-opacity=".14"/></linearGradient>
 <filter id="t" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency="{freq} {freq*(0.5 if tex=='knit' else 1)}" numOctaves="2" seed="4"/><feColorMatrix values="0 0 0 0 0  0 0 0 0 0  0 0 0 0 0  {op*2} 0 0 0 0"/></filter>
 <filter id="f" x="0" y="0" width="100%" height="100%" color-interpolation-filters="sRGB"><feTurbulence type="fractalNoise" baseFrequency="0.006 0.011" numOctaves="3" seed="{p.get('seed', 7)}" result="n"/>
   <feDiffuseLighting in="n" surfaceScale="5" diffuseConstant="1.15" lighting-color="#fff" result="l"><feDistantLight azimuth="235" elevation="58"/></feDiffuseLighting></filter>
 <filter id="sh" x="-10%" y="-10%" width="120%" height="125%"><feGaussianBlur stdDeviation="9"/></filter>
 <filter id="bl"><feGaussianBlur stdDeviation="2.2"/></filter>
 {neck}{stripe_defs}<clipPath id="cb"><path d="{body}"/></clipPath><clipPath id="cl"><path d="{slL}"/></clipPath><clipPath id="cr"><path d="{slR}"/></clipPath>
</defs>
<rect width="640" height="640" fill="#fff"/>
<ellipse cx="320" cy="584" rx="200" ry="14" fill="#000" opacity=".16" filter="url(#sh)"/>
<g>
 <path d="{slL}" fill="{c}"/><path d="{slR}" fill="{c}"/><path d="{body}" fill="{c}"/>
 <g clip-path="url(#cb)">
   <rect x="180" y="90" width="280" height="510" filter="url(#f)" style="mix-blend-mode:multiply" opacity=".2"/>
   {body_st}<rect x="180" y="90" width="280" height="510" filter="url(#t)"/><rect x="180" y="90" width="280" height="510" fill="url(#g)"/>
   <g filter="url(#bl)" fill="none" stroke-linecap="round">
    <path d="M214,132 C240,200 236,236 204,262" stroke="{dd}" stroke-width="3" opacity=".55"/><path d="M426,132 C400,200 404,236 436,262" stroke="{dd}" stroke-width="3" opacity=".55"/>
    <path d="M250,290 C290,340 282,420 236,530" stroke="{dd}" stroke-width="9" opacity=".13"/><path d="M398,280 C356,340 362,430 404,540" stroke="{dd}" stroke-width="9" opacity=".13"/>
    <path d="M226,400 C280,414 340,424 420,402" stroke="#fff" stroke-width="9" opacity="{.18*hl:.2f}"/><path d="M230,440 C290,450 350,456 416,440" stroke="{dd}" stroke-width="5" opacity=".10"/>
    <path d="M270,170 C262,210 268,250 286,290" stroke="{dd}" stroke-width="5" opacity=".10"/><path d="M372,170 C380,210 374,250 356,290" stroke="{dd}" stroke-width="5" opacity=".10"/>
   </g>
   {plkrect}
   <path d="M306,{top} L306,{210 if pop else 570} M334,{top} L334,{210 if pop else 570}" stroke="{stitch}" stroke-width="1.2" stroke-dasharray="4 3" fill="none"/>
   <path d="M194,544 Q320,572 446,544" stroke="{stitch}" stroke-width="1.2" stroke-dasharray="4 3" fill="none"/>
   <path d="M212,160 C250,178 390,178 428,160" stroke="{dd}" stroke-width="1" fill="none" opacity=".35"/>
 </g>
 <g clip-path="url(#cl)"><rect x="70" y="100" width="160" height="430" filter="url(#f)" style="mix-blend-mode:multiply" opacity=".2"/>{sl_st}<rect x="70" y="100" width="160" height="430" filter="url(#t)"/><rect x="70" y="100" width="160" height="430" fill="url(#g)"/>
   <g filter="url(#bl)" fill="none"><path d="M196,210 C168,300 140,380 116,450" stroke="{dd}" stroke-width="8" opacity=".12"/><path d="M170,300 C150,340 132,380 120,420" stroke="#fff" stroke-width="5" opacity="{.2*hl:.2f}"/><path d="M186,380 C176,400 170,420 166,440" stroke="{dd}" stroke-width="3" opacity=".3"/></g>
   <path d="M208,130 C204,180 200,230 200,262" stroke="{dd}" stroke-width="1.2" opacity=".5" fill="none"/></g>
 <g clip-path="url(#cr)"><rect x="410" y="100" width="160" height="430" filter="url(#f)" style="mix-blend-mode:multiply" opacity=".2"/>{sr_st}<rect x="410" y="100" width="160" height="430" filter="url(#t)"/><rect x="410" y="100" width="160" height="430" fill="url(#g)"/>
   <g filter="url(#bl)" fill="none"><path d="M444,210 C472,300 500,380 524,450" stroke="{dd}" stroke-width="8" opacity=".12"/><path d="M470,300 C490,340 508,380 520,420" stroke="#fff" stroke-width="5" opacity="{.2*hl:.2f}"/><path d="M454,380 C464,400 470,420 474,440" stroke="{dd}" stroke-width="3" opacity=".3"/></g>
   <path d="M432,130 C436,180 440,230 440,262" stroke="{dd}" stroke-width="1.2" opacity=".5" fill="none"/></g>
 <path d="{cfL}" fill="{d}"/><path d="{cfR}" fill="{d}"/>{fold}
 <path d="M160,482 L150,518 M480,482 L490,518" stroke="{dd}" stroke-width="1.2" opacity=".6"/>
 <path d="M94,458 L156,486" stroke="{stitch}" stroke-width="1.1" stroke-dasharray="4 3"/><path d="M546,458 L484,486" stroke="{stitch}" stroke-width="1.1" stroke-dasharray="4 3"/>
 {cuffbtn}
 {collar}
 {label_svg(p['label'], p['label_bg'], p.get('label_fg', '#fff'), p.get('label_w', 52), p.get('label_size', 7.6))}
 {pocket}{p.get('logo_svg', '')}{PONY if p.get('logo') == 'pony' else ''}{GANSO if p.get('logo') == 'ganso' else ''}{btn}
</g></svg>'''

PRENDAS = [
 dict(id='camisa-cloking-salvia', color='#9fb3ad', collar='cutaway', tex='knit', stitch='#7f948d', label='CLOKING', label_bg='#1d2433', seed=3),
 dict(id='camisa-lapinta-rosa', color='#f3d2df', collar='buttondown', tex='poplin', inner='#b9d9ef', stitch='#d9a9bd', label='LA PINTA', label_bg='#1f56b4', label_w=44, seed=5),
 dict(id='camisa-rl-rosa', color='#f0c8d6', collar='buttondown', tex='oxford', logo='pony', stitch='#d4a3b5', label='RALPH LAUREN', label_bg='#14233f', label_w=54, label_size=5.2, seed=9),
 dict(id='camisa-cloking-azul', color='#b3d4ee', collar='cutaway', tex='denim', placket='#8fb7d9', stitch='#7ea6c9', label='CLOKING', label_bg='#1d2433', open=True, rolled=True, seed=11),
 dict(id='camisa-alvaromoreno-lino', color='#c6d9f2', collar='band', popover=True, tex='oxford', stitch='#9db6d8', label='ÁLVARO MORENO', label_bg='#efe6d2', label_fg='#2b2b2b', label_w=62, label_size=5.2, seed=13),
 dict(id='camisa-primark-negra', color='#16191e', collar='cutaway', tex='poplin', stitch='#3a414c', btn='#0b0c0f', label='PRIMARK', label_bg='#ffffff', label_fg='#111', label_w=40, hl=.7, seed=15),
 dict(id='camisa-rayas-rosa', color='#f6efef', collar='buttondown', tex='oxford', stripe=('#f3b1c0', 27, 56), stitch='#d9b8c0', btn='#ffffff', label='SIN MARCA', label_bg='#9aa3ad', label_w=50, seed=17),
 dict(id='camisa-elganso-lino', color='#eef3f9', collar='cutaway', tex='oxford', stripe=('#a9cdee', 3, 7), inner='#8fb7dc', stitch='#a9c1d8', logo='ganso', rolled=True, label='EL GANSO', label_bg='#efe6d2', label_fg='#7a1f2b', label_w=50, seed=19),
 dict(id='camisa-kiabi-negra', color='#16191e', collar='cutaway', tex='poplin', stitch='#3a414c', btn='#0b0c0f', label='KIABI', label_bg='#1b2a4a', label_w=40, hl=.7, seed=21),
 dict(id='camisa-primark-blanca', color='#ffffff', collar='cutaway', tex='poplin', stitch='#c9c9c6', hl=1.6, label='PRIMARK', label_bg='#0f1f3d', label_w=42, seed=23),
 dict(id='camisa-bananarepublic-rayas', color='#f1e9d8', collar='cutaway', tex='oxford', stitch='#c9bda4', label='BANANA REPUBLIC', label_bg='#efe6d2', label_fg='#222', label_w=70, label_size=4.6, seed=25, tile=(44, 20, '<rect x="6" width="1.7" height="20" fill="#c9605a"/><rect x="9.5" width="1" height="20" fill="#2b3a5c"/><rect x="24" width="1.7" height="20" fill="#c9605a"/><rect x="27.5" width="1" height="20" fill="#2b3a5c"/><rect x="38" width=".8" height="20" fill="#b9a98b"/>')),
 dict(id='camisa-scalpers-blanca', color='#ffffff', collar='buttondown', tex='oxford', stitch='#cfd3dc', hl=1.6, label='SCALPERS', label_bg='#121b34', label_w=48, label_size=6.4, logo_svg=SKULL, seed=27),
 dict(id='camisa-koopey-cuadros', color='#ffffff', collar='cutaway', popover=True, tex='oxford', stitch='#a9bfdc', label='KOOPEY', label_bg='#8e9298', label_w=46, label_size=6.4, logo_svg=KOOPEY, seed=29, tile=(26, 26, '<rect x="0" y="0" width="1.6" height="26" fill="#4a78c8" opacity=".85"/><rect x="0" y="0" width="26" height="1.6" fill="#4a78c8" opacity=".85"/><rect x="12" y="0" width="1.2" height="26" fill="#8fb1e3" opacity=".7"/><rect x="0" y="12" width="26" height="1.2" fill="#8fb1e3" opacity=".7"/>')),
 dict(id='camisa-vanheusen-cuadros', color='#f5f6f7', collar='buttondown', tex='oxford', stitch='#b9b7b9', pocket=True, label='VAN HEUSEN', label_bg='#1b2a4a', label_w=56, label_size=5.6, seed=31, tile=(8, 8, '<rect x="0" y="0" width="2.6" height="8" fill="#4a90ad" opacity=".75"/><rect x="0" y="0" width="8" height="2" fill="#6b1d2b" opacity=".8"/><rect x="0" y="4.2" width="8" height="1" fill="#6b1d2b" opacity=".35"/>')),
 dict(id='camisa-elganso-rosa', color='#fdf6f8', collar='cutaway', tex='oxford', inner='#2a6f58', stitch='#e3c2cc', logo_svg=GANSOG, label='GANSO Green', label_bg='#ffffff', label_fg='#1b2a4a', label_w=58, label_size=5.6, seed=33, tile=(7, 20, '<rect x="1" width="3.2" height="20" fill="#f3b3c8"/>')),
 dict(id='camisa-cloking-menta', color='#c5ebdc', collar='cutaway', tex='knit', stitch='#9ac6b5', label='CLOKING', label_bg='#1d2b52', label_w=44, seed=35),
 dict(id='camisa-lafabrica-blanca', color='#ffffff', hl=1.6, collar='cutaway', tex='poplin', cuff='french', stitch='#d4d4d0', logo_svg=FABRICA, label='LA FÁBRICA', label_bg='#1d3f8f', label_w=52, label_size=6.4, seed=37),
 dict(id='camisa-spagnolo-azul', color='#b9d1ee', collar='buttondown', tex='oxford', logo_svg=SPAGNOLO, stitch='#8fadd3', label='SPAGNOLO', label_bg='#162447', label_w=52, label_size=6.6, seed=39),
]

if __name__ == '__main__':
    out = sys.argv[1]
    with sync_playwright() as pw:
        b = pw.chromium.launch(); pg = b.new_page(viewport={'width': 640, 'height': 640})
        for p in PRENDAS:
            svg = camisa(p)
            pg.set_content(f'<body style="margin:0">{svg}</body>'); pg.screenshot(path=f'{out}/{p["id"]}.png')
        b.close()
