package oldpoint.viewpoint;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.security.ProtectionDomain;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.ClassWriter;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;
import sun.misc.Unsafe;
import viewpoint.core.Frame;
import viewpoint.core.View;
import viewpoint.platform.GlProgram;
import viewpoint.render.FrameContext;
import viewpoint.render.WorldRenderer;
import zombie.characters.IsoPlayer;
import zombie.characters.Moodles.Moodles;
import zombie.characters.Stats;
import zombie.core.random.RandStandard;
import zombie.iso.IsoGridSquare;
import zombie.iso.LightingJNI;
import zombie.iso.weather.ClimateManager;
import zombie.scripting.objects.CharacterTrait;
import zombie.vehicles.BaseVehicle;

public final class VisionHeadingTest {
    private static final String LIGHTING = "zombie/iso/LightingJNI";
    private static final String SHADE = "oldpoint/viewpoint/VisionShade";
    private static final String PROGRAM = "viewpoint/platform/GlProgram";
    private static double nativeHeading;
    private static float nativeCone;
    private static float shadeMode;
    private static float shadeHeading;
    private static float shadeHalfAngle;

    public static void premain(String options, Instrumentation instrumentation) {
        instrumentation.addTransformer(new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader loader, String type, Class<?> existingClass,
                    ProtectionDomain domain, byte[] bytes) {
                boolean lighting = LIGHTING.equals(type);
                if (!lighting && !SHADE.equals(type)) {
                    return null;
                }
                ClassReader reader = new ClassReader(bytes);
                ClassWriter writer = new ClassWriter(reader, 0);
                reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                            String[] exceptions) {
                        MethodVisitor method = super.visitMethod(access, name, descriptor, signature, exceptions);
                        if (lighting ? !name.equals("updatePlayer") : !name.equals("uniforms")) {
                            return method;
                        }
                        return new MethodVisitor(Opcodes.ASM9, method) {
                            @Override
                            public void visitMethodInsn(int opcode, String owner, String name, String descriptor,
                                    boolean isInterface) {
                                if (lighting && owner.equals(LIGHTING) && name.equals("playerSet")) {
                                    owner = Type.getInternalName(VisionHeadingTest.class);
                                } else if (!lighting && owner.equals(PROGRAM)
                                        && (name.equals("has") || name.equals("set"))) {
                                    opcode = Opcodes.INVOKESTATIC;
                                    owner = Type.getInternalName(VisionHeadingTest.class);
                                    descriptor = "(L" + PROGRAM + ";" + descriptor.substring(1);
                                }
                                super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
                            }
                        };
                    }
                }, 0);
                return writer.toByteArray();
            }
        });
    }

    public static void playerSet(float worldX, float worldY, float worldZ, float lookX, float lookY,
            boolean flag, boolean reanimated, boolean ghost, boolean shortSighted, float fatigue, float range,
            float cone) {
        nativeHeading = Math.atan2(lookY, lookX);
        nativeCone = cone;
    }

    public static boolean has(GlProgram program, String uniform) {
        return uniform.equals("uOPVisionMode");
    }

    public static void set(GlProgram program, String uniform, float value) {
        if (uniform.equals("uOPVisionMode")) {
            shadeMode = value;
        }
    }

    public static void set(GlProgram program, String uniform, float heading, float halfAngle) {
        if (uniform.equals("uOPVisionHeading")) {
            shadeHeading = heading;
            shadeHalfAngle = halfAngle;
        }
    }

    public static void set(GlProgram program, String uniform, float x, float y, float z) {}

    public static void set(GlProgram program, String uniform, float x, float y, float z, float fourth) {}

    public static void main(String[] args) throws Exception {
        Unsafe allocator = (Unsafe) field(Unsafe.class, "theUnsafe").get(null);
        TestPlayer player = (TestPlayer) allocator.allocateInstance(TestPlayer.class);
        player.stats = new Stats();
        player.moodles = new Moodles(player);
        player.vehicle = (BaseVehicle) allocator.allocateInstance(BaseVehicle.class);
        BaseVehicle.Passenger driver = new BaseVehicle.Passenger();
        field(BaseVehicle.Passenger.class, "character").set(driver, player);
        Field seats = field(BaseVehicle.class, "passengers");
        Field speed = field(BaseVehicle.class, "jniSpeed");
        seats.set(player.vehicle, new BaseVehicle.Passenger[] {driver});
        speed.setFloat(player.vehicle, -10.0f);

        IsoPlayer.setInstance(player);
        IsoPlayer.players[0] = player;
        RandStandard.INSTANCE.init();
        ClimateManager.getInstance().setDayLightStrength(1.0f);
        View.enabled = true;
        field(CameraController.class, "topDown").setBoolean(null, true);
        VisionSystem.configure(true, 0);

        Frame frame = new Frame();
        FrameContext context = (FrameContext) field(WorldRenderer.class, "frame").get(null);
        context.scene = frame.scene;
        for (int tick = 0; tick < 32; tick++) {
            LightingJNI.updatePlayer(0);
        }
        if (args.length > 0 && args[0].equals("forward")) {
            speed.setFloat(player.vehicle, 10.0f);
            assertShadeMatchesNative("driver moving forward", frame, player, VisionShade.DARKEN);
            return;
        }
        assertShadeMatchesNative("driver reversing without manual look", frame, player, VisionShade.DARKEN);
        assertShadeMatchesNative("driver reversing with tint", frame, player, VisionShade.GRADE);
        player.aiming = true;
        assertShadeMatchesNative("driver reversing while aiming", frame, player, VisionShade.DARKEN);
        player.aiming = false;
        player.looking = true;
        assertShadeMatchesNative("driver reversing while looking manually", frame, player, VisionShade.DARKEN);
        player.looking = false;
        speed.setFloat(player.vehicle, -1.0f);
        assertShadeMatchesNative("driver at the reverse speed threshold", frame, player, VisionShade.DARKEN);
        speed.setFloat(player.vehicle, 10.0f);
        assertShadeMatchesNative("driver moving forward", frame, player, VisionShade.DARKEN);
        speed.setFloat(player.vehicle, -10.0f);
        seats.set(player.vehicle, new BaseVehicle.Passenger[] {null, driver});
        assertShadeMatchesNative("passenger in a reversing car", frame, player, VisionShade.DARKEN);
        System.out.println("PASS outside-field-of-view shading matches native lighting in seven driving scenarios");
    }

    private static void assertShadeMatchesNative(String scenario, Frame frame, IsoPlayer player, int mode) {
        nativeHeading = Double.NaN;
        LightingJNI.updatePlayer(0);
        if (!Double.isFinite(nativeHeading)) {
            throw new AssertionError("No direction reached native lighting: " + scenario);
        }
        VisionSystem.coneResult(player, nativeCone, nativeCone);
        VisionSystem.capture(frame, player);
        shadeMode = Float.NaN;
        shadeHeading = Float.NaN;
        shadeHalfAngle = Float.NaN;
        VisionShade.configure(mode, 100);
        VisionShade.uniforms(null);
        if (shadeMode != mode) {
            throw new AssertionError("Outside-field-of-view shading was not enabled: " + scenario);
        }
        double delta = Math.toDegrees(Math.IEEEremainder(shadeHeading - nativeHeading, 2 * Math.PI));
        if (!(Math.abs(delta) < 0.01)) {
            throw new AssertionError(scenario + ": shade differs from native heading by " + delta + " degrees");
        }
        double expectedHalfAngle = Math.toRadians(90 * (1 + nativeCone));
        if (!(Math.abs(shadeHalfAngle - expectedHalfAngle) < 0.0001)) {
            throw new AssertionError("Outside-field-of-view shading changed the native aperture: " + scenario);
        }
        VisionSystem.Visual guide = VisionSystem.indicatorState(frame.scene);
        if (guide == null || !(Math.abs(guide.heading() - player.getLookAngleRadians()) < 0.0001)) {
            throw new AssertionError("The separate vision guide no longer follows the character: " + scenario);
        }
        System.out.println("PASS outside shading: " + scenario);
    }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static final class TestPlayer extends IsoPlayer {
        Stats stats;
        Moodles moodles;
        BaseVehicle vehicle;
        boolean aiming;
        boolean looking;

        private TestPlayer() { super(null); }

        @Override public Stats getStats() { return stats; }
        @Override public Moodles getMoodles() { return moodles; }
        @Override public BaseVehicle getVehicle() { return vehicle; }
        @Override public IsoGridSquare getSquare() { return null; }
        @Override public boolean isDead() { return false; }
        @Override public boolean isAiming() { return aiming; }
        @Override public boolean isLookingWhileInVehicle() { return looking; }
        @Override public boolean isGhostMode() { return false; }
        @Override public boolean isAlwaysDayCheat() { return false; }
        @Override public boolean hasTrait(CharacterTrait trait) { return false; }
        @Override public float getEffectiveFatigue() { return 0.0f; }
        @Override public float getDetectionRange() { return 2.0f; }
        @Override public float getLookAngleRadians() { return 0.4f; }
        @Override public float getWornItemsVisionMultiplier() { return 1.0f; }
    }
}
