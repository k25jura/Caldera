"""Builds the app's two bundled fonts from the Google Fonts sources.

usage: subset_fonts.py <GoogleSansFlex.ttf> <GoogleSans.ttf> <output font dir>

Needs fonttools. Pins every variable axis except weight and keeps only the characters the app can
show, which takes the fonts from 3.9 MB and 5 MB to under 1 MB each.
"""
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

LATIN = [*range(0x20, 0x250), *range(0x2000, 0x2070), 0x20AC]
CYRILLIC = [*LATIN, *range(0x400, 0x530)]


def build(source, unicodes, output):
    font = TTFont(source)

    # Subset first: the instancer prunes glyphs with no variations from gvar, which the subsetter
    # then fails on.
    options = subset.Options(layout_features=["*"], notdef_outline=True, name_IDs=["*"])
    subsetter = subset.Subsetter(options)
    subsetter.populate(unicodes=unicodes)
    subsetter.subset(font)

    axes = {axis.axisTag: None for axis in font["fvar"].axes}
    axes["wght"] = (400, 800)
    instancer.instantiateVariableFont(font, axes, inplace=True)
    font.save(output)


if __name__ == "__main__":
    flex, sans, out = sys.argv[1:4]
    build(flex, LATIN, f"{out}/app_sans_latin.ttf")
    build(sans, CYRILLIC, f"{out}/app_sans_cyrillic.ttf")
