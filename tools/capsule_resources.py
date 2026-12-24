"""Resources of the download capsule: two drawables and a layout, compiled and appended to Chromium's resource table.

SystemUI and RemoteViews load these from outside the browser process, so they have to be real resources; Chromium's own
table cannot be rebuilt from source here, so the entries are added to the binary table behind the last id of their type.
"""
import re
import struct
import subprocess
import tempfile
import zipfile
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
JAVA = REPO / 'coui/java/org/chromium/chrome/browser/coui'
PACKAGE, TYPE_SPEC, TYPE, STRING_POOL = 0x0200, 0x0202, 0x0201, 0x0001
NO_ENTRY, TYPE_STRING = 0xFFFFFFFF, 3
DOWNLOAD_ICON = 57
FRAMES, FRAME_MS, DIMMEST = 14, 80, 0.2
MANIFEST = '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="obreeze.capsule"/>'
XMLNS = 'xmlns:android="http://schemas.android.com/apk/res/android"'


def glyph():
    """SVG path of the MIUIX download symbol in a 24x24 box, from the generated MiuixIcons.java."""
    text = re.search(rf'case {DOWNLOAD_ICON}: return "([^"]*)"', (JAVA / 'MiuixIcons.java').read_text())[1]
    codes = [int(code, 16) for code in re.findall(r'\\u([0-9a-f]{4})', text)]
    path, at = [], 0
    while at < len(codes):
        letter, count = {0: ('M', 2), 1: ('L', 2), 3: ('Z', 0), 4: ('Q', 4)}[codes[at]]
        path.append(letter + ' '.join(f'{(code - 8000) / 1000:g}' for code in codes[at + 1:at + 1 + count]))
        at += 1 + count
    return ''.join(path)


def vector(alpha, namespace=''):
    return (f'<vector {namespace} android:width="24dp" android:height="24dp" android:viewportWidth="24" '
            f'android:viewportHeight="24"><path android:fillColor="#ffffffff" android:fillAlpha="{alpha:.2f}" '
            f'android:pathData="{glyph()}"/></vector>')


def blinking():
    """One second of fading out and in again; SystemUI starts and loops it."""
    half = FRAMES // 2
    levels = [1 - (1 - DIMMEST) * min(i, FRAMES - i) / half for i in range(FRAMES)]
    items = ''.join(f'<item android:duration="{FRAME_MS}">{vector(level)}</item>' for level in levels)
    return f'<animation-list {XMLNS} android:oneshot="false">{items}</animation-list>'


def compile_resources(aapt2, android_jar):
    """{(type, name): binary XML}; the names sort in the order of the ids."""
    with tempfile.TemporaryDirectory() as folder:
        res = Path(folder) / 'res'
        (res / 'drawable').mkdir(parents=True)
        (res / 'layout').mkdir()
        (res / 'drawable/capsule_blink.xml').write_text(blinking())
        (res / 'drawable/capsule_still.xml').write_text(vector(1, XMLNS))
        (res / 'layout/capsule_card.xml').write_text((REPO / 'res/capsule/card.xml').read_text())
        manifest = Path(folder) / 'AndroidManifest.xml'
        manifest.write_text(MANIFEST)
        flat, apk = Path(folder) / 'flat.zip', Path(folder) / 'capsule.apk'
        subprocess.run([str(aapt2), 'compile', '--dir', str(res), '-o', str(flat)], check=True)
        subprocess.run([str(aapt2), 'link', '-I', str(android_jar), '--manifest', str(manifest), '--min-sdk-version', '29',
                        '-o', str(apk), str(flat)], check=True)
        with zipfile.ZipFile(apk) as archive:
            return {(Path(name).parent.name.split('-')[0], Path(name).stem): archive.read(name)
                    for name in sorted(archive.namelist()) if name.startswith('res/')}


def append_strings(pool, texts):
    """The UTF-8 string pool with TEXTS behind its last string; also the index of the first one."""
    header, size = struct.unpack_from('<HI', pool, 2)
    count, styles, flags, strings_at, styles_at = struct.unpack_from('<5I', pool, 8)
    assert flags & 0x100, 'expected a UTF-8 pool'
    offsets_end = header + 4 * count
    data_end = styles_at or size
    data = bytearray(pool[strings_at:data_end])
    offsets = b''
    for text in texts:
        raw = text.encode()
        assert len(raw) < 128
        offsets += struct.pack('<I', len(data))
        data += bytes((len(raw), len(raw))) + raw + b'\0'
    data += bytes(-len(data) % 4)
    moved = strings_at + len(offsets)
    out = bytearray(pool[:offsets_end] + offsets + pool[offsets_end:strings_at] + data)
    new_styles = len(out) if styles_at else 0
    out += pool[data_end:size]
    struct.pack_into('<I', out, 4, len(out))
    struct.pack_into('<5I', out, 8, count + len(texts), styles, flags, moved, new_styles)
    return bytes(out), count


