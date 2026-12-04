package oldpoint.viewpoint;

import java.lang.reflect.Field;
import viewpoint.platform.GlProgram;
import viewpoint.render.FrameContext;
import viewpoint.render.SceneData;
import viewpoint.render.WorldRenderer;
import zombie.characters.IsoPlayer;

/**
 * Overhead shading of everything outside the player's field of view, applied in the lighting pass so the arc
 * indicator, outlines and UI stay untouched. Like vanilla, it also covers squares hidden behind walls (the
 * player's line of sight on its own level). Darken follows vanilla's dimming; grade desaturates and cools the
 * area like PZ optimisation mods do. The cone is the native viewing angle used for zombie visibility.
 */
public final class VisionShade {
    static final int OFF = 0, DARKEN = 1, GRADE = 2;
    private static final String MODE = "uOPVisionMode";
    private static final String DATA =
            """
        uniform float uOPVisionMode;
        uniform float uOPVisionStrength;
        uniform vec3 uOPVisionCentre;
        uniform vec2 uOPVisionHeading;
        uniform uvec4 uOPVisionBits[32];
        uniform vec4 uOPVisionGrid;
        uniform vec3 uOPVisionOrigin;
        uniform vec4 uOPSearch;
        uniform vec3 uOPSearchCentre;
        float oldPointSeen(vec2 c) {
          if (c.x < 0.0 || c.y < 0.0 || c.x > 63.0 || c.y > 63.0) return 1.0;
          int i = int(c.y) * 64 + int(c.x);
          uint word = uOPVisionBits[i >> 7][(i >> 5) & 3];
          return float((word >> uint(i & 31)) & 1u);
        }
        float oldPointHidden(vec3 p) {
          if (uOPVisionGrid.z <= 0.0) return 0.0;
          // Back to game squares: render x and z are negated game x and y, storeys SQRT6 apart.
          vec2 game = -(p.xz + uOPVisionOrigin.xz);
          float level = floor((p.y + uOPVisionOrigin.y) / 2.4494896 + 0.02);
          if (abs(level - uOPVisionGrid.w) > 0.5) return 0.0;
          vec2 player = -(uOPVisionCentre.xz + uOPVisionOrigin.xz);
          vec2 toward = player - game;
          float far = length(toward);
          // Step a little toward the player so a wall's face reads the square in front of it.
          if (far > 0.001) game += toward / far * min(0.35, far);
          // Blend the four nearest squares' centres for soft edges.
          vec2 g = game - uOPVisionGrid.xy - 0.5;
          vec2 b = floor(g);
          vec2 f = g - b;
          float seen = mix(
              mix(oldPointSeen(b), oldPointSeen(b + vec2(1.0, 0.0)), f.x),
              mix(oldPointSeen(b + vec2(0.0, 1.0)), oldPointSeen(b + vec2(1.0, 1.0)), f.x),
              f.y);
          return 1.0 - seen;
        }
        float oldPointOutsideView(vec3 p) {
          vec2 local = -(p - uOPVisionCentre).xz;
          float radius = length(local);
          // Vanilla keeps the squares right around the player in view.
          float near = 1.0 - smoothstep(0.9, 1.7, radius);
          float angle = atan(local.y, local.x) - uOPVisionHeading.x;
          angle = abs(atan(sin(angle), cos(angle)));
          float soft = 0.14;
          float outside = smoothstep(uOPVisionHeading.y - soft, uOPVisionHeading.y + soft, angle);
          if (uOPVisionHeading.y >= 3.1) outside = 0.0;
          return outside * (1.0 - near);
        }
        void oldPointSearch(vec3 p) {
          // Vanilla search mode: darken and desaturate beyond the search radius, with a gradient either side.
          float d = length((p - uOPSearchCentre).xz);
          float a = smoothstep(max(0.0, uOPSearch.x - 1.0), uOPSearch.x + 1.0, d) * uOPSearch.w;
          if (a <= 0.0) return;
          vec3 c = fragColor.rgb;
          float l = dot(c, vec3(0.299, 0.587, 0.114));
          c = mix(c, vec3(l), a * uOPSearch.z);
          fragColor.rgb = c * (1.0 - uOPSearch.y * a);
        }
        void main() {
          oldPointLightMain();
          bool opSearch = uOPSearch.w > 0.0;
          if (uOPVisionMode < 0.5 && !opSearch) return;
          float opDepth = texture(uDepth, vUv).r;
          if (opDepth >= 0.9999999) return;
          vec3 opPos = scenePos(vUv, opDepth);
          if (opSearch) oldPointSearch(opPos);
          if (uOPVisionMode < 0.5) return;
          float o = max(oldPointOutsideView(opPos), oldPointHidden(opPos)) * uOPVisionStrength;
          if (o <= 0.0) return;
          vec3 c = fragColor.rgb;
          if (uOPVisionMode < 1.5) {
            c *= 1.0 - 0.65 * o;
          } else {
            float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
            c = mix(c, l * vec3(0.74, 0.83, 1.0) * 0.75, o);
          }
          fragColor.rgb = c;
        }
        """;

