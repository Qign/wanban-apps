"""Common DEX SDK linkage check, extracted from the existing package checks."""
import re
import struct
import zipfile


def dex(data):
    if len(data) < 112 or data[:4] != b'dex\n':
        raise ValueError('Invalid DEX header')

    def u32(offset):
        return struct.unpack_from('<I', data, offset)[0]

    def uleb(offset):
        value = shift = 0
        while shift < 35:
            b = data[offset]; offset += 1; value |= (b & 127) << shift
            if b < 128:
                return value, offset
            shift += 7
        raise ValueError('Invalid DEX ULEB128')

    strings = []
    for i in range(u32(0x38)):
        _, pos = uleb(u32(u32(0x3c) + i * 4))
        strings.append(data[pos:data.index(0, pos)].decode('utf-8', 'replace'))
    types = [strings[u32(u32(0x44) + i * 4)] for i in range(u32(0x40))]
    protos = []
    for i in range(u32(0x48)):
        _, result, args = struct.unpack_from('<III', data, u32(0x4c) + i * 12)
        params = [] if not args else [types[struct.unpack_from('<H', data, args + 4 + j * 2)[0]] for j in range(u32(args))]
        protos.append('(' + ''.join(params) + ')' + types[result])
    methods, fields = [], []
    for i in range(u32(0x58)):
        owner, proto, name = struct.unpack_from('<HHI', data, u32(0x5c) + i * 8)
        methods.append(types[owner] + '->' + strings[name] + protos[proto])
    for i in range(u32(0x50)):
        owner, kind, name = struct.unpack_from('<HHI', data, u32(0x54) + i * 8)
        fields.append(types[owner] + '->' + strings[name] + ':' + types[kind])
    classes, defined_methods, defined_fields = set(), set(), set()
    for i in range(u32(0x60)):
        off = u32(0x64) + i * 32; classes.add(types[u32(off)]); pos = u32(off + 24)
        if not pos:
            continue
        counts = []
        for _ in range(4):
            value, pos = uleb(pos); counts.append(value)
        for section, count in enumerate(counts):
            index = 0
            for _ in range(count):
                diff, pos = uleb(pos); index += diff; _, pos = uleb(pos)
                if section >= 2:
                    _, pos = uleb(pos); defined_methods.add(methods[index])
                else:
                    defined_fields.add(fields[index])
    return classes, types, methods, fields, defined_methods, defined_fields


def check(package, host_apk):
    with zipfile.ZipFile(package) as bundle:
        _, types, methods, fields, _, _ = dex(bundle.read('app.dex'))
    host_classes, host_methods, host_fields = set(), set(), set()
    with zipfile.ZipFile(host_apk) as bundle:
        for name in bundle.namelist():
            if re.fullmatch(r'classes[0-9]*\.dex', name):
                cs, _, _, _, ms, fs = dex(bundle.read(name))
                host_classes.update(cs); host_methods.update(ms); host_fields.update(fs)
    if not host_classes:
        raise ValueError('No host DEX classes')
    for refs, definitions in ((types, host_classes), (methods, host_methods), (fields, host_fields)):
        missing = {ref for ref in refs if ref.startswith('Ltv/wanban/sdk/')} - definitions
        if missing:
            raise ValueError('Unresolved host SDK references: ' + str(sorted(missing)))
    return {'host_apk': str(host_apk), 'sdk_types': sorted(t for t in types if t.startswith('Ltv/wanban/sdk/')),
            'methods_checked': len(methods), 'fields_checked': len(fields), 'ok': True}
