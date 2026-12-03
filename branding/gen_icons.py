#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""临刻 (Linko Timer) 启动图标生成器.

设计基准来自仓库根目录的 `临刻-logo.svg`（512x512 坐标系）：
  - 圆环: cx=cy=256, r=124, stroke=22, 缺口约 41°（开口朝右上，-45° 起）
  - L 形指针: (256,256)->(256,184) 与 (256,256)->(312,256), 圆头
  - 右上装饰点: (366,146) r=10

输出（5 档密度）:
  mipmap-*/ic_launcher.png            48dp  传统方形图标（API 24-25 / 部分启动器）
  mipmap-*/ic_launcher_round.png      48dp  传统圆形图标
  mipmap-*/ic_launcher_foreground.png 108dp 自适应图标前景层（透明底，内容收在安全区内）
  mipmap-*/ic_launcher_monochrome.png 108dp 主题图标单色层（Android 13+）

关键约束（这次修复的重点）：自适应图标前景层必须是 108dp 画布，
且所有内容收在中心 66~70dp 的圆形安全区内，否则会被启动器蒙版裁切。

用法: python branding/gen_icons.py [--preview]
"""

from __future__ import annotations

import math
import os
import sys

from PIL import Image, ImageDraw

BASE = 512.0          # SVG 设计坐标系边长
R_RING = 124.0        # 圆环半径
STROKE = 22.0         # 线宽
GAP_START = -45.0     # 缺口起始角（SVG 旋转 -45°，顺时针）
RING_SWEEP = 690.0 / (2 * math.pi * R_RING) * 360.0   # dasharray 690/89 -> 约 318.9°
ARM_UP = 72.0         # 竖指针长度
ARM_RIGHT = 56.0      # 横指针长度
DOT_C = (366.0, 146.0)
DOT_R = 10.0

# 金色渐变（SVG: 154,132 -> 366,380）
GOLD_FROM, GOLD_MID, GOLD_TO = (0xFF, 0xE0, 0xAC), (0xFF, 0xC4, 0x6B), (0xFF, 0x9F, 0x43)
GOLD_P0, GOLD_P1 = (154.0, 132.0), (366.0, 380.0)

# 背景渐变（SVG: #171D2A -> #080B12）
BG_FROM, BG_TO = (0x17, 0x1D, 0x2A), (0x08, 0x0B, 0x12)

SS = 4  # 超采样倍数（抗锯齿）

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res")
DENSITIES = [("mdpi", 1.0), ("hdpi", 1.5), ("xhdpi", 2.0), ("xxhdpi", 3.0), ("xxxhdpi", 4.0)]


# --------------------------------------------------------------------------- 几何/绘制
def _lerp(a, b, t):
    return a + (b - a) * t


def _gold_at(t: float):
    """t in [0,1] -> 金色渐变取色."""
    if t <= 0.48:
        k = t / 0.48
        return tuple(int(round(_lerp(GOLD_FROM[i], GOLD_MID[i], k))) for i in range(3))
    k = (t - 0.48) / 0.52
    return tuple(int(round(_lerp(GOLD_MID[i], GOLD_TO[i], k))) for i in range(3))


def linear_gradient(size: int, p0, p1, color_fn):
    """按 p0->p1 方向生成线性渐变图（坐标基于 BASE 设计系）."""
    dx, dy = p1[0] - p0[0], p1[1] - p0[1]
    denom = dx * dx + dy * dy
    k = BASE / size
    lut = [color_fn(i / 255.0) for i in range(256)]
    px = bytearray()
    for y in range(size):
        yy = (y + 0.5) * k
        for x in range(size):
            xx = (x + 0.5) * k
            t = ((xx - p0[0]) * dx + (yy - p0[1]) * dy) / denom
            t = 0.0 if t < 0.0 else (1.0 if t > 1.0 else t)
            r, g, b = lut[int(t * 255)]
            px += bytes((r, g, b, 255))
    return Image.frombytes("RGBA", (size, size), bytes(px))


def _arc_ring(d: ImageDraw.ImageDraw, cx: float, cy: float, r: float, cap: float,
              a0: float, sweep: float):
    """以多边形方式绘制「圆头端帽的圆弧」，边缘为解析形状，无叠加噪点."""
    steps = max(180, int(sweep * 3))
    outer, inner = [], []
    for i in range(steps + 1):
        a = math.radians(a0 + sweep * i / steps)
        outer.append((cx + (r + cap) * math.cos(a), cy + (r + cap) * math.sin(a)))
        inner.append((cx + (r - cap) * math.cos(a), cy + (r - cap) * math.sin(a)))

    a_end = math.radians(a0 + sweep)
    c_end = (cx + r * math.cos(a_end), cy + r * math.sin(a_end))
    cap_end = []
    for i in range(1, 24):
        p = a_end + math.pi * i / 24.0          # 端帽：外 -> 前 -> 内
        cap_end.append((c_end[0] + cap * math.cos(p), c_end[1] + cap * math.sin(p)))

    a_start = math.radians(a0)
    c_start = (cx + r * math.cos(a_start), cy + r * math.sin(a_start))
    cap_start = []
    for i in range(1, 24):
        p = a_start + math.pi + math.pi * i / 24.0   # 起始端帽：内 -> 后 -> 外
        cap_start.append((c_start[0] + cap * math.cos(p), c_start[1] + cap * math.sin(p)))

    d.polygon(outer + cap_end + inner[::-1] + cap_start, fill=255)


def _stroked_polyline(d: ImageDraw.ImageDraw, pts, cap: float):
    """折线描边：沿线加密打点，端点与拐点均为圆角."""
    step = max(0.5, cap / 6.0)
    for i in range(len(pts) - 1):
        x0, y0 = pts[i]
        x1, y1 = pts[i + 1]
        n = max(1, int(math.hypot(x1 - x0, y1 - y0) / step))
        for k in range(n + 1):
            t = k / n
            x, y = x0 + (x1 - x0) * t, y0 + (y1 - y0) * t
            d.ellipse([x - cap, y - cap, x + cap, y + cap], fill=255)


def mark_mask(size: int, scale: float) -> Image.Image:
    """绘制「圆环 + L 指针 + 装饰点」的白色蒙版（含抗锯齿）.

    scale: 1 个 SVG 单位对应多少目标像素（最终尺寸下的像素/单位）。
    """
    s = size * SS
    f = scale * SS
    mask = Image.new("L", (s, s), 0)
    d = ImageDraw.Draw(mask)
    cx = cy = s / 2.0
    cap = STROKE * f / 2.0

    # --- 圆环（带缺口的圆弧，圆头端帽）
    _arc_ring(d, cx, cy, R_RING * f, cap, GAP_START, RING_SWEEP)

    # --- L 形指针（圆角拐点 + 圆头端点）
    _stroked_polyline(d, [(cx, cy - ARM_UP * f), (cx, cy), (cx + ARM_RIGHT * f, cy)], cap)

    # --- 右上装饰点
    dx = (DOT_C[0] - BASE / 2) * f
    dy = (DOT_C[1] - BASE / 2) * f
    dr = DOT_R * f
    d.ellipse([cx + dx - dr, cy + dy - dr, cx + dx + dr, cy + dy + dr], fill=255)

    return mask.resize((size, size), Image.LANCZOS)


def content_units() -> float:
    """内容最大外接半径（SVG 单位），用于把整体收进安全区."""
    ring = R_RING + STROKE / 2.0
    dot = math.hypot(DOT_C[0] - BASE / 2, DOT_C[1] - BASE / 2) + DOT_R
    return max(ring, dot)


def rounded_bg(size: int, radius_ratio: float, circle: bool = False, inset_ratio: float = 0.0):
    s = size * SS
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    grad = linear_gradient(size, (72, 48), (440, 464), lambda t: tuple(
        int(round(_lerp(BG_FROM[i], BG_TO[i], t))) for i in range(3))).resize((s, s), Image.BICUBIC)
    mask = Image.new("L", (s, s), 0)
    d = ImageDraw.Draw(mask)
    inset = s * inset_ratio
    box = [inset, inset, s - inset - 1, s - inset - 1]
    if circle:
        d.ellipse(box, fill=255)
    else:
        d.rounded_rectangle(box, radius=(s - 2 * inset) * radius_ratio, fill=255)
    img.paste(grad, (0, 0), mask)
    return img.resize((size, size), Image.LANCZOS)


def compose(size: int, *, bg: bool, circle: bool, content_dp_ratio: float, dp_canvas: float,
            flat_color=None):
    """生成一张图标。

    content_dp_ratio: 内容直径占画布的比例（0~1）。
    dp_canvas: 该画布代表多少 dp（自适应前景 = 108，传统图标 = 48）。
    """
    # 目标内容像素直径 / 内容在 SVG 单位下的直径 = 每单位对应的像素数
    scale = (content_dp_ratio * size) / (2 * content_units())

    if bg:
        base = rounded_bg(size, 0.219, circle=circle) if not circle else rounded_bg(size, 0.5, circle=True)
    else:
        base = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    mask = mark_mask(size, scale)
    if flat_color:
        layer = Image.new("RGBA", (size, size), flat_color + (255,))
    else:
        layer = linear_gradient(size, GOLD_P0, GOLD_P1, _gold_at)
    base.paste(layer, (0, 0), mask)
    return base


# --------------------------------------------------------------------------- 输出
def dp_px(dp: float, density: float) -> int:
    return int(round(dp * density))


def build():
    for name, dens in DENSITIES:
        out = os.path.join(RES, f"mipmap-{name}")
        os.makedirs(out, exist_ok=True)

        # 传统方形图标 48dp：满版圆角方块（内缩 3% 更接近系统原生观感）
        legacy_size = dp_px(48, dens)
        legacy = compose(legacy_size, bg=True, circle=False, content_dp_ratio=0.66, dp_canvas=48)
        legacy.save(os.path.join(out, "ic_launcher.png"), optimize=True)

        # 传统圆形图标 48dp
        rnd = compose(legacy_size, bg=True, circle=True, content_dp_ratio=0.62, dp_canvas=48)
        rnd.save(os.path.join(out, "ic_launcher_round.png"), optimize=True)

        # 自适应前景 108dp，内容 65dp（约可见区 90%，留出安全边距）
        fg_size = dp_px(108, dens)
        fg = compose(fg_size, bg=False, circle=False, content_dp_ratio=65.0 / 108.0, dp_canvas=108)
        fg.save(os.path.join(out, "ic_launcher_foreground.png"), optimize=True)

        # 主题图标单色层 108dp
        mono = compose(fg_size, bg=False, circle=False, content_dp_ratio=65.0 / 108.0,
                       dp_canvas=108, flat_color=(0xFF, 0xFF, 0xFF))
        mono.save(os.path.join(out, "ic_launcher_monochrome.png"), optimize=True)

        print(f"[ok] mipmap-{name}: legacy {legacy_size}px, foreground {fg_size}px")


def preview():
    """生成预览图：模拟圆形/方形蒙版下的实际观感."""
    cell = 220
    sheet = Image.new("RGB", (cell * 4, cell * 3), (58, 130, 200))
    fg = Image.open(os.path.join(RES, "mipmap-xxxhdpi", "ic_launcher_foreground.png"))
    fg = fg.resize((432, 432), Image.LANCZOS)
    bgc = (0x0B, 0x10, 0x19)

    def adaptive(mask_fn, canvas=432):
        base = Image.new("RGBA", (canvas, canvas), bgc + (255,))
        base.alpha_composite(fg)
        m = Image.new("L", (canvas, canvas), 0)
        mask_fn(ImageDraw.Draw(m), canvas)
        out = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
        out.paste(base, (0, 0), m)
        return out

    def circ(d, s):
        d.ellipse([0, 0, s - 1, s - 1], fill=255)

    def squircle(d, s):
        d.rounded_rectangle([0, 0, s - 1, s - 1], radius=s * 0.30, fill=255)

    def rounded(d, s):
        d.rounded_rectangle([0, 0, s - 1, s - 1], radius=s * 0.219, fill=255)

    items = [
        ("自适应·圆形", adaptive(circ)),
        ("自适应·方形", adaptive(squircle)),
        ("传统方形", Image.open(os.path.join(RES, "mipmap-xxxhdpi", "ic_launcher.png")).convert("RGBA")),
        ("传统圆形", Image.open(os.path.join(RES, "mipmap-xxxhdpi", "ic_launcher_round.png")).convert("RGBA")),
    ]
    # 第二行：缩小到启动器真实尺寸观察
    for i, (label, im) in enumerate(items):
        big = im.resize((cell - 40, cell - 40), Image.LANCZOS)
        sheet.paste(big, (i * cell + 20, 20), big)
        small = im.resize((96, 96), Image.LANCZOS)
        sheet.paste(small, (i * cell + 62, cell + 40), small)

    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "icon-preview.png")
    sheet.save(path)
    print("[preview]", path)


if __name__ == "__main__":
    build()
    if "--preview" in sys.argv:
        preview()
