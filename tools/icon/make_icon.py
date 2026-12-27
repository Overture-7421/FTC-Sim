"""Draws the FTC-Sim icon from scratch: a top-down mecanum robot on a field, with a ball and its shot,
styled in FRC Team Overture 7421's 80s synthwave identity (royal purple, striped sunset disc, neon
inverted triangle, electric cyan, and sunset gold).

Writes desktop-ui/src/main/resources/dev/ftcsim/ui/icon.png (the window's icon, 256x256) and
app/installer/FTC-Sim.ico (the installer and its shortcuts). Run: python tools/icon/make_icon.py (needs Pillow).
"""
from __future__ import annotations

import math
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
SIZE = 1024  # drawn at 4x (1024x1024), then downsampled for crisp anti-aliasing


def _lerp(a: float, b: float, t: float) -> float:
    return a + (b - a) * t


def _lerp_color(c0: tuple[int, ...], c1: tuple[int, ...], t: float) -> tuple[int, ...]:
    t = max(0.0, min(1.0, t))
    return tuple(int(round(_lerp(a, b, t))) for a, b in zip(c0, c1))


def _multi_vertical_gradient(size: int, stops: list[tuple[float, tuple[int, int, int, int]]]) -> Image.Image:
    grad = Image.new("RGBA", (1, size))
    px = grad.load()
    for y in range(size):
        t = y / (size - 1)
        for i in range(len(stops) - 1):
            t0, c0 = stops[i]
            t1, c1 = stops[i + 1]
            if t <= t1 or i == len(stops) - 2:
                local_t = 0.0 if t1 == t0 else (t - t0) / (t1 - t0)
                px[0, y] = _lerp_color(c0, c1, local_t)
                break
    return grad.resize((size, size), Image.BILINEAR)


def _vertical_gradient(size: int, top: tuple[int, int, int, int], bottom: tuple[int, int, int, int]) -> Image.Image:
    return _multi_vertical_gradient(size, [(0.0, top), (1.0, bottom)])


def _radial_glow(size: int, cx: float, cy: float, radius: float, color: tuple[int, int, int], max_alpha: int) -> Image.Image:
    layer = Image.new("RGBA", (size, size), (*color, 0))
    d = ImageDraw.Draw(layer)
    steps = 36
    for i in range(steps, 0, -1):
        t = i / steps
        r = radius * t
        alpha = int(max_alpha * ((1.0 - t) ** 2.1))
        if alpha <= 0:
            continue
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(*color, alpha))
    return layer.filter(ImageFilter.GaussianBlur(radius * 0.14))


def _rounded_mask(size: int, pad: float, radius: float) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(mask)
    d.rounded_rectangle([pad, pad, size - pad, size - pad], radius=radius, fill=255)
    return mask


