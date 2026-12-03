package com.xshonsi.cobbleroyale.client.render;

/** Checks final pose mathematics without loading game classes. */
public final class VerifyGrandVisualPose {
    public static void main(String[] args) {
        for (int facing = 0; facing < 4; facing++) {
            for (int sectors : new int[]{37, 38, 9}) {
                for (int i = 0; i < sectors; i++) {
                    double expected = Math.PI * 2 * i / sectors;
                    double theta = radians(GrandVisualPose.pocketYaw(i, sectors) - 90.0F * facing);
                    double sector = expected + Math.PI / 2 * facing;
                    check(-Math.sin(theta), Math.sin(sector));
                    check(-Math.cos(theta), -Math.cos(sector));
                }
            }
            for (int side = 0; side <= 1; side++) {
                double face = side == 0 ? -1 : 1;
                double theta = radians(GrandVisualPose.coinYaw(side) - 90.0F * facing);
                check(face * Math.sin(theta), Math.sin(Math.PI / 2 * facing));
                check(face * Math.cos(theta), -Math.cos(Math.PI / 2 * facing));
            }
            double[][] normals = {{0,1,0},{1,0,0},{0,0,-1},{0,0,1},{-1,0,0},{0,-1,0}};
            for (int i = 0; i < normals.length; i++) {
                double[] n = normals[i];
                double pitch = radians(GrandVisualPose.diePitch(i+1));
                double roll = radians(GrandVisualPose.dieRoll(i+1));
                double rolledY = n[0]*Math.sin(roll) + n[1]*Math.cos(roll);
                check(rolledY*Math.cos(pitch)-n[2]*Math.sin(pitch), 1);
            }
        }
        check(GrandVisualPose.limboDial(100),120);
        check(GrandVisualPose.limboDial(1000),0);
        check(GrandVisualPose.limboDial(10000),-120);
        check(GrandVisualPose.altitudeTravel(100,6100),0);
        check(GrandVisualPose.altitudeTravel(3100,6100),13);
        check(GrandVisualPose.altitudeTravel(6100,6100),26);
        System.out.println("Grand poses: 336 wheel sectors, 8 coin faces, 24 dice orientations, and the two scales verified.");
    }

    private static double radians(float angle) {
        return Math.toRadians(angle);
    }

    private static void check(double actual, double expected) {
        if (Math.abs(actual-expected) > 0.00001) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
