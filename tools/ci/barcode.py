#!/usr/bin/env python3
"""Draws a barcode as a picture for the emulator's camera.   barcode.py 2000000000008 out.png"""
import struct, sys, zlib

LEFT = "0001101 0011001 0010011 0111101 0100011 0110001 0101111 0111011 0110111 0001011".split()
FIRST = "LLLLLL LLGLGG LLGGLG LLGGGL LGLLGG LGGLLG LGGGLL LGLGLG LGLGGL LGGLGL".split()


def bars(code):
    flip = lambda bits: bits.translate(str.maketrans("01", "10"))
    left = [LEFT[int(d)] if kind == "L" else flip(LEFT[int(d)])[::-1] for d, kind in zip(code[1:7], FIRST[int(code[0])])]
    return "101" + "".join(left) + "01010" + "".join(flip(LEFT[int(d)]) for d in code[7:]) + "101"


def picture(code, side=1024, dot=7):
    row = bytearray(b"\xff" * side * 3)
    start = (side - 95 * dot) // 2
    for i, bit in enumerate(bars(code)):
        if bit == "1":
            row[(start + i * dot) * 3:(start + i * dot + dot) * 3] = b"\x10" * dot * 3
    blank = b"\0" + b"\xff" * side * 3
    tall = side // 2
    raw = blank * (side // 4) + (b"\0" + bytes(row)) * tall + blank * (side - side // 4 - tall)
    part = lambda name, data: struct.pack(">I", len(data)) + name + data + struct.pack(">I", zlib.crc32(name + data))
    return b"\x89PNG\r\n\x1a\n" + part(b"IHDR", struct.pack(">IIBBBBB", side, side, 8, 2, 0, 0, 0)) + part(b"IDAT", zlib.compress(raw, 9)) + part(b"IEND", b"")


if __name__ == "__main__":
    with open(sys.argv[2], "wb") as out:
        out.write(picture(sys.argv[1]))
