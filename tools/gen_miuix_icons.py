#!/usr/bin/env python3
"""Write MiuixIcons.java: MIUIX symbols for every icon id of the browser's FluentIcons class.

Usage: gen_miuix_icons.py MIUIX_CHECKOUT FluentIcons.java MiuixIcons.java [SHEET.png]

The symbols (compose-miuix-ui/miuix, Apache-2.0) are TrueType outlines with a variable weight, packed in base 91. They are
written at the weight MIUIX uses in menus, as move/line/quad/close commands in a 24x24 box.
"""
import math
import re
import struct
import sys
from pathlib import Path

ALPHABET = {c: i for i, c in enumerate("!#%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[]^_`abcdefghijklmnopqrstuvwxyz{|}~")}
ASCENT, EM = 1040, 1330
SYMBOLS = {
    'BACK': 'Back', 'SEARCH_REGULAR': 'Search', 'SEARCH_FILLED': 'Search*', 'HOME_REGULAR': 'HomeScreen', 'HOME_FILLED': 'HomeScreen*',
    'TABS_REGULAR': 'RecentTasks', 'TABS_FILLED': 'RecentTasks*', 'MENU_REGULAR': 'Menu', 'MENU_FILLED': 'Menu*', 'FORWARD': 'NextForward',
    'BOOKMARK_STAR': 'Favorites', 'BOOKMARK_STAR_FILLED': 'FavoritesFill', 'DOWNLOAD_PAGE': 'Download', 'RELOAD': 'Refresh',
    'NEW_TAB': 'AddWindow', 'INCOGNITO': 'Hide', 'BOOKMARKS': 'Bookmark', 'HISTORY': 'BrowsingHistory', 'DOWNLOADS': 'Download',
    'EXTENSIONS': 'Widget', 'SHARE': 'Share', 'FIND_IN_PAGE': 'FindText', 'DESKTOP_SITE': 'Computer', 'SETTINGS': 'Settings',
    'DISMISS': 'Close1', 'ADD': 'Add', 'CHEVRON_RIGHT': 'ChevronForward', 'CHECKMARK': 'Ok', 'LOCK': 'Lock', 'GROUP_ADD': 'AddFolder',
    'PIN': 'Pin', 'PIN_OFF': 'Unpin', 'MUTE': 'VolumeOff', 'UNMUTE': 'VolumeUp', 'SELECT_TAB': 'MultiSelect', 'EDIT': 'Edit',
    'CUSTOMIZE': 'Theme', 'EYE': 'Show', 'COPY': 'Copy', 'IMAGE_SEARCH': 'CircleSearch', 'CODE': 'HtmlViewer', 'LINK': 'Link',
    'OPEN': 'OpenWithOtherApp', 'IMAGE': 'Image', 'SAVE': 'Save', 'WINDOW_NEW': 'NewWindow', 'VIDEO': 'Video', 'MAIL': 'Email',
    'CALL': 'Phone', 'ARROW_UP_RIGHT': 'Up>', 'ARROW_UP_LEFT': 'Up<', 'PRINT': 'Print', 'QR_CODE': 'QrCode',
    'TRANSLATE': 'Translate', 'BOOK_OPEN': 'Book', 'SEND': 'Send', 'DELETE': 'Delete', 'DISMISS_CIRCLE': 'SearchBoxClear',
    'ARROW_DOWNLOAD': 'Download', 'ARROW_SYNC': 'Refresh', 'SHIELD_CHECKMARK': 'SecurityStatus', 'COOKIE': 'Privacy',
    'OPTIONS': 'Filter', 'CHECKMARK_CIRCLE': 'CheckmarkWithCircleBottom', 'SHIELD': 'Security1', 'GLOBE': 'GlobalVpn',
}
WEIGHT, HEAVY = 330, 600          # MIUIX: Regular; the "filled" variants of the bottom bar are heavier
OPERATIONS = {'M': 0, 'L': 1, 'Q': 4, 'Z': 3}


