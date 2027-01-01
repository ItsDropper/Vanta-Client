#!/usr/bin/env python3
"""Draws the built-in mod glyphs as one family. Run from the repository root; needs Pillow.

Every icon shares a 24-unit grid with the drawing kept inside 4..20, one stroke weight,
round caps and joins, outlines only and a single white. Change those here, never per icon.
"""
import math
from PIL import Image, ImageDraw

OUT = "src/main/resources/assets/vanta/feature_icons/glyph"
SIZE, SS, UNIT, STROKE = 128, 8, 4.5, 1.75
ORIGIN = SIZE / 2 - 12 * UNIT


class Glyph:
    def __init__(self):
        self.mask = Image.new("L", (SIZE * SS, SIZE * SS), 0)
        self.draw = ImageDraw.Draw(self.mask)

    def _p(self, p):
        return ((ORIGIN + p[0] * UNIT) * SS, (ORIGIN + p[1] * UNIT) * SS)

    def line(self, *points, width=STROKE, ink=255):
        r = width * UNIT * SS / 2
        pts = [self._p(p) for p in points]
        for a, b in zip(pts, pts[1:]):
            self.draw.line([a, b], fill=ink, width=round(r * 2))
        for x, y in pts:
            self.draw.ellipse([x - r, y - r, x + r, y + r], fill=ink)

    def loop(self, *points):
        self.line(*points, points[0])

    def arc(self, cx, cy, radius, start, end):
        steps = max(8, int(abs(end - start) / 4))
        self.line(*[(cx + radius * math.cos(math.radians(start + (end - start) * i / steps)),
                     cy + radius * math.sin(math.radians(start + (end - start) * i / steps)))
                    for i in range(steps + 1)])

    def circle(self, cx, cy, radius):
        self.arc(cx, cy, radius, 0, 360)

    def dot(self, x, y, size=2.2):
        self.line((x, y), (x, y), width=size)

    def box(self, x0, y0, x1, y1, r=1.2):
        points = []
        for cx, cy, start in ((x1 - r, y0 + r, 270), (x1 - r, y1 - r, 0), (x0 + r, y1 - r, 90), (x0 + r, y0 + r, 180)):
            points += [(cx + r * math.cos(math.radians(start + i * 15)),
                        cy + r * math.sin(math.radians(start + i * 15))) for i in range(7)]
        self.loop(*points)

    def curve(self, p0, p1, p2, p3, steps=24):
        points = []
        for i in range(steps + 1):
            t, u = i / steps, 1 - i / steps
            points.append(tuple(u ** 3 * a + 3 * u * u * t * b + 3 * u * t * t * c + t ** 3 * d
                                for a, b, c, d in zip(p0, p1, p2, p3)))
        self.line(*points)

    def slash(self):
        """The "turned off" stroke, with a gap cut around it so it stays readable."""
        self.line((4.5, 19.5), (19.5, 4.5), width=STROKE * 2.8, ink=0)
        self.line((4.5, 19.5), (19.5, 4.5))

    def flame(self, cx, top, bottom, half):
        h = bottom - top
        self.curve((cx, top), (cx + half * 0.3, top + h * 0.28), (cx + half, top + h * 0.38), (cx + half, top + h * 0.65))
        self.curve((cx + half, top + h * 0.65), (cx + half, bottom - h * 0.12), (cx + half * 0.6, bottom), (cx, bottom))
        self.curve((cx, bottom), (cx - half * 0.6, bottom), (cx - half, bottom - h * 0.12), (cx - half, top + h * 0.65))
        self.curve((cx - half, top + h * 0.65), (cx - half, top + h * 0.45), (cx - half * 0.6, top + h * 0.35), (cx - half * 0.45, top + h * 0.28))
        self.curve((cx - half * 0.45, top + h * 0.28), (cx - half * 0.3, top + h * 0.45), (cx, top + h * 0.3), (cx, top))

    def save(self, name):
        alpha = self.mask.resize((SIZE, SIZE), Image.LANCZOS)
        image = Image.new("RGBA", (SIZE, SIZE), (255, 255, 255, 0))
        image.putalpha(alpha)
        image.save(f"{OUT}/{name}.png", optimize=True)


