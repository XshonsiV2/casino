"""Export the Phase 7 AAA Visual Overhaul & Art Direction subgraph from the local Graphify index."""

import json
from pathlib import Path
import subprocess

SOURCE = Path("graphify-out/graph.json")
OUTPUT = Path("docs/architecture/art-overhaul-v43-graph.json")

SYMBOL_FILES = set("""
ArtOverhaulPhase7Test
ArtShowcaseQaClient
CardRenderer
CasinoEffects
CasinoTableRenderer
CasinoTableScreen
CobbleRoyaleQaClient
GameTheme
GrandAssemblyCatalog
GrandAssemblyRenderer
GrandAssemblySpec
GrandLayout
GrandPresentation
GrandPresentationAdapter
GrandTableScreen
GrandVisualPose
GrandVisualState
MinigameBlockEntity
ReelAnimation
RoyaleButton
RoyaleChrome
RoyaleIcons
RoyalePalette
RoyaleTextures
UiMotion
UiOverhaulLayoutTest
""".split())

SOURCE_PREFIXES = (
    "src/client/java/com/xshonsi/cobbleroyale/client/ui/",
    "src/client/java/com/xshonsi/cobbleroyale/client/screen/",
    "src/client/java/com/xshonsi/cobbleroyale/client/render/",
)

RESOURCE_ASSETS = {
    "gui_textures": {
        "path": "src/main/resources/assets/cobbleroyale/textures/gui",
        "kind": "gui_texture_atlas_directory",
    },
    "grand_block_textures": {
        "path": "src/main/resources/assets/cobbleroyale/textures/block/grand_v3/materials",
        "kind": "block_material_texture_directory",
    },
    "grand_block_models": {
        "path": "src/main/resources/assets/cobbleroyale/models/block/grand_v3",
        "kind": "voxel_model_directory",
    },
    "blockbench_sources": {
        "path": "art/grand_v3/blockbench",
        "kind": "blockbench_project_directory",
    },
    "synthesized_sounds": {
        "path": "src/main/resources/assets/cobbleroyale/sounds",
        "kind": "ogg_sound_directory",
    },
    "grand_manifests_frozen": {
        "path": "src/main/resources/data/cobbleroyale/grand_v3/manifests",
        "kind": "frozen_manifest_directory",
    },
}

EXPLICIT_ASSET_LINKS = (
    ("RoyaleTextures", "gui_textures", "binds_gui_atlases"),
    ("GrandTableScreen", "gui_textures", "renders_grand_gui_atlases"),
    ("GrandAssemblyRenderer", "grand_block_models", "renders_motion_groups"),
    ("GrandAssemblyCatalog", "grand_manifests_frozen", "loads_frozen_manifests"),
    ("CasinoEffects", "synthesized_sounds", "plays_original_ogg_cues"),
    ("MinigameBlockEntity", "CasinoEffects", "triggers_elemental_vfx_and_audio"),
    ("ArtOverhaulPhase7Test", "blockbench_sources", "verifies_31_bbmodel_exports"),
)

LIMITATIONS = [
    "Static AST extraction does not resolve Minecraft ResourceLocation PNG/JSON/OGG bindings across Java and src/main/resources/assets/cobbleroyale/; explicit REVIEWED_SOURCE edges bridge those asset directories.",
    "Procedural asset pipelines (tools/generate_grand_v3.py, tools/grand_v4_models.py, tools/generate_ui_atlases.py, tools/generate_casino_sounds.py) are Python build-time generators verified by Blender Cycles, JUnit, and live RTX 5060 screenshots.",
    "blockbench CLI is not installed on PATH in this environment; all 31 editable .bbmodel project files are deterministically generated via tools/generate_grand_v3.py into art/grand_v3/blockbench/ and verified alongside Blender 5.3.0 Cycles renders.",
    "Frametime, 1% low FPS, and visual quality verification come from real Fabric 1.21.1 client runs on RTX 5060, not static graph metrics.",
]


def normalize_rel(path: str) -> str:
    p = path.replace("\\", "/")
    if p.startswith("/"):
        raise ValueError(f"Absolute path leaked into graph export: {p}")
    return p


def main():
    graph = json.loads(SOURCE.read_text(encoding="utf-8"))
    node_fields = ("id", "label", "community", "community_name", "source_file", "source_location")
    nodes = {}
    for node in graph["nodes"]:
        path = node.get("source_file", "")
        if not path:
            continue
        if path.startswith(("src/main/", "src/client/", "src/gametest/", "src/qa/", "src/test/")) and (
            Path(path).stem in SYMBOL_FILES or path.startswith(SOURCE_PREFIXES)
        ):
            cleaned = {field: node[field] for field in node_fields if field in node}
            cleaned["source_file"] = normalize_rel(cleaned["source_file"])
            nodes[node["id"]] = cleaned

    links = [
        {field: edge[field] for field in ("source", "target", "relation", "confidence") if field in edge}
        for edge in graph["links"]
        if edge["source"] in nodes and edge["target"] in nodes
    ]

    for asset_id, meta in RESOURCE_ASSETS.items():
        asset_path = Path(meta["path"])
        if not asset_path.is_dir():
            raise ValueError(f"Missing resource directory: {asset_path}")
        files = sorted(str(p.as_posix()) for p in asset_path.rglob("*") if p.is_file())
        nodes[asset_id] = {
            "id": asset_id,
            "label": asset_path.name,
            "source_file": normalize_rel(meta["path"]),
            "asset_kind": meta["kind"],
            "file_count": len(files),
        }

    file_to_id = {}
    for node_id, node in nodes.items():
        stem = Path(node["source_file"]).stem
        file_to_id.setdefault(stem, node_id)

    for src_stem, dst_id, relation in EXPLICIT_ASSET_LINKS:
        src_id = file_to_id.get(src_stem)
        dst_resolved = dst_id if dst_id in nodes else file_to_id.get(dst_id)
        if src_id and dst_resolved:
            links.append({
                "source": src_id,
                "target": dst_resolved,
                "relation": relation,
                "confidence": "REVIEWED_SOURCE",
            })

    commit = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()
    branch = subprocess.check_output(["git", "rev-parse", "--abbrev-ref", "HEAD"], text=True).strip()
    payload = {
        "schema": "cobbleroyale-art-overhaul-subgraph/v4.3-phase7",
        "analyzed_commit": commit,
        "branch": branch,
        "source_graph": "graphify-out/graph.json",
        "node_count": len(nodes),
        "link_count": len(links),
        "limitations": LIMITATIONS,
        "nodes": list(nodes.values()),
        "links": links,
    }
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"Exported {OUTPUT}: {len(nodes)} nodes, {len(links)} links at commit {commit[:10]}")


if __name__ == "__main__":
    main()