def base91(text):
    out, value, bits, count = bytearray(), -1, 0, 0
    for char in text:
        digit = ALPHABET[char]
        if value < 0:
            value = digit
            continue
        value += digit * 91
        bits |= value << count
        count += 13 if value & 8191 > 88 else 14
        while count > 7:
            out.append(bits & 255)
            bits >>= 8
            count -= 8
        value = -1
    if value >= 0:
        out.append((bits | value << count) & 255)
    return bytes(out)


def outline(text):
    data, at = base91(text), 0

    def number():
        nonlocal at
        result = shift = 0
        while True:
            byte = data[at]
            at += 1
            result |= (byte & 127) << shift
            if byte < 128:
                return result
            shift += 7

    def signed():
        value = number()
        return value >> 1 ^ -(value & 1)

    contours, points = number(), number()
    lengths = [number() for _ in range(contours)]
    flags = data[at:at + (points + 7) // 8]
    at += len(flags)
    x = y = 0
    base = []
    for _ in range(points):
        x, y = x + signed(), y + signed()
        base.append((x, y))
    thin, thick = ([(signed(), signed()) for _ in range(points)] for _ in range(2))
    return lengths, [flags[i >> 3] >> (i & 7) & 1 for i in range(points)], base, thin, thick


def commands(symbol, weight, angle):
    text = symbol.read_text()
    lengths, on_curve, base, thin, thick = outline(re.search(r'encodedData = "([^"]*)"', text).group(1))
    fields = dict(re.findall(r'(advanceWidth\w*|ascent|descent) = (-?\d+)', text))
    if 'ascent' in fields or 'descent' in fields:
        raise RuntimeError(f'{symbol.name}: other line height')
    factor = (330 - weight) / 180 if weight < 330 else (weight - 330) / 370
    delta, name = (thin, 'advanceWidthDeltaMin') if weight < 330 else (thick, 'advanceWidthDeltaMax')
    width = int(fields.get('advanceWidth', EM)) + int(fields.get(name, 0)) * factor
    scale = 24 / max(EM, width)

    def place(i):
        x = (base[i][0] + delta[i][0] * factor - width / 2) * scale
        y = (ASCENT - base[i][1] - delta[i][1] * factor - EM / 2) * scale
        return 12 + x * math.cos(angle) - y * math.sin(angle), 12 + x * math.sin(angle) + y * math.cos(angle)

    result, start = [], 0
    for length in lengths:
        points = [(place(i), on_curve[i]) for i in range(start, start + length)]
        start += length
        if length < 2:
            continue
        middle = lambda a, b: ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
        if points[0][1]:
            first, rest = points[0][0], points[1:]
        elif points[-1][1]:
            first, rest = points[-1][0], points[:-1]
        else:
            first, rest = middle(points[-1][0], points[0][0]), points
        result.append(('M', first))
        control = None
        for point, on in rest:
            if on:
                result.append(('Q', control, point) if control else ('L', point))
                control = None
            else:
                if control:
                    result.append(('Q', control, middle(control, point)))
                control = point
        if control:
            result.append(('Q', control, first))
        result.append(('Z',))
    return result


def icon(folder, name):
    """NAME, with * heavier, with < or > turned 45 degrees to the left or right."""
    turn = {'<': -math.pi / 4, '>': math.pi / 4}.get(name[-1], 0)
    return commands(folder / f'{name.rstrip("*<>")}.kt', HEAVY if name.endswith('*') else WEIGHT, turn)


def packed(path):
    """All icons as one string: operation, then coordinates in 1/1000 of the 24x24 box."""
    values = []
    for operation, *points in path:
        values.append(OPERATIONS[operation])
        values += [round(value * 1000) + 8000 for point in points for value in point]
    return ''.join(f'\\u{value:04x}' if value > 126 or value < 32 or chr(value) in '"\\' else chr(value) for value in values)


def sheet(icons, target):
    from PIL import Image, ImageChops, ImageDraw
    cell, zoom = 110, 3
    columns = 11
    picture = Image.new('RGB', (cell * columns, cell * -(-len(icons) // columns)), 'white')
    for index, (label, path) in enumerate(icons.items()):
        mask, points, here = Image.new('1', (72 * zoom, 72 * zoom)), [], None
        for operation, *arguments in path:
            if operation == 'Q':
                a, b = arguments
                points += [tuple((1 - t) ** 2 * here[k] + 2 * t * (1 - t) * a[k] + t * t * b[k] for k in (0, 1)) for t in (.25, .5, .75, 1)]
            elif operation == 'Z':
                part = Image.new('1', mask.size)
                ImageDraw.Draw(part).polygon([(x * 3 * zoom, y * 3 * zoom) for x, y in points], fill=1)
                mask, points = ImageChops.logical_xor(mask, part), []
                continue
            else:
                points.append(arguments[0])
            here = points[-1]
        x, y = index % columns * cell, index // columns * cell
        picture.paste((20, 20, 20), (x + 19, y + 10), mask.convert('L').resize((72, 72)))
        ImageDraw.Draw(picture).text((x + 4, y + 88), label[:18], fill=(90, 90, 90))
    picture.save(target)


def main():
    checkout, fluent, target = map(Path, sys.argv[1:4])
    folder = checkout / 'miuix-icons-symbol/src/commonMain/kotlin/top/yukonga/miuix/kmp/icon/symbol'
    ids = {name: int(number) for name, number in re.findall(r'public static final int ([A-Z_]+) = (\d+);', fluent.read_text()) if name != 'COUNT'}
    if set(ids) != set(SYMBOLS):
        raise RuntimeError(f'No symbol for {sorted(set(ids) - set(SYMBOLS))}, unknown {sorted(set(SYMBOLS) - set(ids))}')
    icons = {name: icon(folder, SYMBOLS[name]) for name in sorted(ids, key=ids.get)}
    cases = '\n'.join(f'            case {ids[name]}: return "{packed(path)}"; // {name}: {SYMBOLS[name].rstrip("*<>")}' for name, path in icons.items())
    target.write_text(f'''package org.chromium.chrome.browser.coui;

import android.graphics.Path;

/**
 * MIUIX symbols for the icon ids of FluentIcons. Generated by gen_miuix_icons.py; do not edit.
 * Source: https://github.com/compose-miuix-ui/miuix, Copyright compose-miuix-ui contributors, Apache License 2.0.
 */
final class MiuixIcons {{
    private static final int MOVE = 0, LINE = 1, CLOSE = 3, QUAD = 4;
    private static final int OFFSET = 8000;
    private static final Path[] CACHE = new Path[{max(ids.values()) + 1}];

    private MiuixIcons() {{
    }}

    /** The icon in a 24x24 box, or null for an unknown id. */
    static Path getUnitPath(int id) {{
        if (id < 0 || id >= CACHE.length) return null;
        if (CACHE[id] == null) CACHE[id] = decode(data(id));
        return CACHE[id];
    }}

    private static Path decode(String data) {{
        Path path = new Path();
        for (int i = 0; i < data.length(); ) {{
            switch (data.charAt(i++)) {{
                case MOVE: path.moveTo(at(data, i), at(data, i + 1)); i += 2; break;
                case LINE: path.lineTo(at(data, i), at(data, i + 1)); i += 2; break;
                case QUAD: path.quadTo(at(data, i), at(data, i + 1), at(data, i + 2), at(data, i + 3)); i += 4; break;
                case CLOSE: path.close(); break;
                default: throw new IllegalStateException();
            }}
        }}
        return path;
    }}

    private static float at(String data, int i) {{
        return (data.charAt(i) - OFFSET) / 1000f;
    }}

    private static String data(int id) {{
        switch (id) {{
{cases}
            default: return "";
        }}
    }}
}}
''')
    if len(sys.argv) > 4:
        sheet(icons, sys.argv[4])
    print(f'{len(icons)} icons, {target.stat().st_size:,} B')


if __name__ == '__main__':
    main()
