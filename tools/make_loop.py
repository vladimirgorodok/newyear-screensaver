#!/usr/bin/env python3
import math, os, subprocess, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

W, H = 1920, 1080
FPS = 30
DUR = 12.0
NFR = int(FPS * DUR)
OUT = "/root/workspace/newyear-screensaver/assets/video.mp4"
POSTER = "/root/workspace/newyear-screensaver/assets/poster-new.png"

base = Image.open(POSTER).convert("RGB")
# Scale base to slightly larger than 1080p so we can pan/zoom without edges
BW, BH = 2112, 1188
base = base.resize((BW, BH), Image.LANCZOS)

# static vignette (kept mild; most mood is already in the photo)
yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
nx = (xx - W / 2) / (W / 2)
ny = (yy - H / 2) / (H / 2)
vig = 1.0 - 0.22 * np.clip((nx * nx * 0.75 + ny * ny * 0.9), 0, 1) ** 1.5
vig = vig.astype(np.float32)[..., None]

# deterministic snow particles; vertical speed is integer wraps per loop -> seamless
rng = np.random.default_rng(1991)
NP = 140
px = rng.random(NP)
py = rng.random(NP)
wraps = rng.integers(1, 4, NP).astype(np.float32)  # full screen traversals per loop
rad = rng.uniform(1.2, 4.2, NP).astype(np.float32)
alpha = rng.uniform(0.25, 0.85, NP).astype(np.float32)
ph = rng.random(NP) * 2 * math.pi
sway = rng.uniform(0.004, 0.018, NP).astype(np.float32)
SW, SH = 960, 540  # snow drawn at half res for speed

def snow_layer(t):
    """t in [0,1). Returns RGBA PIL image at SW x SH."""
    img = Image.new("L", (SW, SH), 0)
    d = ImageDraw.Draw(img)
    for i in range(NP):
        y = (py[i] + t * wraps[i]) % 1.0
        x = (px[i] + sway[i] * math.sin(2 * math.pi * t + ph[i])) % 1.0
        cx, cy = x * SW, y * SH
        r = rad[i] * 0.5
        # small soft flake
        d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=int(255 * alpha[i]))
    img = img.filter(ImageFilter.GaussianBlur(1.1))
    rgba = Image.merge("RGBA", (Image.new("L", (SW, SH), 255),)*3 + (img,))
    return rgba.resize((W, H), Image.BILINEAR)

# warm lamp twinkle mask: subtle pulsing brightness of center-left area
def twinkle_mask(t):
    pulse = 0.5 + 0.5 * math.sin(2 * math.pi * t * 3)  # 3 cycles per loop, seamless
    return 0.04 * pulse

proc = subprocess.Popen([
    "ffmpeg", "-y", "-hide_banner", "-loglevel", "error",
    "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{W}x{H}", "-r", str(FPS), "-i", "-",
    "-c:v", "libx264", "-preset", "medium", "-crf", "19", "-pix_fmt", "yuv420p",
    "-profile:v", "high", "-level", "4.0", "-movflags", "+faststart", OUT
], stdin=subprocess.PIPE)

for f in range(NFR):
    t = f / NFR
    ang = 2 * math.pi * t
    # zoom 1.00..1.04 smoothly returning to start (seamless)
    z = 1.0 + 0.04 * (0.5 - 0.5 * math.cos(ang))
    # gentle horizontal + vertical drift over full loop
    dx = 0.02 * math.sin(ang)
    dy = 0.012 * math.sin(ang + math.pi / 2) - 0.012
    # crop window out of BW x BH
    crop_w = BW / (1.04 + 0.02) * (1.0 / 1.0)
    # simpler: map to 16:9 crop with zoom
    cw = BW / (1.06 + 0.04 * z) * 1.0
    ch = cw * 9 / 16
    cx = BW / 2 + dx * BW * 0.5
    cy = BH / 2 + dy * BH * 0.5
    # clamp
    cx = min(max(cx, cw / 2), BW - cw / 2)
    cy = min(max(cy, ch / 2), BH - ch / 2)
    frame = base.crop((int(cx - cw / 2), int(cy - ch / 2), int(cx + cw / 2), int(cy + ch / 2)))
    frame = frame.resize((W, H), Image.BILINEAR).convert("RGBA")

    snow = snow_layer(t)
    frame = Image.alpha_composite(frame, snow).convert("RGB")

    arr = np.asarray(frame).astype(np.float32) / 255.0
    # warm twinkle + vignette
    arr = arr * (1.0 + twinkle_mask(t))
    arr = np.clip(arr * vig, 0, 1)
    out = (arr * 255).astype(np.uint8)
    proc.stdin.write(out.tobytes())
    if f % 60 == 0:
        print(f"frame {f}/{NFR}", flush=True)

proc.stdin.close()
rc = proc.wait()
print("ffmpeg rc:", rc, "saved:", OUT)
