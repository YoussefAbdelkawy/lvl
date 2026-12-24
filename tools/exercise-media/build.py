#!/usr/bin/env python3
"""Copy the exercise clips lvl uses into the app, from two open-source animation libraries.

Usage: python3 -I tools/exercise-media/build.py <free-exercise-3d checkout> <zfour-motion checkout>

Built from webmatehq/free-exercise-3d f402f99 (CC0) and pedrohrod/zfour-motion (MIT), see NOTICE.md.
clips.txt says which clip each exercise shows. Needs ffmpeg.
"""
import json, os, shutil, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
DEST = os.path.join(ROOT, 'core/designsystem/src/main/assets/exercise_media')
F3D, ZF = sys.argv[1], sys.argv[2]


def ffmpeg(*args):
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', *args], check=True)


def main():
    catalogue = {e['id'] for e in json.load(open(os.path.join(ROOT, 'core/data/src/main/assets/exercises.json')))}
    names = {('f3d', e['id']): e['name_en'] for e in json.load(open(os.path.join(F3D, 'catalog.json')))}
    names |= {('zf', e['id']): e['name']['en'] for e in json.load(open(os.path.join(ZF, 'exercises.json')))}

    shutil.rmtree(DEST, ignore_errors=True)
    os.makedirs(DEST)
    index, done = [], set()
    for line in open(os.path.join(HERE, 'clips.txt')):
        if not line.strip() or line.startswith('#'): continue
        exercise, source, clip, *stand_in = line.split()
        assert exercise in catalogue, f'{exercise} is not in the catalogue'
        assert exercise not in {i.split('|')[0] for i in index}, f'{exercise} is listed twice'
        out = os.path.join(DEST, clip)
        if clip not in done:
            done.add(clip)
            if source == 'f3d':
                shutil.copyfile(f'{F3D}/out/{clip}-540.mp4', out + '.mp4')
                ffmpeg('-i', f'{F3D}/out/{clip}.webp', '-vf', 'scale=540:540:flags=lanczos', '-quality', '80', out + '.webp')
            else:
                ffmpeg('-i', f'{ZF}/videos/{clip}.mp4', '-an', '-vf', 'scale=540:540:flags=lanczos', '-c:v', 'libx264',
                       '-preset', 'slow', '-crf', '25', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', out + '.mp4')
                ffmpeg('-i', f'{ZF}/posters/{clip}.jpg', '-vf', 'scale=540:540:flags=lanczos', '-quality', '80', out + '.webp')
        # exercise id | clip | name of the movement shown, only when it's a close stand-in
        index.append(f"{exercise}|{clip}|{names[(source, clip)] if stand_in else ''}")
    open(os.path.join(DEST, 'index.txt'), 'w').write('\n'.join(index) + '\n')
    size = sum(os.path.getsize(os.path.join(DEST, f)) for f in os.listdir(DEST))
    print(f'{len(index)} of {len(catalogue)} exercises, {len(done)} clips, {size / 1e6:.1f} MB')


main()
