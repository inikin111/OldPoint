package oldpoint.viewpoint;

import me.zed_0xff.zombie_buddy.Patch;
import zombie.CombatManager;
import zombie.characters.IsoGameCharacter;
import zombie.characters.IsoPlayer;
import zombie.characters.IsoZombie;
import zombie.iso.IsoGridSquare;
import zombie.iso.LightingJNI;
import zombie.iso.Vector2;
import zombie.iso.Vector3;
import zombie.scripting.objects.CharacterTrait;
import zombie.iso.SpriteDetails.IsoObjectType;

/**
 * Stair view, after Peek a View: while the player climbs a staircase, the overhead view already shows the floor at
 * its top. The occlusion systems read the viewed floor and square from here instead of the player's own.
 *
 * <p>The rules are Peek a View's: it starts on the upper half of a flight (its z + 0.55 rule), not facing back down,
 * once the head reaches the upper floor; then it holds for half a second after that, or while the player keeps climbing
 * without dropping more than 0.05 below the highest point reached.
 */
public final class StairView {
    /** The top of the flight on the upper floor, the floor it is on, and that floor's room id (-1 outdoors). */
    record State(IsoGridSquare landing, IsoGridSquare view, int floor, long landingRoom, float x, float y,
            boolean lighting) {}

    private static final long STALE_NANOS = 250_000_000L;
    /** Peek a View holds for 30 frames; half a second at 60 fps. */
    private static final long HOLD_NANOS = 500_000_000L;
    private static final float PI = (float) Math.PI;
    private static final Vector3 head = new Vector3();
    private static final Vector2 lookVector = new Vector2();
    private static long strictAt = -1, climbedAt = -1;
    private static State last;
    private static volatile boolean enabled = true;
    private static IsoGameCharacter owner;
    private static boolean latched;
    private static float peak;
    private static volatile State state;
    private static volatile IsoGameCharacter stateOwner;
    private static volatile long stateAt;

    private StairView() {}

    public static void configure(boolean value) {
        enabled = value;
        if (!value) {
            reset();
        }
    }

    static synchronized void reset() {
        owner = null;
        latched = false;
        last = null;
        strictAt = climbedAt = -1;
        state = null;
        stateOwner = null;
    }

    /** Called once per overhead frame on the capture thread, before the occlusion systems run. */
    static synchronized void update(IsoGameCharacter player) {
        State next = enabled && player instanceof IsoPlayer local && local.isLocalPlayer() ? compute(player) : null;
        state = next;
        stateOwner = player;
        stateAt = System.nanoTime();
    }

    private static State compute(IsoGameCharacter player) {
        if (owner != player) {
            owner = player;
            latched = false;
            strictAt = climbedAt = -1;
            last = null;
        }
        IsoGridSquare square = player.getCurrentSquare();
        if (square == null || player.getVehicle() != null || player.isDead() || !player.hasActiveModel()) {
            return null;
        }
        long now = System.nanoTime();
        boolean recentStrict = strictAt >= 0 && now - strictAt <= HOLD_NANOS;
        boolean onStairs = square.HasStairs();
        if (!onStairs) {
            latched = false;
            if (square.hasFloorAtTopOfStairs() && last != null && square.getZ() >= last.floor) {
                // Arrived at the top: the player's own floor is the upper one now.
                strictAt = climbedAt = -1;
                recentStrict = false;
            }
        }
        float z = player.getZ();
        boolean climbing = false;
        if (onStairs && latched) {
            if (z > peak) {
                peak = z;
                climbedAt = now;
            } else if (peak - z > 0.05f) {
                latched = false;
            }
            climbing = climbedAt >= 0 && now - climbedAt <= HOLD_NANOS;
        }
        boolean held = onStairs && climbing && latched;
        // Upper half of the flight, on the raised stair pieces, not facing back down.
        boolean strict = onStairs && (float) Math.floor(z + 0.55f) >= z && square.HasElevatedFloor();
        boolean north = square.HasStairsNorth();
        if (strict) {
            float relative = wrap(player.getLookAngleRadians() - (north ? PI : PI / 2));
            float slack = Math.max(0.5f, (float) (Math.PI * 3.0 / 8.0) * (1.8181818f * frac(z + 0.55f)));
            if (relative > PI + slack && relative < 2 * PI - slack) {
                strict = false;
            }
        }
        if (!strict && !recentStrict && !held) {
            return null;
        }
        IsoGridSquare landing = null, view = null;
        boolean top = false;
        if (square.HasElevatedFloor()) {
            top = square.has(IsoObjectType.stairsTN) || square.has(IsoObjectType.stairsTW);
            boolean middle = square.has(IsoObjectType.stairsMN) || square.has(IsoObjectType.stairsMW);
            int steps = top ? 1 : middle ? 2 : 3;
            var cell = square.getCell();
            landing = cell.getGridSquare(
                    square.getX() - (north ? 0 : steps), square.getY() - (north ? steps : 0), square.getZ() + 1);
            view = landing != null ? landing : cell.getGridSquare(square.getX(), square.getY(), square.getZ() + 1);
        }
        if (landing == null || view == null) {
            if (!recentStrict && !held || last == null) {
                return null;
            }
            landing = last.landing;
            view = last.view;
            strict = false;
        }
        // The head must reach the upper floor before a fresh activation.
        if ((float) Math.floor(headZ(player)) < view.getZ()) {
            if (!recentStrict && !held) {
                return null;
            }
            strict = false;
        }
        // Low on the top piece with a zombie on the stairs right there: keep seeing it from below.
        boolean lighting = true;
        if (top && (float) Math.floor(z + 0.11f) < view.getZ()) {
            var cell = square.getCell();
            search:
            for (int y = square.getY() - 1; y <= square.getY() + 1; y++) {
                for (int x = square.getX() - 1; x <= square.getX() + 1; x++) {
                    var near = cell.getGridSquare(x, y, square.getZ());
                    if (near != null && near.HasStairs() && near.getZombie() != null) {
                        lighting = false;
                        break search;
                    }
                }
            }
        }
        if (strict) {
            strictAt = now;
            if (onStairs) {
                if (!latched) {
                    peak = z;
                    climbedAt = now;
                }
                latched = true;
            }
        }
        last = new State(landing, view, view.getZ(), landing.getRoomID(), player.getX(), player.getY(), lighting);
        return last;
    }