def anchoroptimizer(g):
    g.circle(12, 6.2, 2.2); g.line((12, 8.4), (12, 20)); g.line((8.5, 11.5), (15.5, 11.5))
    g.arc(12, 13, 7, 10, 170)

def armorhud(g):
    g.loop((12, 4), (19, 6.5), (19, 12), (16.5, 16.8), (12, 20), (7.5, 16.8), (5, 12), (5, 6.5))

def _bubble(g):
    g.line((9, 16.5), (6, 16.5), (4, 14.5), (4, 6), (6, 4), (18, 4), (20, 6), (20, 14.5), (18, 16.5), (13, 16.5), (9, 20), (9, 16.5))

def chattimestamps(g):
    _bubble(g); g.line((12, 7.5), (12, 10.5), (14.8, 12))

def chattools(g):
    _bubble(g); g.circle(11.2, 9.5, 2.6); g.line((13.2, 11.5), (15.2, 13.5))

def cpshud(g):
    g.box(6, 4, 18, 20, 6); g.line((12, 4), (12, 10.5)); g.line((6, 10.5), (18, 10.5))

def crashpatch(g):
    k = math.sqrt(0.5)
    turn = lambda x, y: (12 + (x + y) * k, 12 + (y - x) * k)
    outline = [turn(5.5 + 4 * math.cos(math.radians(a)), 4 * math.sin(math.radians(a))) for a in range(-90, 91, 10)]
    outline += [turn(-5.5 + 4 * math.cos(math.radians(a)), 4 * math.sin(math.radians(a))) for a in range(90, 271, 10)]
    g.loop(*outline)
    for x, y in ((-1.7, 0), (1.7, 0), (0, -1.7), (0, 1.7)):
        g.dot(*turn(x, y), size=1.6)

def crystaloptimizer(g):
    g.loop((12, 4), (19, 10.5), (12, 20), (5, 10.5)); g.line((5, 10.5), (19, 10.5))
    g.line((12, 4), (9, 10.5), (12, 20), (15, 10.5), (12, 4))

def debughud(g):
    g.line((8, 8), (4, 12), (8, 16)); g.line((16, 8), (20, 12), (16, 16)); g.line((13.8, 5.5), (10.2, 18.5))

def disabledoubletapsprint(g):
    g.line((6, 6.5), (11.5, 12), (6, 17.5)); g.line((13, 6.5), (18.5, 12), (13, 17.5)); g.slash()

def flyboost(g):
    g.line((5, 11.5), (12, 4.5), (19, 11.5)); g.line((5, 19), (12, 12), (19, 19))

def fpshud(g):
    g.line((5, 19), (5, 14)); g.line((12, 19), (12, 9.5)); g.line((19, 19), (19, 5))

def fullbright(g):
    g.circle(12, 12, 3.6)
    for a in range(0, 360, 45):
        c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
        g.line((12 + 6.4 * c, 12 + 6.4 * s), (12 + 8 * c, 12 + 8 * s))

def groundfireheight(g):
    g.flame(9.5, 6, 17, 4.5); g.line((4, 20), (15, 20))
    g.line((18.5, 5), (18.5, 20)); g.line((16.8, 6.8), (18.5, 5), (20.2, 6.8)); g.line((16.8, 18.2), (18.5, 20), (20.2, 18.2))

def keystrokes(g):
    g.box(9.5, 5, 14.5, 10)
    for x in (3.5, 9.5, 15.5):
        g.box(x, 13.5, x + 5, 18.5)

def lowfire(g):
    g.line((12, 3.8), (12, 7)); g.line((10, 5.2), (12, 7.2), (14, 5.2)); g.flame(12, 9.5, 20, 4.5)

def motionblur(g):
    g.circle(15, 12, 5); g.line((4, 8), (7, 8)); g.line((4, 12), (6.5, 12)); g.line((4, 16), (7, 16))

