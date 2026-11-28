#!/usr/bin/env python3
"""Build core/data/src/main/assets/exercises.json from openGym's catalogue.

Usage: python3 -I scripts/gen_exercises.py <path-to-openGym-checkout>

Exercise text comes from openGym (AGPL-3.0; ExerciseDB entries MIT), see NOTICE.md.
Media (images, animations) is never copied: it is licensed separately.
The muscle-name mapping is ported from openGym's frontend/src/lib/muscles.js (ALIAS).
"""
import glob, json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OG = sys.argv[1]

# openGym muscle spelling -> lvl Muscle enum (MuscleMap's drawable parts). None = not drawable.
ALIAS = {
    'abs': 'ABS', 'pectorals': 'CHEST', 'biceps': 'BICEPS', 'glutes': 'GLUTES', 'delts': 'DELTOIDS',
    'front delts': 'DELTOIDS', 'side delts': 'DELTOIDS', 'rear delts': 'DELTOIDS',
    'triceps': 'TRICEPS', 'upper back': 'UPPER_BACK', 'lats': 'UPPER_BACK', 'calves': 'CALVES',
    'quads': 'QUADS', 'forearms': 'FOREARMS', 'hamstrings': 'HAMSTRINGS', 'spine': 'LOWER_BACK',
    'traps': 'TRAPS', 'adductors': 'ADDUCTORS', 'serratus anterior': 'SERRATUS',
    'abductors': 'GLUTES', 'levator scapulae': 'TRAPS', 'cardiovascular system': None,
    'shoulders': 'DELTOIDS', 'deltoids': 'DELTOIDS', 'rear deltoids': 'DELTOIDS',
    'rotator cuff': 'DELTOIDS', 'quadriceps': 'QUADS', 'core': 'ABS', 'abdominals': 'ABS',
    'lower abs': 'ABS', 'chest': 'CHEST', 'upper chest': 'CHEST', 'hip flexors': 'HIP_FLEXORS',
    'obliques': 'OBLIQUES', 'lower back': 'LOWER_BACK', 'rhomboids': 'UPPER_BACK',
    'trapezius': 'TRAPS', 'back': 'UPPER_BACK', 'latissimus dorsi': 'UPPER_BACK',
    'brachialis': 'BICEPS', 'soleus': 'CALVES', 'shins': 'TIBIALIS', 'wrists': 'FOREARMS',
    'wrist flexors': 'FOREARMS', 'wrist extensors': 'FOREARMS', 'grip muscles': 'FOREARMS',
    'groin': 'ADDUCTORS', 'inner thighs': 'ADDUCTORS',
    'ankles': None, 'feet': None, 'hands': None, 'ankle stabilizers': None, 'sternocleidomastoid': None,
}

EQUIPMENT = {
    'barbell': 'BARBELL', 'olympic barbell': 'BARBELL', 'ez barbell': 'EZ_BAR', 'trap bar': 'TRAP_BAR',
    'dumbbell': 'DUMBBELL', 'cable': 'CABLE', 'kettlebell': 'KETTLEBELL', 'smith machine': 'SMITH',
    'leverage machine': 'MACHINE', 'sled machine': 'MACHINE', 'assisted': 'MACHINE',
    'body weight': 'BODYWEIGHT', 'weighted': 'BODYWEIGHT', 'band': 'BAND', 'resistance band': 'BAND',
}

LOADED = {'BARBELL', 'EZ_BAR', 'TRAP_BAR', 'DUMBBELL', 'CABLE', 'KETTLEBELL', 'SMITH', 'MACHINE'}
CORE_MUSCLES = {'ABS', 'OBLIQUES', 'HIP_FLEXORS'}

def feeds(e, primary):
    """Which stat family the exercise feeds (spec section 7)."""
    cat = e.get('category')
    if cat in ('olympic', 'plyometrics') or any(w in e['name'] for w in ('sprint', 'sled')): return 'AGILITY'
    if cat == 'cardio': return 'STAMINA'
    if cat in ('stretching', 'mobility', 'yoga', 'pilates', 'rehab'): return 'SENSE'
    if primary and set(primary) <= CORE_MUSCLES: return 'SENSE'
    return 'STRENGTH'

