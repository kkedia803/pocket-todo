"""Renders Liquid Glass 9-patch PNGs (xxhdpi) for the home-screen widget.

Each image: soft drop shadow, clear tinted body, inner glow near the edge, a thin refraction
band just inside the rim, and a specular rim that is bright where light comes from (top-left)
with a fainter glint on the opposite edge. All effects depend only on distance-to-edge and the
edge normal, so the straight edges stretch cleanly as a 9-patch.
"""
import sys, numpy as np
from PIL import Image

SS = 4          # supersampling
DENSITY = 3.0   # xxhdpi px per dp

def render(radius_dp, fill, rim, glow, shadow, band=0.05, margin_dp=3.0, stretch_px=8):
    R = radius_dp * DENSITY
    m = margin_dp * DENSITY
    size = int(round(2 * R + 2 * m + stretch_px))
    S = size * SS
    ys, xs = np.mgrid[0:S, 0:S].astype(np.float32)
    x = (xs + 0.5) / SS; y = (ys + 0.5) / SS
    cx = cy = size / 2.0
    hx = hy = size / 2.0 - m
    px, py = x - cx, y - cy
    qx, qy = np.abs(px) - (hx - R), np.abs(py) - (hy - R)
    outside = np.sqrt(np.maximum(qx, 0) ** 2 + np.maximum(qy, 0) ** 2)
    inside = np.minimum(np.maximum(qx, qy), 0)
    d = outside + inside - R  # signed distance (px), negative inside

    # edge normal
    nx = np.where(qx > 0, np.sign(px) * np.maximum(qx, 0), 0.0)
    ny = np.where(qy > 0, np.sign(py) * np.maximum(qy, 0), 0.0)
    flat = (qx <= 0) & (qy <= 0)
    nx = np.where(flat, np.where(qx > qy, np.sign(px), 0.0), nx)
    ny = np.where(flat, np.where(qx > qy, 0.0, np.sign(py)), ny)
    nl = np.sqrt(nx ** 2 + ny ** 2) + 1e-6
    nx, ny = nx / nl, ny / nl
    light = (nx * -0.7071 + ny * -0.7071)       # +1 facing top-left
    key = np.clip(light, 0, 1) ** 1.3
    back = np.clip(-light, 0, 1) ** 1.6

    cov = np.clip(0.5 - d * SS / SS, 0, 1)       # antialiased coverage
    depth = np.maximum(-d, 0)

    def over(dst, rgb, a):
        a = a[..., None]
        out_a = a + dst[..., 3:4] * (1 - a)
        out_rgb = (np.array(rgb, np.float32) * a + dst[..., :3] * dst[..., 3:4] * (1 - a)) / np.maximum(out_a, 1e-6)
        return np.concatenate([out_rgb, out_a], axis=-1)

    img = np.zeros((S, S, 4), np.float32)
    # drop shadow (outside, offset down)
    sd = (np.sqrt(np.maximum(qx, 0) ** 2 + np.maximum(np.abs(py - 1.5 * DENSITY) - (hy - R), 0) ** 2) - R)
    sh = shadow * np.exp(-(np.maximum(sd, 0) / (2.2 * DENSITY)) ** 2) * (1 - cov)
    img = over(img, (0.04, 0.02, 0.10), sh)
    # body
    img = over(img, fill[:3], fill[3] * cov)
    # refraction band: a faint darker ring just inside the rim
    bw0, bw1 = 1.6 * DENSITY, 5.0 * DENSITY
    bandm = np.clip((depth - bw0) / 2.0, 0, 1) * np.clip((bw1 - depth) / 6.0, 0, 1)
    img = over(img, (0.0, 0.0, 0.05), band * bandm * cov)
    # inner glow
    gw = 12 * DENSITY
    g = glow * np.clip(1 - depth / gw, 0, 1) ** 2 * (0.45 + 0.55 * key + 0.25 * back)
    img = over(img, (1, 1, 1), g * cov)
    # specular rim
    rw = 1.4 * DENSITY
    rimm = np.clip((rw - depth) / 1.2 + 0.5, 0, 1)
    r = rim * (0.22 + 0.78 * key + 0.5 * back)
    img = over(img, (1, 1, 1), np.clip(r, 0, 1) * rimm * cov)

    # downsample
    out = img.reshape(size, SS, size, SS, 4).mean(axis=(1, 3))
    rgba = np.clip(out * 255 + 0.5, 0, 255).astype(np.uint8)

    # 9-patch frame
    full = np.zeros((size + 2, size + 2, 4), np.uint8)
    full[1:-1, 1:-1] = rgba
    s0 = size // 2 - stretch_px // 2
    blk = np.array([0, 0, 0, 255], np.uint8)
    full[0, 1 + s0:1 + s0 + stretch_px] = blk          # horizontal stretch
    full[1 + s0:1 + s0 + stretch_px, 0] = blk          # vertical stretch
    full[-1, 1:-1] = blk                               # content area = everything (no padding)
    full[1:-1, -1] = blk
    return Image.fromarray(full, "RGBA")

out = sys.argv[1]
W = (1, 1, 1)
variants = {
    # widget bodies, radius 32dp
    "wg_liquid_on_dark":  dict(radius_dp=32, fill=(0.08, 0.06, 0.14, 0.16), rim=0.95, glow=0.22, shadow=0.28),
    "wg_liquid_on_light": dict(radius_dp=32, fill=(1, 1, 1, 0.34), rim=1.0, glow=0.40, shadow=0.18),
    "wg_frost_on_dark":   dict(radius_dp=32, fill=(0.09, 0.08, 0.13, 0.62), rim=0.75, glow=0.12, shadow=0.30),
    "wg_frost_on_light":  dict(radius_dp=32, fill=(1, 1, 1, 0.78), rim=1.0, glow=0.30, shadow=0.18),
    # selected-tab / pager / add "lens" capsules, radius 18dp
    "wg_lens_on_dark":    dict(radius_dp=18, fill=(1, 1, 1, 0.22), rim=0.95, glow=0.18, shadow=0.18, margin_dp=1.5, band=0.0),
    "wg_lens_on_light":   dict(radius_dp=18, fill=(1, 1, 1, 0.66), rim=1.0, glow=0.30, shadow=0.12, margin_dp=1.5, band=0.0),
}
for name, kw in variants.items():
    render(**kw).save(f"{out}/{name}.9.png", optimize=True)
    print(name)
