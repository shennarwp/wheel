#!/usr/bin/env python3
"""Build Wheel's compact offline OSM maxspeed index from a Geofabrik .osm.pbf extract.

Requires pyosmium (`pip install osmium`).
Usage: python3 tools/build_maxspeed_index.py germany-latest.osm.pbf app/src/main/assets/wheel_maxspeed_de.idx.gz
"""
import argparse
import array
import gzip
import re
import struct
import sys

import osmium

MAGIC = 0x57535044  # "WSPD"
VERSION = 2
UNITS_PER_DEGREE = 100_000  # 1e-5 degrees (<1.2 m)
CELL_SIZE_UNITS = 1_000  # 0.01 degrees (~1.1 km lat cells)

DRIVABLE_HIGHWAYS = {
    "motorway",
    "trunk",
    "primary",
    "secondary",
    "tertiary",
    "unclassified",
    "residential",
    "living_street",
    "service",
    "road",
    "motorway_link",
    "trunk_link",
    "primary_link",
    "secondary_link",
    "tertiary_link",
}

ZONE_SPEEDS = {
    "de:urban": 50,
    "de:rural": 100,
    "de:motorway": 130,
    "de:living_street": 7,
    "de:zone30": 30,
    "de:zone:30": 30,
    "walk": 7,
}

SPEED_RE = re.compile(r"^(\d+(?:\.\d+)?)\s*(km/h|kmh|mph)?")
ZONE_RE = re.compile(r"^de:zone[:_]?(\d+)$")


def parse_maxspeed(value):
    if not value:
        return None
    text = value.strip().lower()
    if text in ZONE_SPEEDS:
        return ZONE_SPEEDS[text]
    match = ZONE_RE.match(text)
    if match:
        speed = int(match.group(1))
        return speed if 1 <= speed <= 255 else None
    first = text.split(";")[0].strip()
    if first in ("none", "signals", "variable", "unknown", "unposted"):
        return None
    match = SPEED_RE.match(first)
    if not match:
        return None
    number = float(match.group(1))
    unit = match.group(2) or "km/h"
    if unit == "mph":
        number *= 1.609344
    speed = round(number)
    if 1 <= speed <= 255:
        return speed
    return None


def write_varint(buffer, value):
    while value >= 0x80:
        buffer.append((value & 0x7F) | 0x80)
        value >>= 7
    buffer.append(value)


def write_svarint(buffer, value):
    zigzag = (value << 1) ^ (value >> 63)
    write_varint(buffer, zigzag)


def write_i32_big_endian(out, values):
    chunk = array.array("i", values)
    chunk.byteswap()
    out.write(chunk.tobytes())


