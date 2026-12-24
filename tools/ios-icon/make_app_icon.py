"""Draws the iOS app icon from Android's adaptive launcher icon (app/src/main/res/drawable/
ic_launcher_foreground.xml on ic_launcher_background #073B6F). iOS wants one 1024 x 1024 PNG
with no transparency and rounds the corners itself.

Usage: py -3 tools/ios-icon/make_app_icon.py <output.png>
"""
import sys

from PIL import Image, ImageDraw

NAVY = (0x07, 0x3B, 0x6F)
WHITE = (0xFF, 0xFF, 0xFF)
AMBER = (0xFF, 0xB7, 0x4D)
SIZE = 1024
SUPERSAMPLE = 4
# The part of the 108-unit adaptive canvas shown: Android's safe zone (21..87) plus a margin,
# so the drawing fills about four fifths of the iOS icon.
VIEW_START, VIEW_END = 12.0, 96.0


def main(path: str) -> None:
    big = SIZE * SUPERSAMPLE
    scale = big / (VIEW_END - VIEW_START)
    image = Image.new("RGB", (big, big), NAVY)
    draw = ImageDraw.Draw(image)

    def point(x, y):
        return ((x - VIEW_START) * scale, (y - VIEW_START) * scale)

    def dot(x, y, radius, color):
        cx, cy = point(x, y)
        r = radius * scale
        draw.ellipse((cx - r, cy - r, cx + r, cy + r), fill=color)

    def polyline(points, width, color):
        for (x1, y1), (x2, y2) in zip(points, points[1:]):
            draw.line((point(x1, y1), point(x2, y2)), fill=color, width=round(width * scale))
        for x, y in points:  # round caps and joins
            dot(x, y, width / 2, color)

    # Three QR finder-style corner marks and their centre squares.
    for corner in ([(27, 43), (27, 27), (43, 27)], [(65, 27), (81, 27), (81, 43)], [(27, 65), (27, 81), (43, 81)]):
        polyline(corner, 5, WHITE)
    for x, y in ((34, 34), (68, 34), (34, 68)):
        draw.rectangle((point(x, y), point(x + 6, y + 6)), fill=WHITE)

    # The sound source and three waves spreading towards the free corner.
    dot(52, 52, 3, AMBER)
    for radius in (10, 18, 26):
        left, top = point(52 - radius, 52 - radius)
        right, bottom = point(52 + radius, 52 + radius)
        stroke = 4 * scale
        draw.arc((left - stroke / 2, top - stroke / 2, right + stroke / 2, bottom + stroke / 2), 0, 90, fill=AMBER, width=round(stroke))
        dot(52 + radius, 52, 2, AMBER)
        dot(52, 52 + radius, 2, AMBER)

    image.resize((SIZE, SIZE), Image.LANCZOS).save(path, "PNG")


if __name__ == "__main__":
    main(sys.argv[1])
