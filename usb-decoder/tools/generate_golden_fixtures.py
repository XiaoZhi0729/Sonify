"""Regenerate deterministic decoder fixtures; requires ffmpeg and ffprobe on PATH."""
import json
import pathlib
import random
import shutil
import struct
import subprocess
import tempfile

ASSETS = pathlib.Path(__file__).resolve().parents[1] / "src/androidTest/assets"


def command(*args):
    return subprocess.check_output(args, stderr=subprocess.PIPE)


def main():
    ASSETS.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="sonify-usb-golden-") as temp:
        temp = pathlib.Path(temp)
        for bits in (16, 24):
            width = bits // 8
            rng = random.Random(20261216 + bits)
            limit = 1 << (bits - 1)
            # One full ALAC frame plus a partial tail, signed edges and LSB flips.
            edges = [-limit, -limit + 1, -2, -1, 0, 1, 2, limit - 2, limit - 1]
            samples = edges + [rng.randrange(-limit, limit) for _ in range((4096 + 37) * 2 - len(edges))]
            pcm = b"".join(value.to_bytes(width, "little", signed=True) for value in samples)
            raw = temp / f"golden{bits}.raw"
            raw.write_bytes(pcm)
            (ASSETS / raw.name).write_bytes(pcm)
            for codec, suffix in (("flac", "flac"), ("alac", "m4a")):
                out = temp / f"golden{bits}.{suffix}"
                sample_fmt = ("s16" if bits == 16 else "s32") + ("p" if codec == "alac" else "")
                command("ffmpeg", "-y", "-f", f"s{bits}le", "-ac", "2", "-ar", "48000",
                        "-i", str(raw), "-acodec", codec, "-sample_fmt", sample_fmt,
                        "-bits_per_raw_sample", str(bits), str(out))
                round_trip = command("ffmpeg", "-i", str(out), "-f", f"s{bits}le", "-")
                assert round_trip == pcm, f"{codec}{bits} fixture did not round trip"
                if codec == "flac":
                    shutil.copyfile(out, ASSETS / out.name)
                else:
                    content = out.read_bytes()
                    cookies = []
                    offset = 0
                    while True:
                        offset = content.find(b"alac", offset)
                        if offset == -1:
                            break
                        if offset >= 4 and int.from_bytes(content[offset - 4:offset], "big") == 36:
                            cookies.append(content[offset + 8:offset + 32])
                        offset += 4
                    assert len(cookies) == 1
                    assert cookies[0][5] == bits
                    (ASSETS / f"alac{bits}.cookie").write_bytes(cookies[0])
                    packets = json.loads(command("ffprobe", "-show_packets", "-print_format", "json", str(out)))
                    audio = [p for p in packets["packets"] if p["codec_type"] == "audio"]
                    packed = struct.pack(">I", len(audio))
                    for packet in audio:
                        pos, size = int(packet["pos"]), int(packet["size"])
                        packed += struct.pack(">I", size) + content[pos:pos + size]
                    (ASSETS / f"alac{bits}.packets").write_bytes(packed)
            print(f"Verified PCM{bits} round trip: {len(pcm)} bytes / {len(samples) // 2} frames")


if __name__ == "__main__":
    main()