def _draw_overture_emblem(s: float) -> Image.Image:
    """Draws Overture 7421's signature striped synthwave sunset circle and glowing neon inverted triangle."""
    layer = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    cx, cy = 128 * s, 126 * s
    sun_r = 76 * s

    # Striped synthwave sunset disc (violet -> hot magenta -> coral -> sunset orange)
    sun_grad = _multi_vertical_gradient(
        SIZE,
        [
            (0.20, (186, 36, 255, 165)),
            (0.45, (233, 30, 140, 160)),
            (0.66, (245, 105, 96, 155)),
            (0.82, (248, 164, 68, 150)),
        ],
    )
    sun_mask = Image.new("L", (SIZE, SIZE), 0)
    sd = ImageDraw.Draw(sun_mask)
    sd.ellipse([cx - sun_r, cy - sun_r, cx + sun_r, cy + sun_r], fill=255)

    # Classic horizontal 80s scanline cutouts widening toward the bottom of the sun
    scanlines = [
        (0.06, 2.2),
        (0.22, 3.0),
        (0.38, 4.0),
        (0.55, 5.2),
        (0.73, 6.6),
    ]
    for frac, h in scanlines:
        y = cy + frac * sun_r
        sd.rectangle([cx - sun_r - 2, y - (h * s) / 2, cx + sun_r + 2, y + (h * s) / 2], fill=0)

    sun = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    sun.paste(sun_grad, (0, 0), sun_mask)
    layer = Image.alpha_composite(layer, sun)

    # Signature inverted equilateral triangle overlapping the sunset circle
    tri_r = 86 * s
    tri_cy = cy + 8 * s
    pts = [
        (cx - tri_r * math.cos(math.radians(30)), tri_cy - tri_r * math.sin(math.radians(30))),
        (cx + tri_r * math.cos(math.radians(30)), tri_cy - tri_r * math.sin(math.radians(30))),
        (cx, tri_cy + tri_r),
    ]

    # Outer neon magenta bloom
    tri_glow = Image.new("RGBA", (SIZE, SIZE), (255, 18, 132, 0))
    tgd = ImageDraw.Draw(tri_glow)
    tgd.polygon(pts, outline=(255, 18, 132, 210), width=int(round(9.5 * s)))
    tri_glow = tri_glow.filter(ImageFilter.GaussianBlur(7.5 * s))
    layer = Image.alpha_composite(layer, tri_glow)

    # Crisp glowing triangle line with bright pink-white core
    tri_line = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    tld = ImageDraw.Draw(tri_line)
    tld.polygon(pts, outline=(255, 42, 146, 235), width=int(round(5.0 * s)))
    tld.polygon(pts, outline=(255, 176, 224, 185), width=int(round(1.8 * s)))
    layer = Image.alpha_composite(layer, tri_line)
    return layer


def _draw_background(s: float) -> Image.Image:
    pad = 8 * s
    radius = 54 * s
    tile_mask = _rounded_mask(SIZE, pad, radius)

    # Deep obsidian-indigo synthwave night background
    bg = _multi_vertical_gradient(
        SIZE,
        [
            (0.0, (24, 14, 48, 255)),
            (0.55, (14, 10, 30, 255)),
            (1.0, (9, 7, 20, 255)),
        ],
    )

    # Ambient retro glows (purple-magenta center, cool cyan lower-left, warm sunset upper-right)
    bg = Image.alpha_composite(bg, _radial_glow(SIZE, 128 * s, 126 * s, 125 * s, (168, 36, 235), 68))
    bg = Image.alpha_composite(bg, _radial_glow(SIZE, 92 * s, 162 * s, 95 * s, (0, 220, 255), 38))
    bg = Image.alpha_composite(bg, _radial_glow(SIZE, 196 * s, 58 * s, 82 * s, (255, 164, 44), 80))

    # Subtle synthwave FTC field grid
    grid = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    gd = ImageDraw.Draw(grid)
    grid_color = (140, 88, 220, 34)
    grid_w = max(1, int(round(2.0 * s)))
    for pos in (64, 128, 192):
        gd.line([(pos * s, pad), (pos * s, SIZE - pad)], fill=grid_color, width=grid_w)
        gd.line([(pad, pos * s), (SIZE - pad, pos * s)], fill=grid_color, width=grid_w)
    bg = Image.alpha_composite(bg, grid)

    # Overture 7421 striped sunset + neon inverted triangle
    bg = Image.alpha_composite(bg, _draw_overture_emblem(s))

    # Clip to rounded square icon badge
    clipped = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    clipped.paste(bg, (0, 0), tile_mask)

    # Synthwave gradient border: electric cyan -> royal purple -> hot magenta
    border_outer = _rounded_mask(SIZE, pad, radius)
    border_w = 5.5 * s
    border_inner = _rounded_mask(SIZE, pad + border_w, max(1.0, radius - border_w))
    border_ring = ImageChops.subtract(border_outer, border_inner)
    border_grad = _multi_vertical_gradient(
        SIZE,
        [
            (0.0, (92, 236, 255, 255)),
            (0.48, (148, 66, 245, 255)),
            (1.0, (238, 36, 146, 255)),
        ],
    )
    clipped.paste(border_grad, (0, 0), border_ring)

    # Subtle inner specular hairline
    inner_edge = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    idraw = ImageDraw.Draw(inner_edge)
    idraw.rounded_rectangle(
        [pad + border_w, pad + border_w, SIZE - pad - border_w, SIZE - pad - border_w],
        radius=max(1.0, radius - border_w),
        outline=(210, 232, 255, 42),
        width=max(1, int(round(1.5 * s))),
    )
    clipped = Image.alpha_composite(clipped, inner_edge)
    return clipped


