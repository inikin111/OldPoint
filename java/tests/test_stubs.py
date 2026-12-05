"""Stand-ins shared by the stub-based suites for classes that need the live game."""

# The stair view needs the live animation and lighting; outside the game it is never active.
STAIR_VIEW = """package oldpoint.viewpoint;
final class StairView {
    record State(zombie.iso.IsoGridSquare view, int floor, long landingRoom) {}
    private StairView() {}
    static void update(zombie.characters.IsoGameCharacter player) {}
    static State active(zombie.characters.IsoGameCharacter player) { return null; }
    static int floor(zombie.characters.IsoGameCharacter player) { return (int) Math.floor(player.getZ()); }
    static zombie.iso.IsoGridSquare square(zombie.characters.IsoGameCharacter player) { return player.getCurrentSquare(); }
}
"""

VECTOR3F = """package org.joml;
public class Vector3f { public float x, y, z; }
"""

# Aim-ray queries need the live camera; fixtures have no aim point.
POINTER = """package oldpoint.viewpoint;
final class Pointer {
    private Pointer() {}
    static boolean ballisticsRay(int floor, org.joml.Vector3f position, org.joml.Vector3f direction, org.joml.Vector3f ground) { return false; }
}
"""

ISO_OBJECT = """package zombie.iso;
public class IsoObject {}
"""
