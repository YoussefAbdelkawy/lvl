# Third-party notices

lvl is licensed under the GNU AGPL v3.0 (see [LICENSE](LICENSE)).

## openGym

Parts of lvl are ported from [openGym](https://github.com/DuarteSantos8/openGym) by Duarte Santos,
licensed under the GNU AGPL v3.0: exercise data text (names, muscles, descriptions) and logic
noted in the source where it is used. openGym's exercise animations and images are licensed
separately by Gym visual and are **not** used in lvl.

Exercise entries that openGym marks `"textSource": "exercisedb"` originate from ExerciseDB v1 by
AscendAPI, via hasaneyldrm/exercises-dataset, under the MIT License (Copyright (c) 2026 Hasan Emir Yıldırım).

## MuscleMap

The body map outlines are derived from [MuscleMap](https://github.com/melihcolpan/MuscleMap) by
Melih Colpan, via openGym's JSON conversion, under the MIT License:

```
MIT License

Copyright (c) 2026 Melih Colpan

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Moonshine Voice

Speech to text uses [Moonshine Voice](https://github.com/moonshine-ai/moonshine) and its "Tiny streaming" English model,
both under the MIT License. The library contains [ONNX Runtime](https://github.com/microsoft/onnxruntime)
(Copyright (c) Microsoft Corporation), also under the MIT License.

```
MIT License

Copyright (c) 2025 Useful Sensors, Inc. (dba Moonshine AI)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Exercise pictures and videos

The files in `core/designsystem/src/main/assets/exercise_media/` come from two projects. `tools/exercise-media/clips.txt`
says which file came from which.

- [free-exercise-3d](https://github.com/webmatehq/free-exercise-3d) (source `f3d`), public domain (CC0 1.0).
- [Zfour Motion](https://github.com/pedrohrod/zfour-motion) (source `zf`), Copyright (c) 2026 Zfour, MIT License. The athlete
  is `Sports_Male_04` from the [Microsoft Rocketbox avatar library](https://github.com/microsoft/Microsoft-Rocketbox),
  Copyright (c) 2020 Microsoft, MIT License. The MIT terms are the ones printed under MuscleMap above.

## Fonts

Rajdhani (Indian Type Foundry) and Inter (Rasmus Andersson) are bundled under the SIL Open Font
License 1.1; see [core/designsystem/OFL-fonts.txt](core/designsystem/OFL-fonts.txt).

## libGDX

The `game` modules use [libGDX](https://libgdx.com/) and [gdx-ai](https://github.com/libgdx/gdx-ai) (enemy
pathfinding) under the Apache License 2.0.

## Game audio

Every sound effect and both music loops in `game/src/main/assets/audio/` are synthesized from code by
[tools/audio/make_audio.py](tools/audio/make_audio.py) and are part of lvl under the AGPL-3.0. No third-party
audio is bundled.
