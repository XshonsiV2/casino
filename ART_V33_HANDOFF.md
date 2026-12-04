# Cobble Royale V3.3 handoff

The art branch descends directly from the approved gameplay handoff `b166f8d35c4de4d6fea4f4a5ef15c4227194902e`. All 31 serialized assembly contracts match that baseline, including registry IDs, placement cells, colliders, seats, lighting hints, anchors, motion bindings and keyframes. Both active NBT descriptors retain the 13 segment origins and 249 assembly or seat placements at their original orientations.

The runtime export paths stayed under `grand_v3` to preserve the resource and saved-world contracts. V3.3 development sources are in [the Blockbench directory](art/grand_v3/blockbench), [the Blender catalogue](art/cobblemon_v33/studio/cobble-royale-v33.blend), [the model generator](tools/grand_v33_regional.py), and [the structure generator](tools/grand_v3_structures.py). The generator uses only original regional motifs and the vanilla palettes for buildings. An [immutable baseline manifest](art/cobblemon_v33/baseline/manifest.json) records the previous per-asset resource contract.

A subsequent gameplay branch that changes model IDs, animated pivots, review action fields, or asset dimensions should run the same contract comparison before applying the art commits. Re-run the shared screen and rotation checks after edits to the client layout or renderer. See [QA commands](MANUAL_QA_V33.md) and [up-to-date outcomes](ART_V33_REPORT.md).
