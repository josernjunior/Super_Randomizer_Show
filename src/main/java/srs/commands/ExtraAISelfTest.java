package srs.commands;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import necesse.engine.network.server.Server;
import necesse.engine.registries.MobRegistry;
import necesse.entity.mobs.Mob;
import necesse.level.maps.Level;
import java.awt.Point;
import srs.ai.ExtraAIAssign;
import srs.ai.ExtraAICatalog;
import srs.core.MobPools;
import srs.core.MobPools.Pool;

/**
 * 1.3 - Extra AIs checks of {@code srs test}. One method per check; later tasks add theirs to {@link #run}.
 */
final class ExtraAISelfTest {

    private static final String[] MODES = {ExtraAICatalog.ENEMIES, ExtraAICatalog.NOBOSS, ExtraAICatalog.WITHNPCS};

    private ExtraAISelfTest() {
    }

    static void run(Server server, Level level, Point tile, Map<String, Integer> failures, Consumer<String> log) {
        try {
            testEligible(failures, log);
        } catch (Throwable t) {
            SelfTest.fail(failures, "xai-eligible", t);
        }
        try {
            testCompat(failures, log);
        } catch (Throwable t) {
            SelfTest.fail(failures, "xai-compat", t);
        }
        try {
            testEmpty(failures, log);
        } catch (Throwable t) {
            SelfTest.fail(failures, "xai-empty", t);
        }
        try {
            testDeterministic(failures, log);
        } catch (Throwable t) {
            SelfTest.fail(failures, "xai-deterministic", t);
        }
    }

    private static Set<String> all() {
        return new LinkedHashSet<String>(ExtraAICatalog.IDS);
    }

    private static Mob template(String id) {
        try {
            return MobRegistry.getMob(id, null);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String pick(String id, String mode, Set<String> enabled) {
        Mob m = template(id);
        return m == null ? null : ExtraAIAssign.pick(id, m, mode, enabled);
    }

    private static void check(Map<String, Integer> failures, boolean ok, String what) {
        if (!ok) failures.merge("xai: " + what, 1, Integer::sum);
    }

    private static void testEligible(Map<String, Integer> failures, Consumer<String> log) {
        Set<String> all = all();
        for (String id : new String[]{"evilsprotector", "sage"}) {
            check(failures, template(id) != null, id + " nao existe");
            check(failures, pick(id, "enemies", all) != null, id + " deveria receber em enemies");
            check(failures, pick(id, "withnpcs", all) != null, id + " deveria receber em withnpcs");
            check(failures, pick(id, "noboss", all) == null, id + " nao deveria receber em noboss");
        }
        for (String mode : MODES) check(failures, pick("zombie", mode, all) != null, "zombie deveria receber em " + mode);
        // A hostile outside the journal's hostile pool that isn't a raider
        String outside = null;
        for (necesse.engine.registries.ClassIDDataContainer<Mob> c : MobRegistry.getMobs()) {
            String id = c.getIDData().getStringID();
            Mob m = template(id);
            if (m == null || !m.isHostile || m.isBoss()) continue;
            if (MobPools.poolOf(id) == Pool.HOSTILE) continue;
            if (m instanceof necesse.entity.mobs.hostile.ItemAttackerRaiderMob || m.getClass().getSimpleName().endsWith("RaiderMob")) continue;
            if (ExtraAIAssign.kindOf(m) != ExtraAIAssign.Kind.HOSTILE) continue;
            outside = id;
            break;
        }
        if (outside != null) {
            log.accept("IAs extras: hostil fora do pool do diario e sem ser invasor: " + outside);
            check(failures, pick(outside, "noboss", all) == null, outside + " nao deveria receber em noboss");
        } else {
            log.accept("IAs extras: nenhum hostil fora do pool do diario para testar noboss");
        }
        for (String mode : new String[]{"enemies", "noboss"}) check(failures, pick("human", mode, all) == null, "human nao deveria receber em " + mode);
        check(failures, pick("human", "withnpcs", all) != null, "human deveria receber em withnpcs");
        for (String id : new String[]{"pestwardenbody", "mutanthydraneck", "sageandgrit", "returnportal"}) {
            check(failures, template(id) != null, id + " nao existe");
            for (String mode : MODES) check(failures, pick(id, mode, all) == null, id + " nao deveria receber em " + mode);
        }
        for (Pool pool : new Pool[]{Pool.CRITTER, Pool.ANIMAL}) {
            List<String> ids = MobPools.get(pool);
            if (ids.isEmpty()) continue;
            for (String mode : MODES) check(failures, pick(ids.get(0), mode, all) == null, ids.get(0) + " (" + pool + ") nao deveria receber em " + mode);
        }
    }

    private static void testCompat(Map<String, Integer> failures, Consumer<String> log) {
        Set<String> all = all();
        int incompatible = 0;
        List<String> list = new ArrayList<String>();
        for (necesse.engine.registries.ClassIDDataContainer<Mob> c : MobRegistry.getMobs()) list.add(c.getIDData().getStringID());
        check(failures, template("sandworm") != null && !ExtraAIAssign.movementCompatible(template("sandworm")), "sandworm (cabeca de verme) deveria ser incompativel");
        check(failures, template("mutanthydra") != null && !ExtraAIAssign.canMove(template("mutanthydra")), "mutanthydra nao deveria andar");
        for (String id : list) {
            Mob m = template(id);
            if (m == null || ExtraAIAssign.movementCompatible(m)) continue;
            incompatible++;
            for (String mode : MODES) {
                String ai = ExtraAIAssign.pick(id, m, mode, all);
                check(failures, ai == null || !ExtraAICatalog.MOVEMENT.contains(ai), id + " sem movimento recebeu " + ai + " em " + mode);
            }
        }
        log.accept("IAs extras: " + incompatible + " tipos sem IAs de movimento");
    }

    private static void testEmpty(Map<String, Integer> failures, Consumer<String> log) {
        Set<String> only = new LinkedHashSet<String>(Arrays.asList("quantumhopper"));
        String id = "mutanthydra";
        check(failures, pick(id, "enemies", only) == null, id + " so com quantumhopper deveria dar null");
        check(failures, pick("zombie", "enemies", only) != null, "zombie so com quantumhopper deveria receber");
        check(failures, pick("zombie", "enemies", new LinkedHashSet<String>()) == null, "lista vazia deveria dar null");
    }

    private static void testDeterministic(Map<String, Integer> failures, Consumer<String> log) {
        Set<String> all = all();
        for (String mode : MODES) {
            Map<String, String> a = map(mode, all);
            Map<String, String> b = map(mode, all);
            check(failures, a.equals(b), "pick deu mapas diferentes em " + mode);
            log.accept("IAs extras: " + a.size() + " tipos com IA no modo " + mode + ", assinatura " + Integer.toHexString(a.toString().hashCode()));
        }
    }

    private static Map<String, String> map(String mode, Set<String> enabled) {
        Map<String, String> out = new TreeMap<String, String>();
        for (necesse.engine.registries.ClassIDDataContainer<Mob> c : MobRegistry.getMobs()) {
            String id = c.getIDData().getStringID();
            String ai = pick(id, mode, enabled);
            if (ai != null) out.put(id, ai);
        }
        return out;
    }
}
