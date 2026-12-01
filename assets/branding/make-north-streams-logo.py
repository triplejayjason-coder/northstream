#!/usr/bin/env python3
"""North Streams logo — composed from the owner's own assets only.
No AI imagery, no redrawn logo: the red G is his canonical signature
mark (logo-signature-g.jpg), cropped to its content; the wordmark is
set in Audiowide (the GOAT brand heading font, OFL) and the bylines
in Noto Sans. Black / red / white — the GOAT palette.
Outputs (PNG, pure black background so the G blends seamlessly):
  north-streams-logo.png  — landscape lockup, 2400x1350
  north-streams-icon.png  — square app icon, 1024x1024
"""
from PIL import Image, ImageDraw, ImageFont

BRANDING = "/home/hatch/workspace/northstream/assets/branding"
G_SRC = "/home/hatch/workspace/goat-tees/logo-signature-g.jpg"
AUDIOWIDE = f"{BRANDING}/fonts/Audiowide-Regular.ttf"
NOTO = "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf"

RED = (227, 6, 19)        # GOAT button red
WHITE = (245, 245, 245)
BLACK = (0, 0, 0)


def load_g():
    """Crop the red G to its content (drop the black margins)."""
    g = Image.open(G_SRC).convert("RGB")
    gray = g.convert("L")
    # Anything brighter than near-black belongs to the mark.
    bbox = gray.point(lambda p: 255 if p > 25 else 0).getbbox()
    pad = 10
    x0, y0, x1, y1 = bbox
    return g.crop((max(0, x0 - pad), max(0, y0 - pad),
                   min(g.width, x1 + pad), min(g.height, y1 + pad)))


def tracked_size(draw, text, font, tracking):
    w = sum(draw.textlength(ch, font=font) for ch in text) + tracking * (len(text) - 1)
    asc, desc = font.getmetrics()
    return int(w), asc + desc


def draw_tracked(draw, cx, y, text, font, tracking, fill):
    """Draw text centered on cx at height y, with letter tracking."""
    widths = [draw.textlength(ch, font=font) for ch in text]
    total = sum(widths) + tracking * (len(text) - 1)
    x = cx - total / 2
    for ch, w in zip(text, widths):
        draw.text((x, y), ch, font=font, fill=fill)
        x += w + tracking
    return int(total)


def fit_font(draw, text, path, start_size, tracking, max_w):
    size = start_size
    while size > 40:
        font = ImageFont.truetype(path, size)
        w, _ = tracked_size(draw, text, font, tracking)
        if w <= max_w:
            return font
        size -= 6
    return ImageFont.truetype(path, size)


