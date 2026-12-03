package com.xshonsi.cobbleroyale.client.render;

/** Geometry conventions shared by the Grand V3 renderer and the offline pose checks. */
final class GrandVisualPose {
    private GrandVisualPose() {}

    // Sector zero is due north. The art numbers sectors clockwise; Minecraft +Y turns the mesh the other way.
    static float pocketYaw(int index, int sectors) {
        return -360.0F * index / sectors;
    }

    // The modeled crown faces north. Half a revolution about the vertical axle exposes the crest.
    static float coinYaw(int side) {
        return 180.0F * side;
    }

    // The modeled outward normals of faces 1…6 are +Y, +X, -Z, +Z, -X, -Y.
    static float diePitch(int face) {
        return switch (face) {
            case 3 -> 90.0F;
            case 4 -> -90.0F;
            case 6 -> 180.0F;
            default -> 0.0F;
        };
    }

    static float dieRoll(int face) {
        return switch (face) {
            case 2 -> 90.0F;
            case 5 -> -90.0F;
            default -> 0.0F;
        };
    }

    static float altitudeTravel(int basis, int maximum) {
        return 26.0F * (basis - 100.0F) / (maximum - 100.0F);
    }

    // A 240-degree logarithmic dial beginning at the upper-left positive-Z rotation.
    static float limboDial(int basis) {
        return 120.0F - 120.0F * (float) Math.log10(basis / 100.0);
    }
}
