"""Export the Phase 8 Final Release Certification (v4.3.0) subgraph from the local Graphify index."""

import json
from pathlib import Path
import subprocess

SOURCE = Path("graphify-out/graph.json")
OUTPUT = Path("docs/architecture/release-v43-graph.json")

SYMBOL_FILES = set("""
AuditHardeningRegressionTest
BlackjackRound
CasinoConfig
CasinoConfigTest
CasinoEconomy
CasinoEconomyTest
CasinoEffects
CasinoJournal
CasinoJournalCompactionTest
CasinoJournalStorageFaultTest
CasinoProcessRecoveryTest
CasinoServer
CasinoTableScreen
CobbleDollarsAdapter
CobbleDollarsCompatibilityTest
CobbleRoyale
CrashHandler
EconomicHudAndPrivacyTest
GrandAssemblyCatalog
GrandAssemblyRenderer
GrandAssemblySpec
GrandCasinoStructure
GrandFundedValidationGameTest
GrandPresentationAdapter
GrandStructurePlacer
GrandTableScreen
GrandVisualState
GrandWorldgen
GrandWorldgenPlanner
GroupWagerConsent
HoldemRound
MinigameBlockEntity
MinigameSession
MinesHandler
MultiplayerSecurityAndPrivacyTest
MultiplayerSecurityGameTest
OmahaHandler
OmahaRound
PhysicalCrashRecoveryCertificationTest
PlayerCheckpoint
PlayerCheckpointTest
PlayerStatistics
PlayerWitness
RealV42MigrationCertificationTest
ReleaseMetadataAndVersionTest
RouletteBetLedger
TableSession
TableSnapshotBuilder
TableUiState
TranslationParityTest
""".split())

RESOURCE_ASSETS = {
    "fabric_mod_json": {
        "path": "src/main/resources/fabric.mod.json",
        "kind": "fabric_metadata",
    },
    "lang_resources": {
        "path": "src/main/resources/assets/cobbleroyale/lang",
        "kind": "localization_directory",
    },
    "grand_manifests_frozen": {
        "path": "src/main/resources/data/cobbleroyale/grand_v3/manifests",
        "kind": "frozen_manifest_directory",
    },
    "structure_templates_frozen": {
        "path": "src/main/resources/data/cobbleroyale/structure",
        "kind": "frozen_nbt_template_directory",
    },
    "worldgen_datapack_frozen": {
        "path": "src/main/resources/data/cobbleroyale/worldgen",
        "kind": "worldgen_datapack_directory",
    },
    "synthesized_sounds_frozen": {
        "path": "src/main/resources/assets/cobbleroyale/sounds",
        "kind": "ogg_sound_directory",
    },
}

EXPLICIT_ASSET_LINKS = (
    ("ReleaseMetadataAndVersionTest", "fabric_mod_json", "verifies_430_metadata_and_jar"),
    ("CobbleDollarsCompatibilityTest", "fabric_mod_json", "verifies_cobbledollars_semver_range"),
    ("TranslationParityTest", "lang_resources", "verifies_435_keys_zero_free_points"),
    ("GrandAssemblyCatalog", "grand_manifests_frozen", "loads_31_frozen_manifests"),
    ("GrandStructurePlacer", "structure_templates_frozen", "places_13_frozen_nbt_templates"),
    ("GrandWorldgen", "worldgen_datapack_frozen", "registers_1211_natural_worldgen"),
    ("CasinoEffects", "synthesized_sounds_frozen", "triggers_15_original_ogg_sounds"),
)

LIMITATIONS = [
    "Static AST extraction does not model async CompletableFuture continuations, Fabric lifecycle callbacks, mixin injection sites, or subprocess SIGKILL boundaries; those paths are verified via 522 JUnit tests, 82 GameTests per CobbleDollars profile (Beta 5.1 & Beta 6.1), and real RTX 5060 Minecraft 1.21.1 execution.",
    "Gradle build metadata (build.gradle, gradle.properties) and JAR bytecode server-isolation checks are audited directly via ReleaseMetadataAndVersionTest and verifyReleaseJar rather than AST graph edges.",
    "Production JAR reproducibility (3068894 bytes, SHA-256 e1bb1de325a8ffea243605b7d68d0f9070cf6db014f702443e25a9cce346ff2d) is verified across two clean independent isolated builds.",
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
        if path.startswith(("src/main/", "src/client/", "src/gametest/", "src/test/")) and (
            Path(path).stem in SYMBOL_FILES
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
        if asset_path.is_dir():
            files = sorted(str(p.as_posix()) for p in asset_path.rglob("*") if p.is_file())
            count = len(files)
        elif asset_path.is_file():
            count = 1
        else:
            raise ValueError(f"Missing resource path: {asset_path}")
        nodes[asset_id] = {
            "id": asset_id,
            "label": asset_path.name,
            "source_file": normalize_rel(meta["path"]),
            "asset_kind": meta["kind"],
            "file_count": count,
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
        "schema": "cobbleroyale-release-certification-subgraph/v4.3.0",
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