def rounded_line(draw, x0, x1, cy, h, fill):
    draw.rounded_rectangle([x0, cy - h // 2, x1, cy + h // 2],
                           radius=h // 2, fill=fill)


def draw_steam_lines(draw, box, amplitude=16, wavelength=240):
    """Flowing 'stream' lines through the G — wavy, like channels
    passing through the mark. White reads against the red G; red
    reads against the black around it. Lines run a little past the
    G on both sides, as if flowing in and out."""
    import math
    x0, y0, x1, y1 = box
    w, h = x1 - x0, y1 - y0
    for frac, color, width, phase in (
        (0.36, (255, 255, 255), 12, 0.0),
        (0.64, RED, 10, 1.9),
    ):
        cy = y0 + h * frac
        pts = []
        steps = 220
        for i in range(steps + 1):
            x = x0 - 60 + (w + 120) * i / steps
            y = cy + amplitude * math.sin(2 * math.pi * (x - x0) / wavelength + phase)
            pts.append((x, y))
        draw.line(pts, fill=color, width=width, joint="curve")


def g_with_mask():
    """The G as a cut-out (mask of the red mark, black knocked out),
    so it can layer over the play button instead of pasting a black box."""
    from PIL import ImageFilter
    g = load_g()
    mask = g.convert("L").point(lambda p: 255 if p > 30 else 0)
    mask = mask.filter(ImageFilter.MinFilter(3))  # drop JPEG specks
    return g, mask


def make_lockup():
    W, H = 2400, 1350
    img = Image.new("RGB", (W, H), BLACK)
    d = ImageDraw.Draw(img)
    cx = W // 2

    # --- Title: NORTH STREAMS, Audiowide, white ---
    title_font = fit_font(d, "NORTH STREAMS", AUDIOWIDE, 200, 34, 2050)
    tw, th = tracked_size(d, "NORTH STREAMS", title_font, 34)

    # --- Play button (base layer) ---
    pb = Image.open(f"{BRANDING}/north-streams-play-button.png").convert("RGBA")
    pb_w = 1150
    pb_h = int(pb.height * pb_w / pb.width)
    pb = pb.resize((pb_w, pb_h), Image.LANCZOS)

    # --- G mark (top layer), bigger than the pill so it stands proud ---
    from PIL import ImageFilter
    g, g_mask = g_with_mask()
    g_h = 720
    g_w = int(g.width * g_h / g.height)
    g = g.resize((g_w, g_h), Image.LANCZOS)
    g_mask = g_mask.resize((g_w, g_h), Image.LANCZOS)
    # Black outline around the G so the red mark reads against the red pill
    outline = g_mask.filter(ImageFilter.MaxFilter(21))

    # --- Bylines ---
    b1_font = ImageFont.truetype(NOTO, 56)
    b2_font = ImageFont.truetype(NOTO, 46)
    b1 = "BY TRIPLEJAY MARKETING SOLUTIONS"
    b2 = "A GOAT-TEES.CA OPEN SOURCE PROJECT"
    _, b1_h = tracked_size(d, b1, b1_font, 14)
    _, b2_h = tracked_size(d, b2, b2_font, 12)

    # --- Vertical stack, centered as a group ---
    mark_h = max(pb_h, g_h)
    gap_title_mark = 80
    gap_mark_b1 = 80
    gap_b1_b2 = 34
    stack_h = th + gap_title_mark + mark_h + gap_mark_b1 + b1_h + gap_b1_b2 + b2_h
    y = (H - stack_h) // 2

    draw_tracked(d, cx, y, "NORTH STREAMS", title_font, 34, WHITE)
    y += th + gap_title_mark

    # Combined mark: play button base, G layered on top, stream lines last
    mark_y = y
    pb_x, pb_y = cx - pb_w // 2, mark_y + (mark_h - pb_h) // 2
    img.paste(pb, (pb_x, pb_y), pb)
    g_x, g_y = cx - g_w // 2, mark_y + (mark_h - g_h) // 2
    img.paste((0, 0, 0), (g_x, g_y), outline)
    img.paste(g, (g_x, g_y), g_mask)
    draw_steam_lines(d, (g_x, g_y, g_x + g_w, g_y + g_h),
                     amplitude=22, wavelength=320)
    y += mark_h + gap_mark_b1

    draw_tracked(d, cx, y, b1, b1_font, 14, WHITE)
    y += b1_h + gap_b1_b2
    draw_tracked(d, cx, y, b2, b2_font, 12, RED)

    img.save(f"{BRANDING}/north-streams-logo.png")
    print("lockup:", img.size)


def make_icon():
    S = 1024
    img = Image.new("RGB", (S, S), BLACK)
    g = load_g()
    g_h = 780
    g_w = int(g.width * g_h / g.height)
    g = g.resize((g_w, g_h), Image.LANCZOS)
    img.paste(g, ((S - g_w) // 2, (S - g_h) // 2))
    d = ImageDraw.Draw(img)
    draw_steam_lines(d, ((S - g_w) // 2, (S - g_h) // 2,
                         (S + g_w) // 2, (S + g_h) // 2),
                       amplitude=26, wavelength=420)
    img.save(f"{BRANDING}/north-streams-icon.png")
    print("icon:", img.size)


if __name__ == "__main__":
    make_lockup()
    make_icon()
