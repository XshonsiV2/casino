"""Export the performance subgraph from the existing local Graphify index."""

import json
from pathlib import Path
import subprocess


SOURCE = Path("graphify-out/graph.json")
OUTPUT = Path("docs/architecture/performance-v43-graph.json")
SYMBOL_FILES = set("""
BoundedOmahaAgent CasinoBlockEntity CasinoConfig CasinoEconomy CasinoIdleBenchmark CasinoJournal
CasinoNetworking CasinoRenderers CasinoServer CasinoTableRenderer CasinoTableScreen
CobbleRoyale CobbleRoyaleQaClient DedicatedRouletteQa GrandAssemblyCatalog GrandAssemblyRenderer
GrandAssemblySpec GrandClassicGameBlock GrandFurnitureBlock GrandMinigameBlock GrandStructurePlacer
GrandTableScreen GrandVisualState JournalCheckpoint JournalFrames MinigameBlockEntity MinigameHandler
HoldemRound MinigameNetworking MinigameSession OmahaHandEvaluator OmahaRound PlayerCheckpoint
PlayerWitnessMixin PokerHandRank ProfilePokerAgent RngService SessionHandle
ReelAnimation RouletteAnimation TableAction TableSession TableSnapshot TableSnapshotBuilder
TableVisualSnapshot
""".split())
SOURCE_PREFIXES = (
    "src/client/java/com/xshonsi/cobbleroyale/client/render/",
    "src/main/java/com/xshonsi/cobbleroyale/mc/net/",
    "src/main/java/com/xshonsi/cobbleroyale/mc/block/grand/",
    "src/main/java/com/xshonsi/cobbleroyale/service/journal/",
    "src/main/java/com/xshonsi/cobbleroyale/service/economy/",
    "src/main/java/com/xshonsi/cobbleroyale/game/v3/",
)
ASSET_PATHS = {
    "grand_assembly_manifests": "src/main/resources/data/cobbleroyale/grand_v3/manifests",
    "grand_block_models": "src/main/resources/assets/cobbleroyale/models/block",
    "casino_block_textures": "src/main/resources/assets/cobbleroyale/textures/block",
    "casino_gui_textures": "src/main/resources/assets/cobbleroyale/textures/gui",
    "casino_structure_templates": "src/main/resources/data/cobbleroyale/structure",
}


def main():
    graph = json.loads(SOURCE.read_text())
    node_fields = ("id", "label", "community", "community_name", "source_file", "source_location")
    nodes = {}
    for node in graph["nodes"]:
        path = node.get("source_file", "")
        if path.startswith(("src/main/", "src/client/", "src/gametest/", "src/qa/")) and (
            Path(path).stem in SYMBOL_FILES or path.startswith(SOURCE_PREFIXES)
        ):
            nodes[node["id"]] = {field: node[field] for field in node_fields if field in node}
    links = [
        {field: edge[field] for field in ("source", "target", "relation", "confidence") if field in edge}
        for edge in graph["links"]
        if edge["source"] in nodes and edge["target"] in nodes
    ]
    for asset, path in ASSET_PATHS.items():
        if not Path(path).is_dir():
            raise ValueError(path)
        nodes[asset] = {"id": asset, "label": Path(path).name, "source_file": path, "kind": "asset directory"}
    for java_class, asset in (
        ("GrandAssemblyCatalog", "grand_assembly_manifests"),
        ("GrandAssemblyRenderer", "grand_block_models"),
        ("GrandAssemblyRenderer", "casino_block_textures"),
        ("GrandTableScreen", "casino_gui_textures"),
        ("GrandStructurePlacer", "casino_structure_templates"),
    ):
        source = next(node["id"] for node in nodes.values()
                      if node["label"] == java_class and node["source_file"].endswith("/" + java_class + ".java"))
        links.append({"source": source, "target": asset, "relation": "loads_assets",
                      "confidence": "REVIEWED_SOURCE"})
    result = {
        "directed": graph["directed"],
        "scope": "Cobble Royale V4.3 performance",
        "source_commit": subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip(),
        "graphify_index_commit": graph.get("built_at_commit"),
        "nodes": sorted(nodes.values(), key=lambda entry: entry["id"]),
        "links": sorted(links, key=lambda edge: (edge["source"], edge["target"], edge["relation"])),
    }
    OUTPUT.write_text(json.dumps(result, ensure_ascii=False, separators=(",", ":")) + "\n")
    print(f"{len(nodes)} nodes, {len(links)} links")


if __name__ == "__main__":
    main()
