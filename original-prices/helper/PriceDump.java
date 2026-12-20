package pricedump;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executor;

@net.neoforged.fml.common.Mod("pricedump")
public class PriceDump {
    public PriceDump() {
        Thread t = new Thread(PriceDump::run, "pricedump");
        t.setDaemon(true);
        t.start();
    }

    private static void log(String s) {
        System.out.println("[pricedump] " + s);
    }

    private static void run() {
        try {
            ClassLoader cl = PriceDump.class.getClassLoader();
            Method current = cl.loadClass("net.neoforged.neoforge.server.ServerLifecycleHooks").getMethod("getCurrentServer");
            Object server = null;
            for (int i = 0; i < 1200 && server == null; i++) {
                Thread.sleep(500);
                server = current.invoke(null);
            }
            if (server == null) {
                log("servidor não apareceu em 10 minutos");
                return;
            }
            Method running = server.getClass().getMethod("isRunning");
            for (int i = 0; i < 240; i++) {
                if (Boolean.TRUE.equals(running.invoke(server))) break;
                Thread.sleep(500);
            }
            Thread.sleep(15000);
            final Object srv = server;
            ((Executor) srv).execute(() -> dump(cl, srv));
        } catch (Throwable e) {
            e.printStackTrace();
        }
    }

    @SuppressWarnings("unchecked")
    private static void dump(ClassLoader cl, Object server) {
        try {
            Object level = server.getClass().getMethod("overworld").invoke(server);
            Class<?> levelCls = cl.loadClass("net.minecraft.world.level.Level");
            Class<?> values = cl.loadClass("net.execheinz.upgrader.value.ItemValues");
            long t0 = System.currentTimeMillis();
            Map<String, Double> prices = (Map<String, Double>) values.getMethod("basePrices", levelCls).invoke(null, level);
            log("preços calculados em " + (System.currentTimeMillis() - t0) + " ms: " + prices.size() + " itens");
            List<?> catalog = (List<?>) values.getMethod("catalog", levelCls).invoke(null, level);
            Class<?> ids = cl.loadClass("net.execheinz.upgrader.Ids");
            Class<?> itemCls = cl.loadClass("net.minecraft.world.item.Item");
            Method idOf = ids.getMethod("of", itemCls);
            List<String> inCatalog = new ArrayList<>();
            for (Object item : catalog) inCatalog.add((String) idOf.invoke(null, item));

            Path out = Path.of("pricedump-output");
            Files.createDirectories(out);
            StringBuilder all = new StringBuilder();
            for (Map.Entry<String, Double> e : new TreeMap<>(prices).entrySet()) {
                all.append(e.getKey()).append(": ").append(e.getValue()).append('\n');
            }
            write(out.resolve("prices.txt"), all.toString());
            write(out.resolve("catalog.txt"), String.join("\n", inCatalog) + "\n");
            List<String> blocked = new ArrayList<>();
            for (String id : new TreeMap<>(prices).keySet()) if (!inCatalog.contains(id)) blocked.add(id);
            write(out.resolve("blocked.txt"), String.join("\n", blocked) + "\n");
            log("gravado em " + out.toAbsolutePath() + " (" + inCatalog.size() + " no catálogo, " + blocked.size() + " bloqueados)");
        } catch (Throwable e) {
            e.printStackTrace();
        } finally {
            try {
                server.getClass().getMethod("halt", boolean.class).invoke(server, false);
            } catch (Throwable e) {
                System.exit(0);
            }
        }
    }

    private static void write(Path p, String s) throws IOException {
        Files.writeString(p, s, StandardCharsets.UTF_8);
    }
}