def nametagutils(g):
    g.loop((4, 6.5), (13.5, 6.5), (20, 12), (13.5, 17.5), (4, 17.5)); g.dot(8.2, 12, 2.6)

def noexplosioneffects(g):
    g.loop(*[(12 + (8 if i % 2 == 0 else 4.4) * math.cos(math.radians(i * 22.5 - 90)),
              12 + (8 if i % 2 == 0 else 4.4) * math.sin(math.radians(i * 22.5 - 90))) for i in range(16)])
    g.slash()

def oganimations(g):
    g.loop((20, 4), (20, 8), (11.5, 16.5), (7.5, 12.5), (16, 4))
    g.line((5, 12), (12, 19)); g.line((8, 16), (4.5, 19.5))

def performanceoptimizer(g):
    g.arc(12, 13.5, 8, 145, 395); g.line((12, 13.5), (16, 9.5)); g.dot(12, 13.5, 3)

def pinghud(g):
    for radius in (4.5, 8.8, 13):
        g.arc(12, 18.5, radius, 232, 308)
    g.dot(12, 18.5, 2.8)

def potioneffects(g):
    g.line((8.8, 4), (15.2, 4)); g.line((10, 4), (10, 9.5), (4.8, 18), (6, 20), (18, 20), (19.2, 18), (14, 9.5), (14, 4))
    g.line((7.4, 15), (16.6, 15))

def saturation(g):
    g.curve((12, 8.5), (8, 5), (4, 8), (4.5, 12.5)); g.curve((4.5, 12.5), (5, 17), (8.5, 21.5), (12, 19))
    g.curve((12, 19), (15.5, 21.5), (19, 17), (19.5, 12.5)); g.curve((19.5, 12.5), (20, 8), (16, 5), (12, 8.5))
    g.curve((12, 8.5), (12, 6.5), (12.8, 4.8), (15, 4))

def totemcounter(g):
    g.box(8, 4, 16, 11.5); g.dot(10.4, 7.8, 1.7); g.dot(13.6, 7.8, 1.7)
    g.line((4, 16), (8.5, 13.5), (15.5, 13.5), (20, 16)); g.line((9.5, 13.5), (10, 20), (14, 20), (14.5, 13.5))

def vanillahud(g):
    g.box(4, 13, 20, 19); g.line((9.33, 13), (9.33, 19)); g.line((14.66, 13), (14.66, 19))
    g.line((4.5, 8), (10, 8)); g.line((14, 8), (19.5, 8))

def zoom(g):
    g.circle(10.5, 10.5, 6.5); g.line((15.2, 15.2), (20, 20)); g.line((8, 10.5), (13, 10.5)); g.line((10.5, 8), (10.5, 13))


def lowshield(g):
    g.loop((12, 3.8), (18, 5.8), (18, 10), (15.8, 13.6), (12, 15.6), (8.2, 13.6), (6, 10), (6, 5.8))
    g.line((9, 17.8), (12, 20.2), (15, 17.8))

def itemsize(g):
    g.line((4, 9), (4, 4), (9, 4)); g.line((20, 15), (20, 20), (15, 20)); g.line((4.5, 4.5), (10, 10)); g.line((14, 14), (19.5, 19.5))
    g.box(9, 9, 15, 15)

def totempop(g):
    g.box(9.5, 7.5, 14.5, 12.5); g.line((8, 15.5), (12, 13.8), (16, 15.5)); g.line((12, 14), (12, 18.5))
    for a, b in (((4.5, 5), (6.5, 7)), ((19.5, 5), (17.5, 7)), ((4, 12), (6, 12)), ((20, 12), (18, 12))):
        g.line(a, b)

def hitcolor(g):
    g.curve((12, 4), (15, 8.5), (18, 11), (18, 14)); g.curve((18, 14), (18, 17.5), (15.5, 20), (12, 20))
    g.curve((12, 20), (8.5, 20), (6, 17.5), (6, 14)); g.curve((6, 14), (6, 11), (9, 8.5), (12, 4))

