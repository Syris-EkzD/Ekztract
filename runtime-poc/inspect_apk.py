"""Print bounded APK/nested ZIP component and ARM64 ELF alignment evidence."""
import hashlib
import io
import struct
import sys
import zipfile

elfs = 0
bad = []

def inspect(data, path, depth=0):
    global elfs
    if data.startswith(b"\x7fELF"):
        elfs += 1
        if len(data) < 64 or data[4:6] != b"\x02\x01":
            bad.append(path + ": unexpected ELF class/encoding")
            return
        machine = struct.unpack_from("<H", data, 18)[0]
        off = struct.unpack_from("<Q", data, 32)[0]
        size, count = struct.unpack_from("<HH", data, 54)
        if machine != 183 or size < 56 or count > 1024 or off + size * count > len(data):
            bad.append(path + ": invalid/non-ARM64 ELF")
            return
        loads = []
        for i in range(count):
            typ, flags, p_off, vaddr, paddr, filesz, memsz, align = struct.unpack_from("<IIQQQQQQ", data, off + i * size)
            if typ == 1:
                loads.append(align)
                if align < 16384 or (p_off - vaddr) % 16384:
                    bad.append(path + ": PT_LOAD incompatible with 16 KiB")
        print(path, "PT_LOAD", loads, "sha256", hashlib.sha256(data).hexdigest())
        if not loads:
            bad.append(path + ": no PT_LOAD")
    elif depth < 4 and data.startswith(b"PK") and zipfile.is_zipfile(io.BytesIO(data)):
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            for entry in z.infolist():
                if entry.is_dir():
                    continue
                if entry.file_size > 128 * 1024 * 1024:
                    raise ValueError("oversized entry: " + entry.filename)
                name = path + "!/" + entry.filename
                child = z.read(entry)
                if "dist-info/METADATA" in name:
                    for line in child.decode("utf-8", "replace").splitlines():
                        if line.startswith(("Name: ", "Version: ", "License-Expression: ")):
                            print(name, line)
                if "license" in entry.filename.lower() or "notice" in entry.filename.lower():
                    print("notice candidate:", name)
                inspect(child, name, depth + 1)

with open(sys.argv[1], "rb") as f:
    inspect(f.read(), sys.argv[1])
print("ELFs inspected:", elfs)
if not elfs or bad:
    raise SystemExit("Alignment evidence failed: " + repr(bad))