def _draw_robot_layer(s: float) -> Image.Image:
    """Draws the top-down FTC mecanum robot upright at the center of a canvas, styled in Overture purple & cyan."""
    layer = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    cx = SIZE / 2
    cy = SIZE / 2

    def rect(x0: float, y0: float, x1: float, y1: float) -> list[float]:
        return [cx + x0 * s, cy + y0 * s, cx + x1 * s, cy + y1 * s]

    # Axles connecting wheels to the chassis
    axle_color = (128, 114, 168, 255)
    for wy in (-24, 24):
        d.rounded_rectangle(rect(-54, wy - 5, 54, wy + 5), radius=3 * s, fill=axle_color)

    # 4 Mecanum wheels with authentic top-down X-pattern rollers
    w_w, w_h = 23, 30
    wheel_specs = [
        (-57, -39, -1),  # front-left  (\)
        (34, -39, +1),   # front-right (/)
        (-57, 9, +1),    # rear-left   (/)
        (34, 9, -1),     # rear-right  (\)
    ]
    for wx, wy, slope in wheel_specs:
        d.rounded_rectangle(
            rect(wx, wy, wx + w_w, wy + w_h),
            radius=6 * s,
            fill=(228, 230, 246, 255),
            outline=(24, 16, 48, 255),
            width=int(round(2.8 * s)),
        )
        d.rounded_rectangle(
            rect(wx + 2.5, wy + 2.5, wx + w_w - 2.5, wy + w_h - 2.5),
            radius=4 * s,
            fill=(206, 210, 234, 255),
        )
        roller_color = (78, 56, 134, 255)
        roller_hi = (246, 248, 255, 225)
        for k in range(3):
            ry = wy + 7.0 + k * 8.0
            dy = 3.0 * slope
            p0 = (cx + (wx + 4.8) * s, cy + (ry + dy) * s)
            p1 = (cx + (wx + w_w - 4.8) * s, cy + (ry - dy) * s)
            d.line([p0, p1], fill=roller_color, width=int(round(3.5 * s)))
            d.line(
                [(p0[0], p0[1] - 1.1 * s), (p1[0], p1[1] - 1.1 * s)],
                fill=roller_hi,
                width=max(1, int(round(1.1 * s))),
            )

    # Outer metallic silver-white chassis frame (athletic FTC proportions)
    d.rounded_rectangle(
        rect(-38, -43, 38, 43),
        radius=13 * s,
        fill=(244, 246, 255, 255),
        outline=(20, 12, 42, 255),
        width=int(round(2.8 * s)),
    )
    d.rounded_rectangle(
        rect(-34, -39, 34, 39),
        radius=10 * s,
        fill=(216, 220, 240, 255),
    )

    # Inner deck in Overture's signature royal violet-purple
    deck_mask = Image.new("L", (SIZE, SIZE), 0)
    ImageDraw.Draw(deck_mask).rounded_rectangle(rect(-30, -35, 30, 35), radius=8 * s, fill=255)
    deck_grad = _vertical_gradient(SIZE, (152, 62, 248, 255), (86, 26, 178, 255))
    layer.paste(deck_grad, (0, 0), deck_mask)

    d.rounded_rectangle(
        rect(-30, -35, 30, 35),
        radius=8 * s,
        outline=(206, 152, 255, 165),
        width=max(1, int(round(1.8 * s))),
    )

    # Launcher port at the front nose
    d.rounded_rectangle(
        rect(-9.5, -42.5, 9.5, -28),
        radius=4 * s,
        fill=(24, 14, 52, 255),
    )
    d.rounded_rectangle(
        rect(-6, -40.5, 6, -30),
        radius=2.5 * s,
        fill=(255, 184, 54, 255),
    )

    # Glowing ice-cyan forward chevron (echoing Overture's neon cyan wordmark)
    chevron = [
        (cx, cy - 19 * s),
        (cx + 18 * s, cy + 1 * s),
        (cx + 10.5 * s, cy + 8 * s),
        (cx, cy - 4 * s),
        (cx - 10.5 * s, cy + 8 * s),
        (cx - 18 * s, cy + 1 * s),
    ]
    chev_glow = Image.new("RGBA", (SIZE, SIZE), (102, 250, 255, 0))
    ImageDraw.Draw(chev_glow).polygon(chevron, fill=(102, 250, 255, 160))
    chev_glow = chev_glow.filter(ImageFilter.GaussianBlur(4.5 * s))
    layer = Image.alpha_composite(layer, chev_glow)

    chev_mask = Image.new("L", (SIZE, SIZE), 0)
    ImageDraw.Draw(chev_mask).polygon(chevron, fill=255)
    chev_grad = _vertical_gradient(SIZE, (236, 255, 255, 255), (126, 244, 252, 255))
    layer.paste(chev_grad, (0, 0), chev_mask)

    return layer