def clearweather(g):
    g.circle(9, 8.5, 3); g.line((9, 3.8), (9, 4)); g.line((4, 8.5), (4.2, 8.5))
    g.line((9, 20), (17, 20)); g.arc(9, 17, 3, 90, 270); g.arc(12.5, 14.5, 4, 190, 350); g.arc(17, 17, 3, 270, 450)

def cooldownhud(g):
    g.circle(12, 13, 7); g.line((12, 13), (12, 9)); g.line((9.5, 4), (14.5, 4))

def crosshair(g):
    g.line((12, 4.5), (12, 8.5)); g.line((12, 15.5), (12, 19.5))
    g.line((4.5, 12), (8.5, 12)); g.line((15.5, 12), (19.5, 12)); g.dot(12, 12)


def blockhighlight(g):
    g.loop((12, 4.5), (19, 8.5), (19, 16), (12, 20), (5, 16), (5, 8.5))
    g.line((5, 8.5), (12, 12.5), (19, 8.5)); g.line((12, 12.5), (12, 20))


def hitbox(g):
    for x, y, dx, dy in ((5, 4.5, 4, 4), (19, 4.5, -4, 4), (5, 19.5, 4, -4), (19, 19.5, -4, -4)):
        g.line((x + dx, y), (x, y), (x, y + dy))
    g.circle(12, 9.5, 2); g.line((9.5, 16), (9.5, 14), (14.5, 14), (14.5, 16))


def damagetint(g):
    g.box(4.5, 5.5, 19.5, 18.5, 2)
    g.line((12, 9), (12, 13)); g.dot(12, 15.8)


def tnttimer(g):
    g.circle(12, 13.5, 6); g.line((12, 10.5), (12, 13.5), (14.5, 13.5))
    g.line((10, 4.5), (14, 4.5)); g.line((12, 4.5), (12, 7))


def nowplaying(g):
    g.circle(7.5, 17, 2.4); g.circle(16.5, 15, 2.4)
    g.line((9.9, 17), (9.9, 6.5), (18.9, 4.5), (18.9, 15))


def durabilitywarning(g):
    g.loop((12, 4.5), (20, 19), (4, 19))
    g.line((12, 10), (12, 13.5)); g.dot(12, 16.3)


def wavycape(g):
    g.line((7, 5), (17, 5))
    g.curve((7, 5), (9, 10), (4, 13), (6.5, 19)); g.curve((17, 5), (19, 10), (14, 13), (16.5, 19))
    g.curve((6.5, 19), (10, 16), (13, 22), (16.5, 19))


def popcounter(g):
    g.box(5, 6, 12, 12.5); g.line((4.5, 16), (8.5, 14), (13, 16)); g.line((8.5, 14.5), (8.5, 20))
    g.line((15, 8), (20, 8)); g.line((17.5, 5.5), (17.5, 10.5)); g.line((15.5, 15), (20, 15))

def freelook(g):
    g.curve((4, 12), (8, 6), (16, 6), (20, 12)); g.curve((20, 12), (16, 18), (8, 18), (4, 12)); g.circle(12, 12, 2.5)


def replay(g):
    g.arc(12, 12, 8, -60, 220); g.line((3.5, 4.5), (5.5, 7.5), (9, 6.5))
    g.loop((10, 8.5), (16, 12), (10, 15.5))


ICONS = [anchoroptimizer, armorhud, chattimestamps, chattools, cpshud, crashpatch, crystaloptimizer, debughud,
         disabledoubletapsprint, flyboost, fpshud, fullbright, groundfireheight, keystrokes, lowfire, motionblur,
         nametagutils, noexplosioneffects, oganimations, performanceoptimizer, pinghud, potioneffects, saturation,
         totemcounter, vanillahud, zoom,
         lowshield, itemsize, totempop, hitcolor, clearweather, cooldownhud, popcounter, freelook,
         crosshair, blockhighlight, hitbox, damagetint, tnttimer, nowplaying, durabilitywarning, wavycape, replay]

if __name__ == "__main__":
    for icon in ICONS:
        glyph = Glyph()
        icon(glyph)
        glyph.save(icon.__name__)
    print(f"{len(ICONS)} icons written to {OUT}")