def children(chunk, start):
    while start < len(chunk):
        kind, header, size = struct.unpack_from('<HHI', chunk, start)
        yield kind, header, chunk[start:start + size]
        start += size


def pool_strings(pool):
    header = struct.unpack_from('<H', pool, 2)[0]
    count, _, flags, strings_at = struct.unpack_from('<4I', pool, 8)
    for i in range(count):
        at = strings_at + struct.unpack_from('<I', pool, header + 4 * i)[0]
        if flags & 0x100:
            at += 1 if pool[at] < 128 else 2
            size, at = (pool[at], at + 1) if pool[at] < 128 else ((pool[at] & 127) << 8 | pool[at + 1], at + 2)
            yield pool[at:at + size].decode()
        else:
            yield pool[at + 2:at + 2 + 2 * struct.unpack_from('<H', pool, at)[0]].decode('utf-16-le')


def add_entries(arsc, paths):
    """ARSC with one entry per (type, file path) of PATHS; also {path: resource id}."""
    header = struct.unpack_from('<H', arsc, 2)[0]
    chunks = [body for _, _, body in children(arsc, header)]
    pool_at = next(i for i, body in enumerate(chunks) if struct.unpack_from('<H', body)[0] == STRING_POOL)
    package_at = next(i for i, body in enumerate(chunks) if struct.unpack_from('<H', body)[0] == PACKAGE)
    chunks[pool_at], first_string = append_strings(chunks[pool_at], [path for _, path in paths])

    package = chunks[package_at]
    package_header = struct.unpack_from('<H', package, 2)[0]
    package_id, type_names_at = struct.unpack_from('<I', package, 8)[0], struct.unpack_from('<I', package, 268)[0]
    pool_size = struct.unpack_from('<I', package, type_names_at + 4)[0]
    type_ids = {name: i + 1 for i, name in enumerate(pool_strings(package[type_names_at:type_names_at + pool_size]))}
    wanted = {}
    for index, (kind, path) in enumerate(paths):
        wanted.setdefault(type_ids[kind], []).append((path, first_string + index))

    out, ids, pending = bytearray(package[:package_header]), {}, {}
    for kind, chunk_header, body in children(package, package_header):
        type_id = body[8] if kind in (TYPE_SPEC, TYPE) else None
        if type_id not in wanted:
            out += body
            continue
        new = wanted[type_id]
        if kind == TYPE_SPEC:
            count = struct.unpack_from('<I', body, 12)[0]
            grown = bytearray(body + bytes(4 * len(new)))
            struct.pack_into('<I', grown, 4, len(grown))
            struct.pack_into('<I', grown, 12, count + len(new))
            out += grown + default_type(type_id, count, new)
            ids.update({path: package_id << 24 | type_id << 16 | count + i for i, (path, _) in enumerate(new)})
        else:
            out += body
    struct.pack_into('<I', out, 4, len(out))
    chunks[package_at] = bytes(out)
    result = bytearray(arsc[:header] + b''.join(chunks))
    struct.pack_into('<I', result, 4, len(result))
    return bytes(result), ids


def default_type(type_id, before, entries):
    """A type chunk for every configuration that holds only ENTRIES, behind BEFORE empty places."""
    config = struct.pack('<I', 64) + bytes(60)
    header = 20 + len(config)
    count = before + len(entries)
    offsets = struct.pack(f'<{count}I', *[NO_ENTRY] * before, *[16 * i for i in range(len(entries))])
    data = b''.join(struct.pack('<HHIHBBI', 8, 0, 0, 8, 0, TYPE_STRING, string) for _, string in entries)
    size = header + len(offsets) + len(data)
    return struct.pack('<HHIBBHII', TYPE, header, size, type_id, 0, 0, count, header + len(offsets)) + config + offsets + data


def add_capsule(arsc, aapt2, android_jar):
    """The extended resource table and {file name in the APK: content}. The ids must match ObreezeDownloadCapsule.java."""
    compiled = compile_resources(aapt2, android_jar)
    paths = [(kind, f'res/obreeze_{name}.xml') for kind, name in compiled]
    arsc, ids = add_entries(arsc, paths)
    source = (JAVA / 'ObreezeDownloadCapsule.java').read_text()
    for constant, name in (('DRAWABLE_BLINK', 'capsule_blink'), ('DRAWABLE_STILL', 'capsule_still'), ('LAYOUT_CARD', 'capsule_card')):
        value = ids[f'res/obreeze_{name}.xml']
        assert re.search(rf'{constant} = 0x{value:08x}\b', source), f'{constant} has to be 0x{value:08x}'
    return arsc, {path: compiled[key] for key, (_, path) in zip(compiled, paths)}
