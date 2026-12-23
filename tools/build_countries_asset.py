#!/usr/bin/env python3
"""Build Wheel's compact offline country polygons asset from Natural Earth GeoJSON.

Input: ne_10m_admin_0_countries.geojson from
https://github.com/nvkelso/natural-earth-vector/tree/master/geojson
Usage: python3 tools/build_countries_asset.py ne_10m_admin_0_countries.geojson app/src/main/assets/countries.json
"""
import json
import sys


def ring_to_flat(ring, decimals=3):
    flat = []
    for point in ring:
        flat.append(round(point[0], decimals))
        flat.append(round(point[1], decimals))
    return flat


def main():
    source, target = sys.argv[1], sys.argv[2]
    data = json.load(open(source, encoding="utf-8"))
    countries = []
    for feature in data["features"]:
        props = feature.get("properties", {})
        code = props.get("ISO_A2_EH")
        if not code or code == "-99":
            code = props.get("ISO_A2")
        if not code or code == "-99":
            code = props.get("ADM0_A3")
        geometry = feature.get("geometry")
        if not code or not geometry:
            continue
        geometry_type = geometry["type"]
        coordinates = geometry["coordinates"]
        if geometry_type == "Polygon":
            polygons = [coordinates]
        elif geometry_type == "MultiPolygon":
            polygons = coordinates
        else:
            continue
        compact_polygons = []
        for polygon in polygons:
            rings = [ring_to_flat(ring) for ring in polygon]
            compact_polygons.append(rings)
        countries.append({"code": code, "polygons": compact_polygons})
    with open(target, "w", encoding="utf-8") as output:
        json.dump({"countries": countries}, output, separators=(",", ":"))
    print(f"Wrote {target}: {len(countries)} countries")


if __name__ == "__main__":
    main()