    private static float headZ(IsoGameCharacter player) {
        try {
            CombatManager.getBoneWorldPos(player, "Bip01_Head", head);
            return head.z + 0.05f;
        } catch (RuntimeException error) {
            return player.getZ() + 0.75f;
        }
    }

    private static float frac(float value) {
        return value - (float) Math.floor(value);
    }

    private static float wrap(float angle) {
        float turn = 2 * PI;
        angle %= turn;
        return angle < 0 ? angle + turn : angle;
    }

    /**
     * While the view is up the flight, the player's sight is worked out from the landing floor, as Peek a View does,
     * so the upper floor is seen and lit. This repeats {@code LightingJNI.updatePlayer} with that floor.
     */
    public static boolean updateLighting(int index) {
        if (index < 0 || index >= IsoPlayer.players.length || !CameraController.topDownActive()) {
            return false;
        }
        IsoPlayer player = IsoPlayer.players[index];
        State current = player == null ? null : active(player);
        if (current == null || !current.lighting) {
            return false;
        }
        Vector2 look = player.getLookVector(lookVector);
        float cone = LightingJNI.calculateVisionCone(player);
        LightingJNI.playerSet(
                player.getX(),
                player.getY(),
                current.floor + 32.0f,
                look.x,
                look.y,
                false,
                player.reanimatedCorpse != null,
                player.isGhostMode(),
                player.hasTrait(CharacterTrait.SHORT_SIGHTED),
                player.getEffectiveFatigue(),
                player.getDetectionRange(),
                cone);
        return true;
    }

    /**
     * Peek a View's landing rule: a zombie on the upper floor is shown while the view is up the flight if it is in
     * the landing's room, on top of stairs, or next to the landing, and within the player's vision cone.
     */
    static boolean landingZombie(IsoZombie zombie, IsoPlayer player) {
        State current = active(player);
        IsoGridSquare square = current == null ? null : zombie.getCurrentSquare();
        if (square == null || square.getZ() != current.floor) {
            return false;
        }
        boolean near = Math.abs(square.getX() - current.view.getX()) <= 1
                && Math.abs(square.getY() - current.view.getY()) <= 1;
        if (square.getRoomID() != current.landingRoom && !square.HasStairsBelow() && !near) {
            return false;
        }
        float dx = player.getX() - (square.getX() + 0.5f), dy = player.getY() - (square.getY() + 0.5f);
        float length = dx * dx + dy * dy;
        if (length < 1.0e-4f) {
            return true;
        }
        float scale = (float) (1 / Math.sqrt(length));
        float dot = (dx * player.getForwardDirectionX() + dy * player.getForwardDirectionY()) * scale;
        return dot < LightingJNI.calculateVisionCone(player) - 0.3f + 0.05f;
    }

    @Patch(className = "zombie.iso.LightingJNI", methodName = "updatePlayer", strictMatch = false)
    public static final class LightingPatch {
        @Patch.OnEnter(skipOn = true)
        public static boolean enter(@Patch.Argument(0) int index) {
            return StairView.updateLighting(index);
        }
    }

    static State active(IsoGameCharacter player) {
        State current = state;
        if (current == null
                || stateOwner != player
                || System.nanoTime() - stateAt > STALE_NANOS
                || !CameraController.topDownActive()) {
            return null;
        }
        return current;
    }

    /** The floor the overhead view cuts at: the top of the flight while climbing, else the player's own. */
    static int floor(IsoGameCharacter player) {
        State current = active(player);
        return current != null ? current.floor : (int) Math.floor(player.getZ());
    }

    /** The square whose room and building the overhead view treats as the player's. */
    static IsoGridSquare square(IsoGameCharacter player) {
        State current = active(player);
        return current != null ? current.view : player.getCurrentSquare();
    }
}
