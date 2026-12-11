#!/usr/bin/env python3
"""Rasterize the production AGSL with Skia. Run with skia-python and numpy installed."""
import argparse
from pathlib import Path

import numpy as np
import skia

ROOT = Path(__file__).resolve().parents[1]
SHADER = ROOT / "TMessagesProj/src/main/res/raw/liquid_glass_shader.agsl"
WIDTH, HEIGHT = 352, 128


def backdrop(theme, flat=False):
    y, x = np.mgrid[:HEIGHT, :WIDTH]
    pattern = ((x // 11) ^ (y // 11)) & 1
    colors = [(33, 75, 96), (214, 125, 70)] if theme == "dark" else [(91, 158, 242), (242, 228, 197)]
    rgb = np.array(colors, dtype=np.uint8)[pattern]
    if flat:
        rgb[:] = 24 if theme == "dark" else 228
    return np.dstack((rgb, np.full_like(pattern, 255, dtype=np.uint8)))


def render(effect, pixels, *, theme="dark", clear=False, scale=1, center=(176, 66),
           size=(112, 62), intensity=1.2, press=0.0, light=0.35, smoothing=0.0, arrow=False):
    src = skia.Image.fromarray(pixels[::scale, ::scale].copy(), colorType=skia.kRGBA_8888_ColorType)
    builder = skia.RuntimeShaderBuilder(effect)
    builder.setChild("img", src.makeShader(skia.TileMode.kClamp, skia.TileMode.kClamp,
                                           skia.SamplingOptions(skia.FilterMode.kLinear)))
    tint = (0.08, 0.1, 0.13) if theme == "dark" else (0.96, 0.97, 0.99)
    w, h = size
    uniforms = {
        "geometry": [center[0] / scale, center[1] / scale, w / (2 * scale), h / (2 * scale)],
        "radius": [min(w, h) / (2 * scale)] * 4,
        "optics": [min(10, h / 3) / scale, intensity, 1.5, 1.0 / scale],
        "scene": [0.5, 0.5, WIDTH / scale - 0.5, HEIGHT / scale - 0.5],
        "material": [float(clear), light, press, 1.0],
        "tint": [*tint, 0.32],
        "arrow": [8 / scale, 2 / scale, 2 / scale, 20 / scale] if arrow else [0.] * 4,
        "arrow_axis": [0.0, -h / (2 * scale), 0.0, -1.0] if arrow else [0.] * 4,
        "dock": [0., 10 / scale, 47 / scale, 20 / scale],
        "merge": [smoothing / scale, 0., 0., 0.],
    }
    for key, value in uniforms.items():
        builder.setUniform(key, value)

    info = skia.ImageInfo.Make(WIDTH // scale, HEIGHT // scale, skia.kRGBA_F32_ColorType,
                               skia.kPremul_AlphaType)
    surface = skia.Surface.MakeRaster(info)
    surface.getCanvas().drawPaint(skia.Paint(Shader=builder.makeShader()))
    out = surface.makeImageSnapshot().toarray(colorType=skia.kRGBA_F32_ColorType, alphaType=skia.kPremul_AlphaType)
    assert np.isfinite(out).all()
    assert out.min() >= 0.0 and out.max() <= 1.0
    assert (out[..., :3] <= out[..., 3:] + 1e-6).all(), "premultiplied output"
    assert out[-1, -1, 3] == 0.0
    return out


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--preview", type=Path)
    args = parser.parse_args()
    effect = skia.RuntimeEffect.MakeForShader(SHADER.read_text())

    cases = 0
    for theme in ("light", "dark"):
        pixels = backdrop(theme)
        for scale in (1, 2):
            for clear in (False, True):
                for press in (0.0, 0.5, 1.0):
                    for light in (0.0, 0.5, 1.0):
                        warped = render(effect, pixels, theme=theme, scale=scale,
                                        clear=clear, press=press, light=light)
                        straight = render(effect, pixels, theme=theme, scale=scale,
                                          clear=clear, press=press, light=light, intensity=0.0)
                        rim = np.s_[36 // scale:48 // scale, 143 // scale:209 // scale, :3]
                        assert np.abs(warped[rim] - straight[rim]).mean() > 0.012, "missing refraction"
                        assert warped[66 // scale, 176 // scale, 3] == 1
                        cases += 1
        flat = backdrop(theme, flat=True)
        a = render(effect, flat, theme=theme, light=0.0)
        b = render(effect, flat, theme=theme, light=1.0, press=0.7)
        assert np.abs(a[..., :3] - b[..., :3]).max() > 0.015, "static reflection"
        regular = render(effect, pixels, theme=theme)
        clear = render(effect, pixels, theme=theme, clear=True)
        assert np.abs(regular - clear).max() > 0.06, "materials have identical optics"

    flat = backdrop("dark", flat=True)
    flat[..., 3] = 120
    result = render(effect, flat, clear=True)
    assert np.allclose(result[55:80, 145:200, 3], 120 / 255, atol=1e-5), "semi-transparent input became opaque"
    flat[40:51, :, 3] = 0
    result = render(effect, flat, clear=True)
    assert result[35:38, 155:197, 3].min() >= 120 / 255 - 1e-5, "transparent displaced tap lost coverage"
    assert render(effect, flat, size=(1, 1), center=(0.5, 0.5))[0, 0, 3] > 0

    pixels = backdrop("light")
    arrow = render(effect, pixels, theme="light", arrow=True)
    no_arrow = render(effect, pixels, theme="light")
    assert arrow[31, 175, 3] > 0.9 and no_arrow[31, 175, 3] == 0, "missing arrow geometry"
    joined = render(effect, pixels, center=(176, 60), size=(100, 54), smoothing=4, press=0.5)
    separate = render(effect, pixels, center=(176, 60), size=(100, 54), press=0.5)
    assert joined[89, 175, 3] > separate[89, 175, 3], "missing merged silhouette"

    # Move over a fixed sharp edge. The capsule-local output must change with the page.
    pixels[:, :176, :3] = 40
    pixels[:, 176:, :3] = 220
    for x in (2, 134, 176, 222, 351):
        moved = render(effect, pixels, clear=True, press=1.0, center=(x, 65), size=(88, 52))
        assert moved[65, x, 3] == 1, "lost capture when moving"
        if x == 134:
            left = moved[65, x, :3].mean()
        elif x == 222:
            assert moved[65, x, :3].mean() - left > 0.45, "capsule carried a stale snapshot"

    print(f"PASS: {cases} refraction cases, material contrast, moving light, translucent and empty taps, arrow, merge and live drag")
    if args.preview:
        rows = []
        for theme in ("light", "dark"):
            pixels = backdrop(theme)
            panels = []
            for clear, press in ((False, 0.0), (True, 0.0), (True, 1.0)):
                size = (282, 64) if press == 0 else (118, 62)
                glass = render(effect, pixels, theme=theme, clear=clear, press=press, size=size)
                out = glass[..., :3] + pixels[..., :3] / 255 * (1 - glass[..., 3:])
                panels.append(np.rint(out * 255).astype(np.uint8))
            rows.append(np.concatenate(panels, axis=1))
        rgb = np.concatenate(rows)
        rgba = np.dstack((rgb, np.full(rgb.shape[:2], 255, dtype=np.uint8)))
        skia.Image.fromarray(rgba, colorType=skia.kRGBA_8888_ColorType).save(str(args.preview))


if __name__ == "__main__":
    main()
