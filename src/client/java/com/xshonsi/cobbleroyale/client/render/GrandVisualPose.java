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

    /** Logarithmic rocket climb (0..26 voxels) so early multipliers (1.00x–5.00x) rise visibly on the gantry. */
    static float rocketTravelVoxels(float basis, int maximum) {
        if (basis <= 100.0F || maximum <= 100) {
            return 0.0F;
        }
        double clamped = Math.min(basis, (double) maximum);
        double ratio = Math.log(clamped / 100.0) / Math.log((double) maximum / 100.0);
        return (float) Math.clamp(ratio * 26.0, 0.0, 26.0);
    }

    // A 240-degree logarithmic dial beginning at the upper-left positive-Z rotation.
    static float limboDial(int basis) {
        return 120.0F - 120.0F * (float) Math.log10(basis / 100.0);
    }

    /** Smoothly sweeps the Limbo pointer from the left rest stop (120°) to the confirmed dial angle. */
    static float limboSweep(float eased, int basis) {
        float target = limboDial(basis);
        return 120.0F + (target - 120.0F) * Math.clamp(eased, 0.0F, 1.0F);
    }
}