def tracking(e, equipment, stat):
    if e.get('hold') or e.get('category') in ('stretching', 'mobility', 'yoga', 'isometric'): return 'TIME'
    if e.get('track') == 'distance': return 'DISTANCE'
    if stat == 'STAMINA': return 'REPS'
    loaded = equipment in LOADED or e.get('equipment') in ('weighted', 'medicine ball', 'weight plate', 'sandbag', 'landmine')
    return 'WEIGHT_REPS' if loaded else 'REPS'

RENAME = {'wheel rollerout': 'ab wheel rollout', 'standing wheel rollerout': 'standing ab wheel rollout',
          'cable kneeling woodchop v. 3': 'cable woodchop', 'sit-up v. 2': 'sit-up', 'crunch floor': 'crunch'}

def title(name):
    name = re.sub(r' v\. \d+$', '', RENAME.get(name, name))
    return ' '.join(w[:1].upper() + w[1:] for w in name.split(' '))

# lvl's own entries: cardio done by time and distance, fed by Health Connect too.
CUSTOM = {
    'running': ('Running', ['QUADS', 'HAMSTRINGS', 'CALVES'], ['GLUTES']),
    'walking': ('Walking', ['QUADS', 'CALVES'], ['GLUTES']),
    'cycling': ('Cycling', ['QUADS'], ['HAMSTRINGS', 'CALVES', 'GLUTES']),
    'rowing machine': ('Rowing Machine', ['UPPER_BACK', 'QUADS'], ['BICEPS', 'HAMSTRINGS', 'LOWER_BACK']),
    'elliptical': ('Elliptical', ['QUADS', 'GLUTES'], ['HAMSTRINGS', 'CALVES']),
    'stair climber': ('Stair Climber', ['QUADS', 'GLUTES'], ['CALVES']),
    'swimming': ('Swimming', ['UPPER_BACK', 'DELTOIDS'], ['TRICEPS', 'ABS']),
    'hiking': ('Hiking', ['QUADS', 'GLUTES'], ['CALVES', 'HAMSTRINGS']),
    'assault bike': ('Assault Bike', ['QUADS'], ['DELTOIDS', 'HAMSTRINGS']),
    'ski erg': ('Ski Erg', ['UPPER_BACK', 'TRICEPS'], ['ABS', 'DELTOIDS']),
}

def main():
    catalogue = {}
    for f in glob.glob(os.path.join(OG, 'catalogue/exercises/*.json')):
        e = json.load(open(f))
        if not e.get('variantOf'): catalogue[e['name']] = e
    out = []
    for line in open(os.path.join(ROOT, 'scripts/exercise-picks.txt')):
        name = line.strip()
        if not name or name.startswith('#'): continue
        if name.startswith('custom:'):
            key = name[len('custom:'):].strip()
            label, prim, sec = CUSTOM[key]
            out.append({'id': 'lvl:' + key.replace(' ', '-'), 'name': label, 'equipment': 'NONE',
                        'primary': prim, 'secondary': sec, 'tracking': 'CARDIO', 'feeds': 'STAMINA',
                        'description': '', 'instructions': []})
            continue
        e = catalogue[name]  # KeyError = a pick that no longer matches openGym: fix the picks file
        primary = [m for m in [ALIAS[e['target']]] if m]
        secondary = []
        for s in e.get('secondaryMuscles', []):
            m = ALIAS[s]
            if m and m not in primary and m not in secondary: secondary.append(m)
        if not primary:  # "cardiovascular system" targets: the supporting muscles are what moves
            primary, secondary = secondary[:2] or ['QUADS'], secondary[2:]
        equipment = EQUIPMENT.get(e['equipment'], 'OTHER')
        stat = feeds(e, primary)
        out.append({
            'id': 'og:' + e['id'], 'name': title(e['name']), 'equipment': equipment,
            'primary': primary, 'secondary': secondary, 'tracking': tracking(e, equipment, stat),
            'feeds': stat, 'description': e.get('description', ''), 'instructions': e.get('instructions', []),
        })
    ids = [x['id'] for x in out]
    assert len(ids) == len(set(ids)), 'duplicate pick'
    dest = os.path.join(ROOT, 'core/data/src/main/assets/exercises.json')
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    json.dump(out, open(dest, 'w'), indent=1, ensure_ascii=False)
    print(len(out), 'exercises ->', dest)

main()
