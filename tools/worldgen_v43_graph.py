"""Export the Phase 6 worldgen & structure engine subgraph from the local Graphify index."""

import json
from pathlib import Path
import subprocess


SOURCE = Path("graphify-out/graph.json")
OUTPUT = Path("docs/architecture/worldgen-v43-graph.json")
SYMBOL_FILES = set("""
AbstractGrandMultiblock
CasinoBlockEntity
CasinoConfig
CasinoEconomy
CasinoServer
CobbleRoyale
CobbleRoyaleQaClient
CompactVolumeSnapshot
GrandAssemblyCatalog
GrandAssemblySpec
GrandCasinoStructure
GrandCasinoStructurePiece
GrandCasinoStructurePlacement
GrandClassicGameBlock
GrandFurnitureBlock
GrandMinigameBlock
GrandMultiblockCleanupLedger
GrandStructureCatalog
GrandStructurePlacer
GrandStructureTransactionalTest
GrandWorldgen
GrandWorldgenAndRollbackGameTest
GrandWorldgenDeterminismAndConfigTest
GrandWorldgenPlanner
GrandWorldgenRuntime
MinigameBlockEntity
MinigameSession
TableSession
WorldgenQaClient
""".split())
SOURCE_PREFIXES = (
    "src/main/java/com/xshonsi/cobbleroyale/mc/world/",
    "src/main/java/com/xshonsi/cobbleroyale/mc/block/grand/",
)
RESOURCE_ASSETS = {
    "grand_structure_nbt_templates": {
        "path": "src/main/resources/data/cobbleroyale/structure",
        "kind": "nbt_template_directory",
    },
    "grand_assembly_manifests": {
        "path": "src/main/resources/data/cobbleroyale/grand_v3/manifests",
        "kind": "manifest_directory",
    },
    "worldgen_structure_datapack": {
        "path": "src/main/resources/data/cobbleroyale/worldgen/structure",
        "kind": "worldgen_datapack_directory",
    },
    "worldgen_structure_set_datapack": {
        "path": "src/main/resources/data/cobbleroyale/worldgen/structure_set",
        "kind": "worldgen_datapack_directory",
    },
    "worldgen_biome_tag_datapack": {
        "path": "src/main/resources/data/cobbleroyale/tags/worldgen/biome/has_structure",
        "kind": "worldgen_datapack_directory",
    },
}
EXPLICIT_ASSET_LINKS = (
    ("GrandStructureCatalog", "grand_structure_nbt_templates", "references_templates"),
    ("GrandStructurePlacer", "grand_structure_nbt_templates", "loads_templates"),
    ("GrandCasinoStructurePiece", "grand_structure_nbt_templates", "places_templates"),
    ("GrandAssemblyCatalog", "grand_assembly_manifests", "loads_manifests"),
    ("GrandWorldgen", "worldgen_structure_datapack", "registers_structure_type"),
    ("GrandWorldgen", "worldgen_structure_set_datapack", "registers_placement_type"),
    ("GrandCasinoStructure", "worldgen_biome_tag_datapack", "configured_by_biome_tag"),
)
LIMITATIONS = [
    "Static AST extraction does not resolve Minecraft Codec/MapCodec JSON bindings between Java registries and data/cobbleroyale/worldgen/*.json; explicit REVIEWED_SOURCE edges bridge those datapack directories.",
    "Fabric lifecycle callbacks (ServerLifecycleEvents, CommandRegistrationCallback) and chunk worker thread affinity are verified by JUnit, Fabric GameTests, and live client QA rather than inferred AST call edges.",
    "Worldgen candidate rejection rates, placement timings, heap footprints, and RTX 5060 rendering evidence come from runtime instrumentation and QA logs, not graph centrality.",
    "build.gradle and gradle.properties are inspected directly because partial Gradle AST extraction omits sourceSet and Loom run configuration symbols.",
]


def normalize_rel(path: str) -> str:
    p = path.replace("\\", "/")
    if p.startswith("/"):
        raise ValueError(f"Absolute path leaked into graph export: {p}")
    return p


def main():
    graph = json.loads(SOURCE.read_text())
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
            "kind": meta["kind"],
            "file_count": len(files),
            "files": [normalize_rel(f) for f in files],
        }

    for java_class, asset_id, relation in EXPLICIT_ASSET_LINKS:
        matches = [
            node["id"]
            for node in nodes.values()
            if node.get("label") == java_class and node.get("source_file", "").endswith("/" + java_class + ".java")
        ]
        if not matches:
            raise ValueError(f"Could not locate class node for {java_class}")
        links.append(
            {
                "source": matches[0],
                "target": asset_id,
                "relation": relation,
                "confidence": "REVIEWED_SOURCE",
            }
        )

    head_sha = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()
    result = {
        "directed": graph["directed"],
        "scope": "Cobble Royale V4.3 Phase 6 — Worldgen, Structure Engine & Transactional Safety",
        "analyzed_commit": head_sha,
        "graphify_index_commit": graph.get("built_at_commit", head_sha),
        "full_index_summary": {
            "nodes": len(graph["nodes"]),
            "edges": len(graph["links"]),
        },
        "limitations": LIMITATIONS,
        "nodes": sorted(nodes.values(), key=lambda entry: entry["id"]),
        "links": sorted(links, key=lambda edge: (edge["source"], edge["target"], edge["relation"])),
    }
    OUTPUT.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n")
    print(f"Exported {OUTPUT}: {len(nodes)} nodes, {len(links)} links (commit {head_sha[:7]})")


if __name__ == "__main__":
    main()
