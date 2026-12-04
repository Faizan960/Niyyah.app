import { createHash } from "node:crypto";
import { readFileSync, writeFileSync } from "node:fs";
import { gzipSync } from "node:zlib";

const [rasterPath, citiesPath, assetsPath] = process.argv.slice(2);
const source = readFileSync(rasterPath);
const sha = createHash("sha256").update(source).digest("hex");
if (sha !== "4f25382fa740a466f75444fc07a76dfce3150fa8a5d3455ba7e8e341d6e2a8b9") {
  throw new Error("Unexpected BikepackPro raster checksum");
}
const step = 10;
const center = Math.floor(step / 2);
const width = source.readUInt32BE(8) / step;
const height = source.readUInt32BE(12) / step;
const zoneCount = source.readUInt16BE(16);
const paletteOffset = source.readUInt32BE(20);
const rowIndexOffset = source.readUInt32BE(24);
const runsOffset = source.readUInt32BE(28);
const palette = source.subarray(paletteOffset, rowIndexOffset);
const header = Buffer.alloc(8);
header.write("NTZ1");
header.writeUInt16BE(width, 4);
header.writeUInt16BE(height, 6);
const count = Buffer.alloc(2);
count.writeUInt16BE(zoneCount);
const rowOffsets = Buffer.alloc(height * 4);
const runs = [];
for (let row = 0; row < height; row++) {
  rowOffsets.writeUInt32BE(runs.length * 4, row * 4);
  let cursor = runsOffset + source.readUInt32BE(rowIndexOffset + (row * step + center) * 4);
  let sourceEnd = 0;
  let sampledEnd = 0;
  let previousZone = -1;
  while (sampledEnd < width) {
    let byte;
    let shift = 0;
    let length = 0;
    do {
      byte = source[cursor++];
      length |= (byte & 127) << shift;
      shift += 7;
    } while (byte & 128);
    const zone = source.readUInt16BE(cursor);
    cursor += 2;
    sourceEnd += length;
    const end = Math.ceil((sourceEnd - center) / step);
    if (end <= sampledEnd) continue;
    if (zone === previousZone) {
      runs[runs.length - 1].writeUInt16BE(end);
    } else {
      const run = Buffer.alloc(4);
      run.writeUInt16BE(end);
      run.writeUInt16BE(zone, 2);
      runs.push(run);
    }
    sampledEnd = end;
    previousZone = zone;
  }
}
writeFileSync(assetsPath + "/prayer_timezone.bin", gzipSync(Buffer.concat([header, count, palette, rowOffsets, ...runs]), { level: 9 }));

const cities = readFileSync(citiesPath, "utf8").trim().split(/\r?\n/)
  .map((row) => row.split("\t"))
  .sort((a, b) => Number(b[14]) - Number(a[14]))
  .map((fields) => [fields[1], fields[2], fields[4], fields[5], fields[8], fields[10], fields[17]].join("\t"))
  .join("\n");
writeFileSync(assetsPath + "/prayer_cities.bin", gzipSync(cities, { level: 9 }));
