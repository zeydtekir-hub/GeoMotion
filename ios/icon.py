import os
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "App", "AbsentMotion", "Assets.xcassets", "AppIcon.appiconset")
SIZE, SUPER, VIEW = 1024, 4, 84.0
VIOLET, WHITE, DARK = "#5B4BFF", "#FFFFFF", "#1C1C1E"
CURVE = ((32, 74), (58, 74), (50, 34), (76, 34))
STROKE, DIAMOND = 7.0, 10.5


def along(t):
    s = 1 - t
    w = (s ** 3, 3 * s * s * t, 3 * s * t * t, t ** 3)
    return tuple(sum(k * p[axis] for k, p in zip(w, CURVE)) for axis in (0, 1))


def glyph():
    n = SIZE * SUPER
    k, edge = n / VIEW, (108 - VIEW) / 2
    image = Image.new("L", (n, n), 0)
    draw = ImageDraw.Draw(image)
    place = lambda x, y: ((x - edge) * k, (y - edge) * k)
    r = STROKE / 2 * k
    for i in range(1201):
        x, y = place(*along(i / 1200))
        draw.ellipse((x - r, y - r, x + r, y + r), fill=255)
    for x, y in (CURVE[0], CURVE[3]):
        draw.polygon([place(x, y - DIAMOND), place(x + DIAMOND, y), place(x, y + DIAMOND), place(x - DIAMOND, y)], fill=255)
    return image.resize((SIZE, SIZE), Image.BOX)


def main():
    mask = glyph()
    light = Image.new("RGB", (SIZE, SIZE), VIOLET)
    light.paste(WHITE, mask=mask)
    dark = Image.new("RGB", (SIZE, SIZE), DARK)
    dark.paste("#8F84FF", mask=mask)
    tinted = Image.new("RGBA", (SIZE, SIZE), (255, 255, 255, 0))
    tinted.putalpha(mask)
    for name, image in (("icon-1024.png", light), ("icon-1024-dark.png", dark), ("icon-1024-tinted.png", tinted)):
        image.save(os.path.join(OUT, name), optimize=True)
    print(OUT)


if __name__ == "__main__":
    main()