def _draw_ball(s: float, bx: float, by: float, ball_r: float) -> Image.Image:
    """Draws a smoothly 3D-shaded sunset-gold game ball."""
    ball = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    bd = ImageDraw.Draw(ball)

    steps = 36
    outer_col = (218, 98, 22, 255)
    mid_col = (255, 174, 38, 255)
    hi_col = (255, 228, 138, 255)
    for i in range(steps, 0, -1):
        t = i / steps
        r = ball_r * (0.22 + 0.78 * t)
        ox = -ball_r * 0.28 * (1.0 - t)
        oy = -ball_r * 0.30 * (1.0 - t)
        if t > 0.45:
            col = _lerp_color(mid_col, outer_col, (t - 0.45) / 0.55)
        else:
            col = _lerp_color(hi_col, mid_col, t / 0.45)
        bd.ellipse([bx + ox - r, by + oy - r, bx + ox + r, by + oy + r], fill=col)

    # Soft specular gleam (transparent warm-white background prevents dark fringe during blur)
    gleam = Image.new("RGBA", (SIZE, SIZE), (255, 248, 224, 0))
    gd = ImageDraw.Draw(gleam)
    hr = ball_r * 0.24
    hx, hy = bx - ball_r * 0.32, by - ball_r * 0.34
    gd.ellipse([hx - hr, hy - hr, hx + hr, hy + hr], fill=(255, 250, 228, 225))
    gleam = gleam.filter(ImageFilter.GaussianBlur(ball_r * 0.09))
    ball = Image.alpha_composite(ball, gleam)

    mask = Image.new("L", (SIZE, SIZE), 0)
    ImageDraw.Draw(mask).ellipse([bx - ball_r, by - ball_r, bx + ball_r, by + ball_r], fill=255)
    clipped = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    clipped.paste(ball, (0, 0), mask)
    return clipped


