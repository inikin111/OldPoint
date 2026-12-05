package oldpoint.viewpoint;

import java.nio.file.Files;
import java.nio.file.Path;
import se.krka.kahlua.j2se.J2SEPlatform;
import se.krka.kahlua.luaj.compiler.LuaCompiler;
import se.krka.kahlua.stdlib.BaseLib;
import se.krka.kahlua.stdlib.CoroutineLib;
import se.krka.kahlua.j2se.MathLib;
import se.krka.kahlua.stdlib.StringLib;
import se.krka.kahlua.stdlib.TableLib;
import se.krka.kahlua.vm.KahluaThread;

/** Executes the production Lua wrapper with VP callback fixtures in the game's actual Lua VM. */
public final class ControllerMenuLuaTest {
    public static void main(String[] args) throws Exception {
        var platform = J2SEPlatform.getInstance();
        var environment = platform.newTable();
        MathLib.register(platform, environment);
        BaseLib.register(environment);
        TableLib.register(platform, environment);
        CoroutineLib.register(platform, environment);
        StringLib.register(platform, environment);
        var thread = new KahluaThread(platform, environment);
        thread.debugOwnerThread = Thread.currentThread();
        for (String script : args) {
            var chunk = LuaCompiler.loadstring(Files.readString(Path.of(script)), script, environment);
            thread.call(chunk, new Object[0]);
        }
        System.out.println("PASS Lua: " + Path.of(args[args.length - 1]).getFileName());
    }
}
