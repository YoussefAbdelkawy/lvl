#!/usr/bin/env python3
"""Build feature/hunter/src/main/assets/bodymap.json from openGym's MuscleMap conversion.

Usage: python3 -I scripts/gen_bodymap.py <path-to-openGym-checkout>

The outlines are MuscleMap by Melih Colpan (MIT), converted to JSON by openGym; see NOTICE.md.
Only the male front and back views are kept for Phase 1.
"""
import json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
src = open(os.path.join(sys.argv[1], 'frontend/src/lib/body-paths.js')).read()
data = json.loads(re.sub(r';\s*$', '', src[src.index('export default ') + len('export default '):].strip()))
out = {view: {'viewBox': data['male'][view]['vb'], 'parts': data['male'][view]['p']} for view in ('front', 'back')}
dest = os.path.join(ROOT, 'feature/hunter/src/main/assets/bodymap.json')
os.makedirs(os.path.dirname(dest), exist_ok=True)
json.dump(out, open(dest, 'w'), separators=(',', ':'))
print('wrote', dest, os.path.getsize(dest), 'bytes')