def _draw_shot_and_ball(
    img: Image.Image, s: float, robot_xy: tuple[float, float], ball_xy: tuple[float, float], angle_deg: float
) -> Image.Image:
    """Draws the glowing shot trajectory from the robot's front launcher to the ball, plus the shaded ball."""
    rx, ry = robot_xy
    bx, by = ball_xy
    rad = math.radians(angle_deg)
    dx = math.sin(rad)
    dy = -math.cos(rad)

    start_x = rx + dx * 52 * s
    start_y = ry + dy * 52 * s
    end_x = bx - dx * 34 * s
    end_y = by - dy * 34 * s

    # Soft amber glow along the trajectory
    glow = Image.new("RGBA", (SIZE, SIZE), (255, 180, 52, 0))
    gd = ImageDraw.Draw(glow)
    gd.line([(start_x, start_y), (end_x, end_y)], fill=(255, 180, 52, 130), width=int(round(12 * s)))
    glow = glow.filter(ImageFilter.GaussianBlur(7 * s))
    img = Image.alpha_composite(img, glow)

    # 3 distinct glowing motion dashes growing brighter toward the ball
    trail = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    td = ImageDraw.Draw(trail)
    segs = [
        (0.00, 0.14, 175, 5.4),
        (0.42, 0.57, 225, 6.4),
        (0.84, 1.00, 255, 7.4),
    ]
    for t0, t1, alpha, w in segs:
        x0, y0 = _lerp(start_x, end_x, t0), _lerp(start_y, end_y, t0)
        x1, y1 = _lerp(start_x, end_x, t1), _lerp(start_y, end_y, t1)
        color = (255, 204, 88, alpha)
        td.line([(x0, y0), (x1, y1)], fill=color, width=int(round(w * s)))
        r = (w * s) / 2
        td.ellipse([x0 - r, y0 - r, x0 + r, y0 + r], fill=color)
        td.ellipse([x1 - r, y1 - r, x1 + r, y1 + r], fill=color)
    img = Image.alpha_composite(img, trail)

    # Ball drop shadow on the field
    ball_r = 25 * s
    shadow = Image.new("RGBA", (SIZE, SIZE), (8, 4, 20, 0))
    sd = ImageDraw.Draw(shadow)
    sd.ellipse(
        [bx - ball_r + 3 * s, by - ball_r + 7 * s, bx + ball_r + 3 * s, by + ball_r + 7 * s],
        fill=(8, 4, 20, 180),
    )
    shadow = shadow.filter(ImageFilter.GaussianBlur(6 * s))
    img = Image.alpha_composite(img, shadow)

    img = Image.alpha_composite(img, _draw_ball(s, bx, by, ball_r))
    return img


def draw() -> Image.Image:
    s = SIZE / 256
    img = _draw_background(s)

    # Diagonal composition: robot in lower-left aimed directly at the ball in upper-right
    robot_xy = (100 * s, 154 * s)
    ball_xy = (196 * s, 58 * s)
    angle_deg = 45.0

    robot_upright = _draw_robot_layer(s)
    robot_rot = robot_upright.rotate(-angle_deg, resample=Image.BICUBIC, expand=False)
    dx = int(round(robot_xy[0] - SIZE / 2))
    dy = int(round(robot_xy[1] - SIZE / 2))
    robot_placed = ImageChops.offset(robot_rot, dx, dy)

    # Soft drop shadow under the robot so it pops over the neon Overture emblem
    alpha = robot_placed.getchannel("A")
    shadow = Image.new("RGBA", (SIZE, SIZE), (6, 3, 18, 210))
    shadow.putalpha(alpha.point(lambda a: int(a * 0.82)))
    shadow = ImageChops.offset(shadow, int(round(3 * s)), int(round(8 * s))).filter(ImageFilter.GaussianBlur(8 * s))

    tile_mask = _rounded_mask(SIZE, 8 * s, 54 * s)
    img = Image.alpha_composite(img, Image.composite(shadow, Image.new("RGBA", (SIZE, SIZE)), tile_mask))
    img = _draw_shot_and_ball(img, s, robot_xy, ball_xy, angle_deg)
    img = Image.alpha_composite(img, Image.composite(robot_placed, Image.new("RGBA", (SIZE, SIZE)), tile_mask))
    return img


def main() -> None:
    img = draw()
    window = ROOT / "desktop-ui/src/main/resources/dev/ftcsim/ui/icon.png"
    img.resize((256, 256), Image.LANCZOS).save(window)
    ico = ROOT / "app/installer/FTC-Sim.ico"
    img.save(ico, format="ICO", sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
    print(window, ico)


if __name__ == "__main__":
    main()