class Collector(osmium.SimpleHandler):
    def __init__(self):
        super().__init__()
        self.lat1 = array.array("i")
        self.lng1 = array.array("i")
        self.lat2 = array.array("i")
        self.lng2 = array.array("i")
        self.speeds = array.array("H")
        self.min_lat = None
        self.max_lat = None
        self.min_lng = None
        self.max_lng = None
        self.ways_kept = 0

    def way(self, way):
        tags = way.tags
        highway = tags.get("highway")
        if highway not in DRIVABLE_HIGHWAYS:
            return
        speed = parse_maxspeed(tags.get("maxspeed"))
        if speed is None:
            return
        coords = []
        for node in way.nodes:
            try:
                location = node.location
            except Exception:
                return
            if not location.valid():
                return
            lat = round(location.lat * UNITS_PER_DEGREE)
            lng = round(location.lon * UNITS_PER_DEGREE)
            if coords and coords[-1] == (lat, lng):
                continue
            coords.append((lat, lng))
        if len(coords) < 2:
            return
        self.ways_kept += 1
        for (a_lat, a_lng), (b_lat, b_lng) in zip(coords, coords[1:]):
            self.lat1.append(a_lat)
            self.lng1.append(a_lng)
            self.lat2.append(b_lat)
            self.lng2.append(b_lng)
            self.speeds.append(speed)
            if self.min_lat is None or a_lat < self.min_lat:
                self.min_lat = a_lat
            if self.max_lat is None or a_lat > self.max_lat:
                self.max_lat = a_lat
            if self.min_lng is None or a_lng < self.min_lng:
                self.min_lng = a_lng
            if self.max_lng is None or a_lng > self.max_lng:
                self.max_lng = a_lng
            if b_lat < self.min_lat:
                self.min_lat = b_lat
            if b_lat > self.max_lat:
                self.max_lat = b_lat
            if b_lng < self.min_lng:
                self.min_lng = b_lng
            if b_lng > self.max_lng:
                self.max_lng = b_lng


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("input", help="Geofabrik .osm.pbf file")
    parser.add_argument("output", help="Output .idx or .idx.gz path")
    parser.add_argument("--no-gzip", action="store_true")
    args = parser.parse_args()

    collector = Collector()
    print(f"Reading {args.input} ...", file=sys.stderr)
    collector.apply_file(args.input, locations=True, idx="sparse_file_array")
    segment_count = len(collector.speeds)
    print(f"Kept {collector.ways_kept} ways, {segment_count} road segments", file=sys.stderr)
    if segment_count == 0:
        raise SystemExit("No road segments found")

    min_lat, max_lat = collector.min_lat, collector.max_lat
    min_lng, max_lng = collector.min_lng, collector.max_lng
    grid_width = (max_lng - min_lng) // CELL_SIZE_UNITS + 1
    grid_height = (max_lat - min_lat) // CELL_SIZE_UNITS + 1

    cells = {}
    for index in range(segment_count):
        a_lat = collector.lat1[index]
        a_lng = collector.lng1[index]
        b_lat = collector.lat2[index]
        b_lng = collector.lng2[index]
        row_min = (min(a_lat, b_lat) - min_lat) // CELL_SIZE_UNITS
        row_max = (max(a_lat, b_lat) - min_lat) // CELL_SIZE_UNITS
        col_min = (min(a_lng, b_lng) - min_lng) // CELL_SIZE_UNITS
        col_max = (max(a_lng, b_lng) - min_lng) // CELL_SIZE_UNITS
        for row in range(row_min, row_max + 1):
            base = row * grid_width
            for col in range(col_min, col_max + 1):
                cell_id = base + col
                cell = cells.get(cell_id)
                if cell is None:
                    cell = array.array("i")
                    cells[cell_id] = cell
                cell.append(index)
    print(f"Built {len(cells)} grid cells", file=sys.stderr)

    payload = bytearray()
    cell_ids = array.array("i")
    cell_offsets = array.array("i")
    cell_lengths = array.array("i")
    for cell_id in sorted(cells):
        members = cells[cell_id]
        cell_ids.append(cell_id)
        start = len(payload)
        cell_offsets.append(start)
        write_varint(payload, len(members))
        previous_lat = 0
        previous_lng = 0
        for index in members:
            lat1 = collector.lat1[index]
            lng1 = collector.lng1[index]
            lat2 = collector.lat2[index]
            lng2 = collector.lng2[index]
            write_svarint(payload, lat1 - previous_lat)
            write_svarint(payload, lng1 - previous_lng)
            write_svarint(payload, lat2 - lat1)
            write_svarint(payload, lng2 - lng1)
            payload.append(collector.speeds[index])
            previous_lat = lat2
            previous_lng = lng2
        cell_lengths.append(len(payload) - start)
    del cells
    print(f"Encoded payload {len(payload) / 1048576:.1f} MiB", file=sys.stderr)

    output_path = args.output
    if args.no_gzip or not output_path.endswith(".gz"):
        out = open(output_path, "wb")
        gzip_file = None
    else:
        gzip_file = gzip.open(output_path, "wb", compresslevel=6)
        out = gzip_file

    try:
        out.write(struct.pack(">II", MAGIC, VERSION))
        out.write(
            struct.pack(
                ">" + "i" * 9,
                CELL_SIZE_UNITS,
                min_lat,
                max_lat,
                min_lng,
                max_lng,
                grid_width,
                grid_height,
                len(cell_ids),
                len(payload),
            ),
        )
        write_i32_big_endian(out, cell_ids)
        write_i32_big_endian(out, cell_offsets)
        write_i32_big_endian(out, cell_lengths)
        out.write(payload)
    finally:
        out.close()
        if gzip_file is not None:
            gzip_file.close()

    print(f"Wrote {output_path}: {len(cell_ids)} cells", file=sys.stderr)


if __name__ == "__main__":
    main()