    private static volatile int mode = OFF;
    private static volatile boolean searching;
    private static volatile float searchRadius, searchDarkness, searchDesaturation;
    /** Vanilla's search overlay fades in and out over about this long. */
    private static final float SEARCH_FADE_SECONDS = 0.5f;
    private static float searchFade;
    private static long searchFadeAt;
    private static volatile float strength = 0.7f;
    private static Field frameField;
    private static boolean failed, reported;

    private VisionShade() {}

    public static void configure(int value, double percent) {
        mode = Math.max(OFF, Math.min(GRADE, value));
        strength = (float) Math.max(0, Math.min(1, percent / 100.0));
    }

    /** Search (foraging) mode state from ISSearchManager, sent from Lua each tick while overhead. */
    public static void setSearch(boolean on, double radius, double darkness, double desaturation) {
        searching = on;
        searchRadius = (float) Math.max(0, radius);
        searchDarkness = (float) Math.max(0, Math.min(1, darkness));
        searchDesaturation = (float) Math.max(0, Math.min(1, desaturation));
    }

    private static float searchFade() {
        long now = System.nanoTime();
        float step = searchFadeAt == 0 ? 1 : (now - searchFadeAt) / 1e9f / SEARCH_FADE_SECONDS;
        searchFadeAt = now;
        boolean on = searching && CameraController.topDownActive();
        searchFade = Math.max(0, Math.min(1, searchFade + (on ? step : -step)));
        return searchFade;
    }

    private static void searchUniforms(GlProgram program, SceneData scene) {
        float fade = searchFade();
        IsoPlayer player = IsoPlayer.getInstance();
        if (fade <= 0 || scene == null || player == null) {
            program.set("uOPSearch", 0f, 0f, 0f, 0f);
            return;
        }
        program.set("uOPSearch", searchRadius, searchDarkness, searchDesaturation, fade);
        program.set(
                "uOPSearchCentre",
                (float) (-player.getX() - scene.originX),
                (float) (player.getZ() * 2.4494896 - scene.originY),
                (float) (-player.getY() - scene.originZ));
    }

    /** Wrap each light pass (base and shader packs) so the shading runs after its own output. */
    public static String shader(String path, String source) {
        if (source == null || !path.equals("light.frag") || source.contains(MODE)) {
            return source;
        }
        int main = source.indexOf("void main()");
        if (main < 0
                || !source.contains("out vec4 fragColor;")
                || !source.contains("scenePos(")
                || !source.contains("uDepth")
                || !source.contains("vUv")) {
            report("light pass layout not recognised; outside-view shading unavailable");
            return source;
        }
        String body = source.substring(main).replaceFirst("void main\\(\\)", "void oldPointLightMain()");
        report("outside-view shading attached");
        return source.substring(0, main) + body + "\n" + DATA;
    }

    public static void uniforms(Object value) {
        GlProgram program = (GlProgram) value;
        if (!program.has(MODE)) {
            return;
        }
        SceneData frameScene = failed ? null : scene();
        searchUniforms(program, frameScene);
        SceneData scene = mode == OFF ? null : frameScene;
        VisionSystem.Visual v = scene == null ? null : VisionSystem.visual(scene);
        if (v == null) {
            program.set(MODE, 0f);
            return;
        }
        program.set(MODE, (float) mode);
        program.set("uOPVisionStrength", strength);
        program.set(
                "uOPVisionCentre",
                (float) (-v.x() - scene.originX),
                (float) (v.z() * 2.4494896 - scene.originY),
                (float) (-v.y() - scene.originZ));
        program.set("uOPVisionHeading", v.shadeHeading(), (float) Math.toRadians(v.degrees()) * 0.5f);
        program.set("uOPVisionOrigin", (float) scene.originX, (float) scene.originY, (float) scene.originZ);
        VisionSystem.LineOfSight sight = VisionSystem.sight(scene);
        if (sight == null || !SightBits.set(program, sight)) {
            program.set("uOPVisionGrid", 0f, 0f, 0f, 0f);
            return;
        }
        program.set(
                "uOPVisionGrid",
                (float) sight.x0(),
                (float) sight.y0(),
                (float) VisionSystem.SIGHT_SIZE,
                (float) sight.level());
    }

    private static SceneData scene() {
        try {
            FrameContext frame = frame();
            return frame == null ? null : frame.scene;
        } catch (ReflectiveOperationException | RuntimeException error) {
            failed = true;
            System.out.println("[OldPoint] outside-view shading disabled: " + error);
            return null;
        }
    }

    private static FrameContext frame() throws ReflectiveOperationException {
        if (frameField == null) {
            Field field = WorldRenderer.class.getDeclaredField("frame");
            field.setAccessible(true);
            frameField = field;
        }
        return (FrameContext) frameField.get(null);
    }

    private static void report(String message) {
        if (!reported) {
            reported = true;
            System.out.println("[OldPoint] " + message);
        }
    }
}
