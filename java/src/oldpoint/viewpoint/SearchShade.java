package oldpoint.viewpoint;

import java.lang.reflect.Field;
import viewpoint.platform.GlProgram;
import viewpoint.render.FrameContext;
import viewpoint.render.SceneData;
import viewpoint.render.WorldRenderer;
import zombie.characters.IsoPlayer;

/**
 * Vanilla's search (foraging) mode effect in the overhead view. Vanilla blurs, desaturates and darkens the screen
 * outside the search radius (screen.frag, searchCircle). Viewpoint turns that screen effect off in its views, so
 * overhead there was no sign search mode was on. This draws the same effect in the post pass, around the player.
 */
public final class SearchShade {
    private static final String MARK = "uOPSearch";
    private static final String COLOR_READ = "vec3 color = texture(uColor, vUv).rgb;";
    private static final String DATA =
            """
        uniform vec4 uOPSearch;
        uniform vec4 uOPSearchCentre;
        float oldPointSearchCircle(vec2 uv) {
          if (uOPSearch.w <= 0.0) return 0.0;
          float depth = texture(uDepth, uv).r;
          // Sky lies outside any circle; vanilla shades the whole screen beyond the radius.
          if (depth >= 1.0) return uOPSearch.w;
          float d = length((scenePos(uv, depth) - uOPSearchCentre.xyz).xz);
          // Vanilla's gradient is two tiles wide, centred on the radius.
          return smoothstep(max(0.0, uOPSearch.x - 1.0), uOPSearch.x + 1.0, d) * uOPSearch.w;
        }
        vec3 oldPointSearchColor(vec2 uv) {
          vec3 c = texture(uColor, uv).rgb;
          float a = oldPointSearchCircle(uv) * uOPSearchCentre.w;
          if (a <= 0.0) return c;
          // Vanilla's blur: 16 directions, 3 steps, 12 pixels.
          vec2 rad = 12.0 / vec2(textureSize(uColor, 0));
          vec3 b = c;
          for (float d = 0.0; d < 6.28318530718; d += 6.28318530718 / 16.0) {
            for (float i = 1.0 / 3.0; i <= 1.01; i += 1.0 / 3.0) {
              b += texture(uColor, uv + vec2(cos(d), sin(d)) * rad * i).rgb;
            }
          }
          b /= 3.0 * 17.0;
          return mix(c, b, a);
        }
        void main() {
          oldPointPostMain();
          float a = oldPointSearchCircle(vUv);
          if (a <= 0.0) return;
          vec3 c = fragColor.rgb;
          float l = dot(c, vec3(0.299, 0.587, 0.114));
          c = mix(c, vec3(l), a * uOPSearch.z);
          fragColor.rgb = c * (1.0 - uOPSearch.y * a);
        }
        """;
    /** Vanilla's search overlay fades in and out over about this long. */
    private static final float FADE_SECONDS = 0.5f;

    private static volatile boolean searching;
    private static volatile float radius, darkness, desaturation, blur;
    private static float fade;
    private static long fadeAt;
    private static Field frameField;
    private static boolean failed, reported;

    private SearchShade() {}

    /** Search mode state from ISSearchManager, sent from Lua each tick while overhead. */
    public static void setSearch(boolean on, double tiles, double dark, double desat, double blurAmount) {
        searching = on;
        radius = (float) Math.max(0, tiles);
        darkness = clamp(dark);
        desaturation = clamp(desat);
        blur = clamp(blurAmount);
    }

    private static float clamp(double value) {
        return (float) Math.max(0, Math.min(1, value));
    }

    /** Wrap each post pass: blur the colour it reads, then desaturate and darken its output. */
    public static String shader(String path, String source) {
        if (source == null || !path.equals("post.frag") || source.contains(MARK)) {
            return source;
        }
        int main = source.indexOf("void main()");
        if (main < 0
                || !source.contains("out vec4 fragColor;")
                || !source.contains("#include \"lib/camera.glsl\"")
                || !source.contains("uniform sampler2D uColor;")
                || !source.contains("uDepth")
                || !source.contains("vUv")) {
            report("post pass layout not recognised; overhead search mode effect unavailable");
            return source;
        }
        String body = source.substring(main).replaceFirst("void main\\(\\)", "void oldPointPostMain()");
        // Blur where the pass reads the scene, as vanilla blurs before desaturating and darkening. Packs that
        // read the colour another way still get the desaturation and darkening.
        body = body.replace(COLOR_READ, "vec3 color = oldPointSearchColor(vUv);");
        report("overhead search mode effect attached");
        return source.substring(0, main) + DATA.replace("void main() {", "void oldPointPostMain();\nvoid main() {")
                + "\n" + body;
    }

    public static void uniforms(Object value) {
        GlProgram program = (GlProgram) value;
        if (!program.has(MARK)) {
            return;
        }
        float amount = fade();
        SceneData scene = amount <= 0 || failed ? null : scene();
        IsoPlayer player = IsoPlayer.getInstance();
        if (scene == null || player == null) {
            program.set(MARK, 0f, 0f, 0f, 0f);
            return;
        }
        program.set(MARK, radius, darkness, desaturation, amount);
        program.set(
                "uOPSearchCentre",
                (float) (-player.getX() - scene.originX),
                (float) (player.getZ() * 2.4494896 - scene.originY),
                (float) (-player.getY() - scene.originZ),
                blur);
    }

    private static float fade() {
        long now = System.nanoTime();
        float step = fadeAt == 0 ? 1 : (now - fadeAt) / 1e9f / FADE_SECONDS;
        fadeAt = now;
        boolean on = searching && CameraController.topDownActive();
        fade = Math.max(0, Math.min(1, fade + (on ? step : -step)));
        return fade;
    }

    private static SceneData scene() {
        try {
            if (frameField == null) {
                Field field = WorldRenderer.class.getDeclaredField("frame");
                field.setAccessible(true);
                frameField = field;
            }
            FrameContext frame = (FrameContext) frameField.get(null);
            return frame == null ? null : frame.scene;
        } catch (ReflectiveOperationException | RuntimeException error) {
            failed = true;
            System.out.println("[OldPoint] overhead search mode effect disabled: " + error);
            return null;
        }
    }

    private static void report(String message) {
        if (!reported) {
            reported = true;
            System.out.println("[OldPoint] " + message);
        }
    }
}
