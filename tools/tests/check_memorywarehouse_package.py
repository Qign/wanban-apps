#!/usr/bin/env python3
"""Check WBA integrity and SDK references against an actual host APK."""
import argparse
import hashlib
import json
from pathlib import Path
import struct
import zipfile

ROOT = Path(__file__).resolve().parents[2]

def dex(data):
    def u32(offset): return struct.unpack_from('<I', data, offset)[0]
    def uleb(offset):
        value = shift = 0
        while True:
            b = data[offset]; offset += 1; value |= (b & 127) << shift
            if b < 128: return value, offset
            shift += 7
    assert data[:4] == b'dex\n'
    strings = []
    for i in range(u32(0x38)):
        _, pos = uleb(u32(u32(0x3c)+i*4))
        strings.append(data[pos:data.index(0, pos)].decode('utf-8', 'replace'))
    types = [strings[u32(u32(0x44)+i*4)] for i in range(u32(0x40))]
    protos = []
    for i in range(u32(0x48)):
        _, result, args = struct.unpack_from('<III', data, u32(0x4c)+i*12)
        params = [] if not args else [types[struct.unpack_from('<H', data, args+4+j*2)[0]] for j in range(u32(args))]
        protos.append('('+''.join(params)+')'+types[result])
    methods, fields = [], []
    for i in range(u32(0x58)):
        owner, proto, name = struct.unpack_from('<HHI', data, u32(0x5c)+i*8)
        methods.append(types[owner]+'->'+strings[name]+protos[proto])
    for i in range(u32(0x50)):
        owner, kind, name = struct.unpack_from('<HHI', data, u32(0x54)+i*8)
        fields.append(types[owner]+'->'+strings[name]+':'+types[kind])
    classes, defined_methods, defined_fields = set(), set(), set()
    for i in range(u32(0x60)):
        off = u32(0x64)+i*32; classes.add(types[u32(off)]); pos = u32(off+24)
        if not pos: continue
        counts = []
        for _ in range(4):
            value, pos = uleb(pos); counts.append(value)
        for section, count in enumerate(counts):
            index = 0
            for _ in range(count):
                diff, pos = uleb(pos); index += diff; _, pos = uleb(pos)
                if section >= 2:
                    _, pos = uleb(pos); defined_methods.add(methods[index])
                else: defined_fields.add(fields[index])
    return classes, types, methods, fields, defined_methods, defined_fields

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--host-apk', type=Path, required=True)
    args = parser.parse_args()
    source = json.loads((ROOT/'src/apps/memorywarehouse/manifest.json').read_text(encoding='utf-8'))['items'][0]
    row = next(i for i in json.loads((ROOT/'sources/apps/index.json').read_text(encoding='utf-8'))['items'] if i['id'] == source['id'])
    package = ROOT/'apps'/row['file']; data = package.read_bytes()
    digest = hashlib.sha256(data).hexdigest()
    assert row['version'] == source['version'] and row['size'] == len(data) and row['sha256'] == digest
    assert {k:v for k,v in row.items() if k not in ('file','size','sha256')} == source
    with zipfile.ZipFile(package) as z:
        assert z.testzip() is None and set(z.namelist()) == {'manifest.json','app.dex'}
        assert json.loads(z.read('manifest.json'))['items'][0] == source
        classes, types, methods, fields, _, _ = dex(z.read('app.dex'))
    assert 'L'+source['entry'].replace('.','/')+';' in classes
    assert not any(n.startswith(('Ltv/wanban/sdk/','Landroid/','Ljava/awt/')) or 'Checks' in n or 'Desktop' in n for n in classes)
    host_classes, host_methods, host_fields = set(), set(), set()
    with zipfile.ZipFile(args.host_apk) as z:
        for name in z.namelist():
            if name.startswith('classes') and name.endswith('.dex'):
                cs, _, _, _, ms, fs = dex(z.read(name)); host_classes.update(cs); host_methods.update(ms); host_fields.update(fs)
    prefix = 'Ltv/wanban/sdk/'
    sdk_types = {n for n in types if n.startswith(prefix)}
    sdk_methods = {n for n in methods if n.startswith(prefix)}
    sdk_fields = {n for n in fields if n.startswith(prefix)}
    assert not sdk_types-host_classes, sorted(sdk_types-host_classes)
    assert not sdk_methods-host_methods, sorted(sdk_methods-host_methods)
    assert not sdk_fields-host_fields, sorted(sdk_fields-host_fields)
    old = ROOT/'apps/tv.wanban.memorywarehouse/0.1.3.wba'
    assert hashlib.sha256(old.read_bytes()).hexdigest() == 'a9134b9209150669088a9307d42115db9855ee614bef0a347a956efc0a1efca5'
    report = {'version':source['version'],'package_size':len(data),'sha256':digest,'host_apk':str(args.host_apk),
              'sdk_types':sorted(sdk_types),'sdk_methods':sorted(sdk_methods),'sdk_fields':sorted(sdk_fields),
              'old_package_unchanged':True,'sdk_bundled':False,'desktop_or_test_classes_bundled':False}
    dest = ROOT/'build/memorywarehouse-check'/('package-'+args.host_apk.stem+'.json')
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    print('PASS package and actual host SDK linkage: '+args.host_apk.name+'; '+str(len(data))+' bytes; '+digest)

if __name__ == '__main__': main()
