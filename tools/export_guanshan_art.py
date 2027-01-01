"""Export the approved FigCraft vector illustration, without baking UI text into it."""
import json, zipfile, pathlib, sys, struct, gzip
source=pathlib.Path(sys.argv[1])
out=pathlib.Path(sys.argv[2]); out.mkdir(parents=True,exist_ok=True)
d=json.loads(zipfile.ZipFile(source).read('document.json')); nodes=d['nodes']; defs=[]
def color(c):
    return '#'+''.join(f'{round(c.get(k,0)*255):02x}' for k in ('r','g','b'))
def paint(p,w,h):
    if p.get('type')=='gradient':
        name='g'+str(len(defs)); a=p.get('from',[0,0]); b=p.get('to',[0,1])
        stops=''.join(f'<stop offset="{s["position"]}" stop-color="{color(s["color"])}" stop-opacity="{s["color"].get("a",1)}"/>' for s in p['stops'])
        defs.append(f'<linearGradient id="{name}" x1="{a[0]}" y1="{a[1]}" x2="{b[0]}" y2="{b[1]}">{stops}</linearGradient>')
        return f'url(#{name})'
    return color(p.get('color',{}))
def path(net):
    vs=net['vertices']; segs=net['segments']; result=[]; last=None
    for s in segs:
        a,b=vs[s['a']],vs[s['b']]
        if last!=s['a']: result.append(f'M{a["x"]},{a["y"]}')
        ta=s.get('ta',[0,0]); tb=s.get('tb',[0,0])
        if any(ta+tb): result.append(f'C{a["x"]+ta[0]},{a["y"]+ta[1]} {b["x"]+tb[0]},{b["y"]+tb[1]} {b["x"]},{b["y"]}')
        else: result.append(f'L{b["x"]},{b["y"]}')
        last=s['b']
    return ' '.join(result)
def node(id):
    n=nodes[str(id)]
    if n.get('visible',True)==False or n.get('type')=='text': return ''
    w=n.get('width',0); h=n.get('height',0); typ=n.get('type')
    transform=n.get('transform',[1,0,0,1,0,0]); attrs=f'transform="matrix({" ".join(map(str,transform))})" opacity="{n.get("opacity",1)}"'
    shape=''
    if typ in ('rectangle','frame','component'): shape=f'<rect width="{w}" height="{h}"/>'
    elif typ=='ellipse': shape=f'<ellipse cx="{w/2}" cy="{h/2}" rx="{w/2}" ry="{h/2}"/>'
    elif typ=='vector':
        net=n.get('network',d['vectors'][n['vectorRef']] if 'vectorRef' in n else {})
        shape=f'<path d="{path(net)}"/>'
    body=[]
    for key in ('fills','strokes'):
        for p in n.get(key,[]):
            if not p.get('visible',True):continue
            alpha=p.get('opacity',1)*p.get('color',{}).get('a',1)
            extra=f'fill="{paint(p,w,h)}"' if key=='fills' else f'fill="none" stroke="{paint(p,w,h)}" stroke-width="{n.get("stroke",{}).get("weight",1)}" stroke-linejoin="round"'
            body.append(f'<g {extra} opacity="{alpha}">{shape}</g>')
    body.extend(node(i) for i in n.get('children',[]))
    return f'<g {attrs}>{"".join(body)}</g>'
body=node(2489)
svg=f'<svg xmlns="http://www.w3.org/2000/svg" width="1280" height="720" viewBox="0 0 1920 1080"><defs>{"".join(defs)}</defs>{body}</svg>'
dest=out/'关山争雄-首页山河-v1.svg'
if dest.exists() and dest.read_text(encoding='utf-8')!=svg:raise SystemExit('Different existing art; choose another version')
dest.write_text(svg,encoding='utf-8'); print(dest)
# A tiny native Canvas command stream, not an SVG renderer dependency.
# Shapes keep their original curves and gradients; the app rasterizes once.
commands=[]
def binary_node(id):
    n=nodes[str(id)]
    if n.get('visible',True)==False or n.get('type')=='text':return
    typ=n.get('type'); kind={'rectangle':0,'ellipse':1,'vector':2}.get(typ)
    if kind is not None:
        for key in ('fills','strokes'):
            for p in n.get(key,[]):
                if not p.get('visible',True):continue
                commands.append((n,p,kind,key=='strokes'))
    for child in n.get('children',[]):binary_node(child)
binary_node(2489)
data=bytearray(struct.pack('>ii',0x47535631,len(commands)))
def write(fmt,*args):data.extend(struct.pack('>'+fmt,*args))
def argb(c,alpha=1):
    vals=[max(0,min(255,round(c.get('a',1)*alpha*255)))]+[round(c.get(k,0)*255) for k in ('r','g','b')]
    return (vals[0]<<24)|(vals[1]<<16)|(vals[2]<<8)|vals[3]
for n,p,kind,stroke in commands:
    write('B8f',kind,n.get('width',0),n.get('height',0),*n.get('transform',[1,0,0,1,0,0]))
    gradient=p.get('type')=='gradient'; write('Bf',int(stroke)+2*int(gradient),n.get('stroke',{}).get('weight',1))
    alpha=p.get('opacity',1)*n.get('opacity',1)
    if gradient:
        write('4fH',*p.get('from',[0,0]),*p.get('to',[0,1]),len(p['stops']))
        for stop in p['stops']:write('fI',stop['position'],argb(stop['color'],alpha))
    else:write('I',argb(p.get('color',{}),alpha))
    if kind==2:
        net=n.get('network',d['vectors'][n['vectorRef']] if 'vectorRef' in n else {}); vs=net['vertices']; last=None; parts=[]
        for seg in net['segments']:
            a,b=vs[seg['a']],vs[seg['b']]; ta=seg.get('ta',[0,0]);tb=seg.get('tb',[0,0])
            if last!=seg['a']:parts.append((0,[a['x'],a['y']]))
            parts.append((2,[a['x']+ta[0],a['y']+ta[1],b['x']+tb[0],b['y']+tb[1],b['x'],b['y']]) if any(ta+tb) else (1,[b['x'],b['y']]))
            last=seg['b']
        write('H',len(parts))
        for op,values in parts:write('B'+'f'*len(values),op,*values)
native=out/'关山争雄-首页山河-v1.gsv.gz'; compressed=gzip.compress(bytes(data),mtime=0)
if native.exists() and native.read_bytes()!=compressed:raise SystemExit('Different existing native art; choose another version')
native.write_bytes(compressed);print(f'Native Canvas vector: {len(compressed)} bytes')
if len(sys.argv)>3:
    title=gzip.decompress(pathlib.Path(sys.argv[3]).read_bytes())
    if title[:4]!=data[:4]:raise SystemExit('Invalid title outline')
    count=len(commands)+struct.unpack('>i',title[4:8])[0]
    composed=gzip.compress(bytes(data[:4])+struct.pack('>i',count)+bytes(data[8:])+title[8:],mtime=0)
    dest=out/'关山争雄-首页合成-v2.gsv.gz'
    if dest.exists() and dest.read_bytes()!=composed:raise SystemExit('Different existing composed art; choose a new version')
    dest.write_bytes(composed);print(f'Composed native vector: {len(composed)} bytes')
