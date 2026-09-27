# -*- coding: utf-8 -*-
# 纯标准库 PNG 解码/编码 + 缩放 + 圆形遮罩，生成全套安卓启动图标
# 参考 android-apk-portable-build 技能的 make_icons.py 方案
import struct, zlib, pathlib, math, sys

SRC = pathlib.Path(__file__).parent / "src_icon.png"
RES = pathlib.Path(__file__).parent.parent / "app" / "src" / "main" / "res"


def read_png(path):
    data = path.read_bytes()
    assert data[:8] == b"\x89PNG\r\n\x1a\n", "not a png"
    pos, idat, w = 8, b"", None
    while pos < len(data):
        ln = struct.unpack(">I", data[pos:pos+4])[0]
        typ = data[pos+4:pos+8]
        chunk = data[pos+8:pos+8+ln]
        if typ == b"IHDR":
            w, h, depth, ctype, comp, filt, inter = struct.unpack(">IIBBBBB", chunk)
            assert depth == 8 and inter == 0, "only 8bit non-interlaced"
            nch = {0: 1, 2: 3, 4: 2, 6: 4}[ctype]
        elif typ == b"IDAT":
            idat += chunk
        elif typ == b"IEND":
            break
        pos += 12 + ln
    raw = zlib.decompress(idat)
    stride = w * nch
    out = bytearray(w * h * nch)
    prev = bytearray(stride)
    p = 0
    for y in range(h):
        f = raw[p]; p += 1
        line = bytearray(raw[p:p+stride]); p += stride
        for x in range(stride):
            a = line[x - nch] if x >= nch else 0
            b = prev[x]
            c = prev[x - nch] if x >= nch else 0
            if f == 1:
                line[x] = (line[x] + a) & 0xFF
            elif f == 2:
                line[x] = (line[x] + b) & 0xFF
            elif f == 3:
                line[x] = (line[x] + (a + b) // 2) & 0xFF
            elif f == 4:
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[x] = (line[x] + pr) & 0xFF
        out[y*stride:(y+1)*stride] = line
        prev = line
    return w, h, nch, bytes(out)


def write_png(path, w, h, nch, pixels):
    ctype = {1: 0, 2: 4, 3: 2, 4: 6}[nch]
    stride = w * nch
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        raw += pixels[y*stride:(y+1)*stride]
    def chunk(typ, payload):
        c = struct.pack(">I", len(payload)) + typ + payload
        return c + struct.pack(">I", zlib.crc32(typ + payload) & 0xFFFFFFFF)
    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, ctype, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(bytes(raw), 9))
    png += chunk(b"IEND", b"")
    path.write_bytes(png)


def scale(w, h, nch, px, nw, nh):
    # 面积平均缩放
    out = bytearray(nw * nh * nch)
    x_ratio, y_ratio = w / nw, h / nh
    for y in range(nh):
        sy0, sy1 = int(y * y_ratio), max(int((y+1) * y_ratio), int(y * y_ratio) + 1)
        for x in range(nw):
            sx0, sx1 = int(x * x_ratio), max(int((x+1) * x_ratio), int(x * x_ratio) + 1)
            acc = [0] * nch
            cnt = 0
            for sy in range(sy0, min(sy1, h)):
                for sx in range(sx0, min(sx1, w)):
                    i = (sy * w + sx) * nch
                    for k in range(nch):
                        acc[k] += px[i + k]
                    cnt += 1
            o = (y * nw + x) * nch
            for k in range(nch):
                out[o + k] = acc[k] // cnt
    return nw, nh, nch, bytes(out)


def to_rgba(w, h, nch, px):
    if nch == 4:
        return w, h, 4, px
    out = bytearray(w * h * 4)
    for i in range(w * h):
        out[i*4:i*4+3] = px[i*nch:i*nch+3]
        out[i*4+3] = 255
    return w, h, 4, bytes(out)


def circle_mask(w, h, nch, px):
    out = bytearray(px)
    cx, cy, r = w / 2, h / 2, min(w, h) / 2
    for y in range(h):
        for x in range(w):
            d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            if d > r:
                out[(y * w + x) * 4 + 3] = 0
            elif d > r - 1.5:
                out[(y * w + x) * 4 + 3] = int(255 * (r - d) / 1.5)
    return w, h, 4, bytes(out)


def edge_color(w, h, nch, px):
    # 取四边中点平均色作为背景色
    pts = [(w//2, 0), (w//2, h-1), (0, h//2), (w-1, h//2)]
    acc = [0, 0, 0]
    for x, y in pts:
        i = (y * w + x) * 4
        for k in range(3):
            acc[k] += px[i + k]
    return tuple(a // 4 for a in acc)


w, h, nch, px = read_png(SRC)
print("src:", w, h, nch)
w, h, nch, px = to_rgba(w, h, nch, px)

legacy = {"m": 48, "h": 72, "xh": 96, "xxh": 144, "xxxh": 192}
fg = {"m": 108, "h": 162, "xh": 216, "xxh": 324, "xxxh": 432}

for dpi, size in legacy.items():
    d = RES / f"mipmap-{dpi}dpi"
    d.mkdir(parents=True, exist_ok=True)
    s = scale(w, h, 4, px, size, size)
    write_png(d / "ic_launcher.png", *s)
    write_png(d / "ic_launcher_round.png", *circle_mask(*s))

for dpi, size in fg.items():
    d = RES / f"mipmap-{dpi}dpi"
    d.mkdir(parents=True, exist_ok=True)
    # 自适应图标画布 108dp，但启动器遮罩会裁掉外圈；把内容缩进到约 70% 并居中，
    # 四周补透明，避免图标被遮罩裁切显示不完整
    inner = int(size * 0.70)
    art = scale(w, h, 4, px, inner, inner)[3]
    canvas = bytearray(size * size * 4)  # 全透明
    off = (size - inner) // 2
    for y in range(inner):
        dst = ((y + off) * size + off) * 4
        src_i = y * inner * 4
        canvas[dst:dst + inner * 4] = art[src_i:src_i + inner * 4]
    write_png(d / "ic_launcher_foreground.png", size, size, 4, bytes(canvas))

r, g, b = edge_color(w, h, 4, px)
print("edge color: #%02X%02X%02X" % (r, g, b))
print("OK")
