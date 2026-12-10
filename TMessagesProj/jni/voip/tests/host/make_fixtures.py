#!/usr/bin/env python3
"""Builds synthetic decoder fixtures with ffmpeg.

Usage: python3 make_fixtures.py <out-dir>

listener.ogg        a listener-audio part: 3 Opus channels (440 Hz, 1 kHz, 300 Hz),
                    TG_META maps ssrc 100 -> 0 and 200 -> 1 at frame 0, 400 -> 2 at frame 0,
                    300 -> 0 at frame 50; ACTIVE_MASK 5 with ENDPOINTS "endA endB"
listener.ref.s16    the same part decoded by ffmpeg through libopus, 3-channel interleaved s16le
listener_nomap.ogg  the same audio without TG_META
listener_9ch.ogg    9 channels with a channel map (more than a part may have)
video_red.part      a video part: header (endpoint endA, rotation 90) + 1 s H.264 mp4,
                    320x180 at 25 fps, solid red
video_blue.part     the same, solid blue
"""

import base64
import os
import shutil
import struct
import subprocess
import sys
import tempfile


def run(*args):
    subprocess.run(args, check=True, stdout=subprocess.DEVNULL)


def tl_string(value: bytes) -> bytes:
    if len(value) >= 254:
        head = bytes([254]) + struct.pack('<I', len(value))[:3]
        padding = (4 - len(value) % 4) % 4
    else:
        head = bytes([len(value)])
        padding = (4 - (len(value) + 1) % 4) % 4
    return head + value + b'\0' * padding


def part_header(container: str, endpoint: str, rotation: int) -> bytes:
    return (struct.pack('<I', 0xa12e810d) + tl_string(container.encode()) + struct.pack('<i', 0)
            + struct.pack('<i', 1) + struct.pack('<i', 0) + tl_string(endpoint.encode())
            + struct.pack('<i', rotation) + struct.pack('<i', 0))


def tg_meta(channels: int, updates) -> str:
    data = struct.pack('<II', channels, len(updates))
    for frame, channel, ssrc in updates:
        data += struct.pack('<iiI', frame, channel, ssrc)
    return base64.b64encode(data).decode()


def encode_part(out_path: str, inputs, metadata):
    args = ['ffmpeg', '-hide_banner', '-loglevel', 'error', '-y']
    for source in inputs:
        args += source
    count = len(inputs)
    labels = ''.join(f'[{i}:a]' for i in range(count))
    args += ['-filter_complex', f'{labels}amerge=inputs={count}[a]', '-map', '[a]',
             '-c:a', 'libopus', '-mapping_family', '255', '-b:a', f'{48 * count}k', '-frame_duration', '20']
    for key, value in metadata.items():
        args += ['-metadata:s:a:0', f'{key}={value}']
    args += ['-f', 'ogg', out_path]
    run(*args)


def main():
    out = os.path.abspath(sys.argv[1])
    os.makedirs(out, exist_ok=True)
    tmp = tempfile.mkdtemp()
    try:
        tone440 = ['-f', 'lavfi', '-i', 'sine=frequency=440:sample_rate=48000:duration=1']
        tone1k = ['-f', 'lavfi', '-i', 'sine=frequency=1000:sample_rate=48000:duration=1']
        tone300 = ['-f', 'lavfi', '-i', 'sine=frequency=300:sample_rate=48000:duration=1']
        meta = tg_meta(3, [(0, 0, 100), (0, 1, 200), (0, 2, 400), (50, 0, 300)])
        listener = os.path.join(out, 'listener.ogg')
        encode_part(listener, [tone440, tone1k, tone300], {'TG_META': meta, 'ACTIVE_MASK': '5', 'ENDPOINTS': 'endA endB'})
        # decoded through libopus, as the app's FFmpeg does (it has no native Opus decoder): its wrapper
        # reorders more than 2 channels from Vorbis order, whatever the mapping family says
        run('ffmpeg', '-hide_banner', '-loglevel', 'error', '-y', '-c:a', 'libopus', '-i', listener, '-f', 's16le', '-acodec', 'pcm_s16le', os.path.join(out, 'listener.ref.s16'))
        encode_part(os.path.join(out, 'listener_nomap.ogg'), [tone440, tone1k, tone300], {})
        nine = [tone1k] * 9
        encode_part(os.path.join(out, 'listener_9ch.ogg'), nine, {'TG_META': tg_meta(9, [(0, 0, 100)])})

        for name, color in (('video_red', 'red'), ('video_blue', 'blue')):
            mp4 = os.path.join(tmp, name + '.mp4')
            run('ffmpeg', '-hide_banner', '-loglevel', 'error', '-y', '-f', 'lavfi', '-i', f'color=c={color}:size=320x180:rate=25:duration=1',
                '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-g', '25', '-bf', '0', '-movflags', '+faststart', mp4)
            with open(mp4, 'rb') as f:
                body = f.read()
            with open(os.path.join(out, name + '.part'), 'wb') as f:
                f.write(part_header('mp4', 'endA', 90) + body)
    finally:
        shutil.rmtree(tmp)


if __name__ == '__main__':
    main()
