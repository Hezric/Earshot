"""Render the default Android adaptive icon with a rounded 72 dp launcher mask."""

from pathlib import Path
from xml.etree import ElementTree as ET


def launcher_svg(root):
    def attr(node, key):
        return node.attrib["{http://schemas.android.com/apk/res/android}" + key]

    def paint(value):
        return value[3:], int(value[1:3], 16) / 255

    svg = ET.Element("svg", xmlns="http://www.w3.org/2000/svg", viewBox="18 18 72 72")
    defs = ET.SubElement(svg, "defs")
    clip = ET.SubElement(defs, "clipPath", id="mask")
    ET.SubElement(clip, "rect", x="18", y="18", width="72", height="72", rx="16")
    art = ET.SubElement(svg, "g", {"clip-path": "url(#mask)"})
    icon = ET.parse(root / "res/mipmap-anydpi-v26/ic_launcher.xml")
    for layer in ("background", "foreground"):
        resource = attr(icon.find(layer), "drawable").removeprefix("@")
        vector = ET.parse(root / f"res/{resource}.xml")
        for node in vector.getroot():
            if node.tag == "group":
                x, y = attr(node, "pivotX"), attr(node, "pivotY")
                transform = (f'translate(0 {attr(node, "translateY")}) translate({x} {y}) '
                             f'scale({attr(node, "scaleX")} {attr(node, "scaleY")}) translate(-{x} -{y})')
                color, opacity = paint(attr(node[0], "fillColor"))
                ET.SubElement(art, "path", d=attr(node[0], "pathData"), transform=transform,
                              fill="#" + color, opacity=f"{opacity:.6g}")
                continue
            gradient = node.find(".//gradient")
            kind = attr(gradient, "type")
            coords = (dict(x1="startX", y1="startY", x2="endX", y2="endY") if kind == "linear"
                      else dict(cx="centerX", cy="centerY", r="gradientRadius"))
            name = f"g{len(defs)}"
            fill = ET.SubElement(defs, kind + "Gradient", id=name, gradientUnits="userSpaceOnUse",
                                 **{key: attr(gradient, value) for key, value in coords.items()})
            for stop in gradient:
                color, opacity = paint(attr(stop, "color"))
                ET.SubElement(fill, "stop", {"offset": attr(stop, "offset"),
                              "stop-color": "#" + color, "stop-opacity": f"{opacity:.6g}"})
            ET.SubElement(art, "path", d=attr(node, "pathData"), fill=f"url(#{name})")
    ET.indent(svg)
    return ET.tostring(svg, "unicode") + "\n"


if __name__ == "__main__":
    root = Path(__file__).resolve().parents[1]
    (root / "docs/images/icon.svg").write_text(launcher_svg(root), "utf8", newline="\n")
