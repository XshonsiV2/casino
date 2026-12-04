# Cobble Royale V3.3 QA

Use Java 21, Minecraft Java 1.21.1, Fabric, Cobblemon 1.8.4 and CobbleDollars Beta 5.1. Use the repository Gradle wrapper. The client harness creates a disposable superflat world and uses a test balance. Use a desktop display or Xvfb with Mesa for the client. Enable the QA source set only for development runs.

## Assets and build

```bash
git worktree add --detach ../casino-v32 b166f8d35c4de4d6fea4f4a5ef15c4227194902e
python3 tools/generate_grand_v3.py
python3 tools/grand_v3_structures.py
python3 tools/generate_grand_v3_ui.py
PYTHONPATH=tools python3 -c 'from generate_ui_atlases import build_felts, build_marquee; build_felts(); build_marquee()'
python3 tools/verify_casino_art.py
python3 tools/verify_grand_v3.py
python3 tools/verify_grand_v33.py ../casino-v32
./gradlew -PenableQaClient=true build compileQaJava
./gradlew -Pcobbledollars_release=NQdxKsW7 runGameTest
(cd build/libs && sha256sum -c cobble-royale-casino-0.1.0-alpha.jar.sha256)
```

Regenerated asset files should match the committed files byte for byte. Pillow and NumPy are required for the art scripts. The optional `--vanilla-jar` argument to `verify_grand_v3.py` checks block states against the Java 1.21.1 client JAR. The independent reviewer used the paired WebP boards with the same framing and lighting. Regenerate them with the commands below.

```bash
python3 tools/grand_v33_evidence.py ../casino-v32
python3 tools/grand_v33_evidence.py ../casino-v32 --buildings
python3 tools/grand_v33_evidence.py ../casino-v32 --poses
python3 tools/grand_v32_blender_studio.py --tag V3.3 --save-blend \
  --blend-out art/cobblemon_v33/studio/cobble-royale-v33.blend
blender --background art/cobblemon_v33/studio/cobble-royale-v33.blend \
  --render-output //collection- --render-frame 1
```

## Live replay

```bash
tools/replay_v32_affected.sh "$(seq -w -s, 1 17)"
```

Review the per-game records in `playthrough_log.json` for accepted input, terminal state, session balance, and return to lobby. Review both versions of the roulette wheel and the American 00. Check the four Crash routes, reconnect behavior and absence of hidden results in spectator states. Signed-in play and a test economy should use separate worlds.

For live showcases, elevations, and structure placement use gallery mode with results under the build directory. Use `-PqaMode=structures` for an isolated pass of both buildings and their exterior and interior views.

```bash
mkdir -p build/qa/v33-gallery/client
printf 'onboardAccessibility:false\npauseOnLostFocus:false\n' > build/qa/v33-gallery/client/options.txt
./gradlew -PenableQaClient=true -PqaMode=gallery \
  -PqaRunDir=build/qa/v33-gallery/client \
  -PqaGalleryOut=build/qa/v33-gallery/evidence \
  -PqaPerfOut=build/qa/v33-gallery/performance runQaClient
```

## Additional visual coverage

At GUI scales 1 through 4 and Auto, inspect the relevant panels at 854×480, 1280×720, 1920×1080, 2560×1440 and an ultrawide viewport. Repeat with English, Spanish (Spain) and Spanish (Mexico) on a long balance, focus and disabled actions, confirmation, connection and reset states. Inspect card surfaces from each seat and the five legacy compact variants.

Use a fresh world for placement checks. Verify the north-facing building templates through the administrative flow and compare each exterior side, the accessible stair landings and emergency access. The current placement command fixes the template rotation to north. For asset rotations, rerun the world placement and pose checks in each cardinal direction. Record shaders, physical GPU timing, and packet-latency results separately when these environments are available.
