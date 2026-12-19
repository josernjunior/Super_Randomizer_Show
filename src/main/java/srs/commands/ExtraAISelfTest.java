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
import necesse.engine.registries.BuffRegistry;
import necesse.engine.registries.DamageTypeRegistry;
import necesse.engine.registries.MobRegistry;
import necesse.engine.registries.ObjectLayerRegistry;
import necesse.engine.registries.ObjectRegistry;
import necesse.engine.registries.TileRegistry;
import necesse.entity.mobs.GameDamage;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.MobWasHitEvent;
import necesse.entity.mobs.ai.behaviourTree.AINode;
import necesse.entity.mobs.ai.behaviourTree.AINodeResult;
import necesse.entity.mobs.ai.behaviourTree.BehaviourTreeAI;
import necesse.entity.mobs.ai.behaviourTree.Blackboard;
import necesse.entity.mobs.ai.behaviourTree.trees.ItemAttackerChaserAINode;
import necesse.entity.mobs.ai.behaviourTree.util.AIMover;
import necesse.entity.mobs.friendly.human.HumanMob;
import necesse.entity.mobs.buffs.staticBuffs.Buff;
import necesse.entity.mobs.mobMovement.MobMovement;
import necesse.entity.mobs.mobMovement.MobMovementLevelPos;
import necesse.level.maps.Level;
import java.awt.Point;
import srs.ai.ExtraAIAssign;
import srs.ai.ExtraAIBuffs;
import srs.ai.ExtraAICatalog;
import srs.ai.ExtraAIGroundFireEvent;
import srs.ai.ExtraAIRuntime;
import srs.ai.Moves;
import srs.ai.State;
import srs.core.SRS;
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
        float x = tile.x * 32 + 16;
        float y = tile.y * 32 + 16;
        if (!SRS.settings().extraAI) {
            attempt(failures, "xai-off", () -> testOff(level, x, y, failures, log));
            return;
        }
        log.accept("IAs extras: xai-off so roda com extraAI = false");
        try {
            attempt(failures, "xai-stoneskin", () -> testStoneskin(level, x, y, failures, log));
            attempt(failures, "xai-lastgasp", () -> testLastGasp(level, x, y, failures, log));
            attempt(failures, "xai-littlevampire", () -> testLittleVampire(level, x, y, failures, log));
            attempt(failures, "xai-chillingtouch", () -> testChillingTouch(level, x, y, failures, log));
            attempt(failures, "xai-shyghost", () -> testShyGhost(level, x, y, failures, log));
            attempt(failures, "xai-hyperactive", () -> testHyperactive(level, x, y, failures, log));
            attempt(failures, "xai-porcupine", () -> testPorcupine(level, x, y, failures, log));
            attempt(failures, "xai-porcupine-npc", () -> testPorcupineNpc(level, x, y, failures, log));
            attempt(failures, "xai-porcupine-pair", () -> testPorcupinePair(level, x, y, failures, log));
            attempt(failures, "xai-stubbornmule", () -> testStubbornMule(level, x, y, failures, log));
            attempt(failures, "xai-ninelives", () -> testNineLives(level, x, y, failures, log));
            attempt(failures, "xai-error", () -> testError(level, x, y, failures, log));
            attempt(failures, "xai-hook", () -> testHook(level, x, y, failures, log));
            attempt(failures, "xai-pebbleshower", () -> testPebbleShower(level, x, y, failures, log));
            attempt(failures, "xai-furiousfan", () -> testFuriousFan(level, x, y, failures, log));
            attempt(failures, "xai-shortfuse", () -> testShortFuse(level, x, y, failures, log));
            attempt(failures, "xai-nurseoncall", () -> testNurseOnCall(level, x, y, failures, log));
            attempt(failures, "xai-warcry", () -> testWarCry(level, x, y, failures, log));
            attempt(failures, "xai-blazingtrail", () -> testBlazingTrail(level, x, y, failures, log));
            attempt(failures, "xai-npc-friendly", () -> testNpcFriendly(level, x, y, failures, log));
            attempt(failures, "xai-hook-spawn", () -> testHookSpawn(level, x, y, failures, log));
            // The snapshot is taken before any block changes, so the finally always puts back whatever was cleared
            Blocks arena = new Blocks(level, tile.x - 10, tile.y - 8, 24, 17);
            try {
                clearArena(level, arena, log);
                // On the cleared arena: in one world an object or water at the spawn kept every NPC type from aiming at the zombie
                attempt(failures, "xai-npc", () -> testNpc(level, x, y, failures, log));
                attempt(failures, "xai-quantumhopper", () -> testQuantumHopper(level, x, y, failures, log));
                attempt(failures, "xai-runawaybull", () -> testRunawayBull(level, x, y, failures, log));
                attempt(failures, "xai-strategiccoward", () -> testStrategicCoward(level, x, y, failures, log));
                attempt(failures, "xai-livingboomerang", () -> testLivingBoomerang(level, x, y, failures, log));
                attempt(failures, "xai-slipperydancer", () -> testSlipperyDancer(level, x, y, failures, log));
                attempt(failures, "xai-zigzag", () -> testZigzag(level, x, y, failures, log));
                attempt(failures, "xai-steadyorbit", () -> testOrbit(level, x, y, "steadyorbit", failures, log));
                attempt(failures, "xai-spiralorbit", () -> testOrbit(level, x, y, "spiralorbit", failures, log));
                attempt(failures, "xai-brainsucker", () -> testBrainSucker(level, x, y, failures, log));
                attempt(failures, "xai-hitandrun", () -> testHitAndRun(level, x, y, failures, log));
                attempt(failures, "xai-safe-move", () -> testSafeMove(level, tile, x, y, failures, log));
                attempt(failures, "xai-npc-idle", () -> testNpcIdle(level, x, y, failures, log));
                attempt(failures, "xai-practice", () -> testPractice(level, x, y, failures, log));
                attempt(failures, "xai-target-gone", () -> testTargetGone(level, x, y, failures, log));
                attempt(failures, "xai-brainsucker-stop", () -> testBrainSuckerStop(level, x, y, failures, log));
                attempt(failures, "xai-steer-packets", () -> testSteerPackets(level, x, y, failures, log));
            } finally {
                arena.restore(level);
            }
        } finally {
            ExtraAIRuntime.testThrow = false;
            ExtraAIRuntime.clearForced();
        }
    }

    private interface Check {
        void run() throws Exception;
    }

    private static void attempt(Map<String, Integer> failures, String name, Check check) {
        try {
            check.run();
        } catch (Throwable t) {
            SelfTest.fail(failures, name, t);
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
        // Bosses that are static or invulnerable until they wake still get an AI (boss fighters and real bosses are not judged by it)
        for (String id : new String[]{"reaper", "chieftain", "thecursedcrone", "corruptedreaper"}) {
            if (template(id) == null) {
                check(failures, false, id + " nao existe");
                continue;
            }
            check(failures, pick(id, "enemies", all) != null, id + " deveria receber em enemies");
            check(failures, pick(id, "withnpcs", all) != null, id + " deveria receber em withnpcs");
            check(failures, pick(id, "noboss", all) == null, id + " nao deveria receber em noboss");
        }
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

    // ===== Runtime (task 3): a test zombie with a forced AI and a human target on the spawn level =====

    private static Mob spawn(Level level, String id, float x, float y) {
        Mob mob = MobRegistry.getMob(id, level);
        if (mob == null) throw new IllegalStateException(id + " nao existe");
        level.entityManager.addMob(mob, x, y);
        return mob;
    }

    private static void removeAll(Mob... mobs) {
        for (Mob mob : mobs) {
            if (mob != null && !mob.removed()) mob.remove();
        }
    }

    /**
     * A real server hit of true damage (no armor, no crit) from attacker on victim. Static damage (the game's
     * staticdamage command) is on during the hit, also for what the extra AI hits back, since the game otherwise
     * varies every hit by +-20%.
     */
    private static MobWasHitEvent hit(Mob victim, Mob attacker, float damage) {
        boolean wasStatic = GameDamage.staticDamage;
        GameDamage.staticDamage = true;
        try {
            return victim.isServerHit(new GameDamage(DamageTypeRegistry.TRUE, damage), victim.x - attacker.x, victim.y - attacker.y, 0.0F, attacker);
        } finally {
            GameDamage.staticDamage = wasStatic;
        }
    }

    private static boolean has(Mob mob, Buff buff) {
        return buff != null && mob.buffManager.hasBuff(buff);
    }

    private static void testStoneskin(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "stoneskin");
            Buff resistance = BuffRegistry.getBuff("greaterresistancepotion");
            hit(zombie, human, 5);
            boolean first = has(zombie, resistance);
            zombie.buffManager.removeBuff(resistance, false);
            ExtraAIRuntime.tickWith(zombie, null);
            hit(zombie, human, 5);
            boolean second = has(zombie, resistance);
            log.accept("IAs extras: Pele de Pedra " + (first ? "ganhou" : "NAO ganhou") + " resistencia no acerto, "
                    + (second ? "RENOVOU" : "nao renovou") + " 1 tick depois");
            check(failures, first, "xai-stoneskin: sem resistencia depois do acerto");
            check(failures, !second, "xai-stoneskin: renovou durante a recarga");
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testLastGasp(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "lastgasp");
            MobWasHitEvent full = hit(human, zombie, 10);
            human.setHealth(human.getMaxHealth());
            zombie.setHealth(Math.max(1, Math.round(zombie.getMaxHealth() * 0.4F)));
            ExtraAIRuntime.tickWith(zombie, null);
            boolean idle = has(zombie, ExtraAIBuffs.LAST_GASP);
            ExtraAIRuntime.tickWith(zombie, human);
            boolean buff = has(zombie, ExtraAIBuffs.LAST_GASP);
            MobWasHitEvent low = hit(human, zombie, 10);
            int a = full == null ? -1 : full.damage;
            int b = low == null ? -1 : low.damage;
            log.accept("IAs extras: Ultimo Suspiro a 40%: sem alvo " + (idle ? "COM" : "sem") + " buff, com alvo " + (buff ? "com" : "SEM")
                    + " buff, golpe " + a + " -> " + b);
            check(failures, !idle, "xai-lastgasp: buff sem alvo");
            check(failures, buff, "xai-lastgasp: sem buff a 40% de vida com alvo");
            // Both hits are truncated to int by the game, so b - 1.3a stays within (-1, 1.3)
            check(failures, a > 0 && Math.abs(b - a * 1.3F) < 1.31F, "xai-lastgasp: golpe " + a + " virou " + b + ", esperado " + Math.round(a * 1.3F));
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testLittleVampire(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "littlevampire");
            zombie.setHealth(Math.max(1, zombie.getMaxHealth() / 2));
            int before = zombie.getHealth();
            MobWasHitEvent e = hit(human, zombie, 10);
            int d = e == null ? 0 : e.damage;
            int expected = Math.min(zombie.getMaxHealth(), before + Math.round(0.3F * d));
            log.accept("IAs extras: Vampirinho causou " + d + ", vida " + before + " -> " + zombie.getHealth() + " (esperado " + expected + ")");
            check(failures, d > 0 && zombie.getHealth() == expected, "xai-littlevampire: vida " + before + " -> " + zombie.getHealth() + ", esperado " + expected);
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testChillingTouch(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "chillingtouch");
            hit(human, zombie, 5);
            boolean slow = has(human, BuffRegistry.Debuffs.GENERIC_ICE_SLOW);
            log.accept("IAs extras: Toque Gelado " + (slow ? "deixou" : "NAO deixou") + " o alvo lento");
            check(failures, slow, "xai-chillingtouch: alvo sem lentidao");
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testShyGhost(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "shyghost");
            boolean before = zombie.canBeTargeted(human, null);
            hit(zombie, human, 5);
            zombie.buffManager.forceUpdateBuffs();
            boolean shy = has(zombie, ExtraAIBuffs.SHY);
            boolean targetable = zombie.canBeTargeted(human, null);
            log.accept("IAs extras: Fantasma Timido " + (shy ? "sumiu" : "NAO sumiu") + " no acerto, pode ser alvo antes " + before + ", depois " + targetable);
            check(failures, shy, "xai-shyghost: sem buff depois do acerto");
            check(failures, !targetable, "xai-shyghost: ainda pode ser alvo");
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testHyperactive(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "hyperactive");
            float speed = zombie.getSpeed();
            ExtraAIRuntime.tickWith(zombie, null);
            boolean idle = has(zombie, ExtraAIBuffs.HASTE);
            ExtraAIRuntime.tickWith(zombie, human);
            zombie.buffManager.forceUpdateBuffs();
            boolean fighting = has(zombie, ExtraAIBuffs.HASTE);
            float faster = zombie.getSpeed();
            log.accept("IAs extras: Hiperativo sem alvo " + (idle ? "COM" : "sem") + " buff, com alvo " + (fighting ? "com" : "SEM") + " buff, velocidade "
                    + speed + " -> " + faster);
            check(failures, !idle, "xai-hyperactive: buff sem alvo");
            check(failures, fighting && faster > speed, "xai-hyperactive: com alvo, buff " + fighting + ", velocidade " + speed + " -> " + faster);
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testPorcupine(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "porcupine");
            int before = human.getHealth();
            MobWasHitEvent e = hit(zombie, human, 20);
            int d = e == null ? 0 : e.damage;
            int lost = before - human.getHealth();
            int expected = Math.round(0.25F * d);
            log.accept("IAs extras: Porco-Espinho levou " + d + ", devolveu " + lost + " (esperado " + expected + ")");
            check(failures, d > 0 && Math.abs(lost - expected) <= 1, "xai-porcupine: devolveu " + lost + ", esperado " + expected);
        } finally {
            removeAll(zombie, human);
        }
    }

    /** A town NPC never hits back at someone the game wouldn't let it hit: here a friendly human hitting it in melee. */
    private static void testPorcupineNpc(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob npc = null;
        Mob friend = null;
        try {
            npc = spawn(level, "human", x, y);
            friend = spawn(level, "human", x + 64, y);
            ExtraAIRuntime.force(npc, "porcupine");
            boolean allowed = friend.canBeTargeted(npc, null);
            int before = friend.getHealth();
            MobWasHitEvent e = hit(npc, friend, 20);
            int d = e == null ? 0 : e.damage;
            int lost = before - friend.getHealth();
            log.accept("IAs extras: Porco-Espinho NPC levou " + d + " de outro human (o jogo deixa o NPC mirar nele: " + allowed + "), devolveu " + lost);
            check(failures, !allowed, "xai-porcupine-npc: o jogo deixa o NPC mirar no human amigo");
            check(failures, d > 0 && lost == 0, "xai-porcupine-npc: devolveu " + lost + " (golpe " + d + ")");
        } finally {
            removeAll(npc, friend);
        }
    }

    /**
     * Two Porcupines on opposite sides (a human hits a zombie; the game doesn't let a zombie hit another zombie, so
     * two zombies never hit back at all): the hit back must not bounce back again.
     */
    private static void testPorcupinePair(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) throws Exception {
        Mob a = null;
        Mob b = null;
        Mob other = null;
        try {
            a = spawn(level, "human", x, y);
            b = spawn(level, "zombie", x + 64, y);
            other = spawn(level, "zombie", x + 128, y);
            boolean zombies = other.canBeTargeted(b, null);
            ExtraAIRuntime.force(a, "porcupine");
            ExtraAIRuntime.force(b, "porcupine");
            // No hit cooldown on either, so only the reflecting flag can stop the hit back from bouncing again
            java.lang.reflect.Field cooldown = Mob.class.getDeclaredField("hitCooldown");
            cooldown.setAccessible(true);
            cooldown.setInt(a, 0);
            cooldown.setInt(b, 0);
            int aBefore = a.getHealth();
            int bBefore = b.getHealth();
            MobWasHitEvent e = hit(b, a, 20);
            int d = e == null ? 0 : e.damage;
            int aLost = aBefore - a.getHealth();
            int bLost = bBefore - b.getHealth();
            boolean couldBounce = b.canBeTargeted(a, null) && b.canBeHit(a);
            log.accept("IAs extras: dois Porco-Espinhos (human acerta zombie): o acertado perdeu " + bLost + " (golpe " + d + "), o atacante perdeu " + aLost
                    + "; o jogo deixaria o segundo reflexo: " + couldBounce + "; o jogo deixa zombie acertar zombie: " + zombies);
            check(failures, couldBounce, "xai-porcupine-pair: o jogo nao deixaria o segundo reflexo, o teste nao prova a flag");
            check(failures, d > 0 && bLost == d, "xai-porcupine-pair: o acertado perdeu " + bLost + ", golpe " + d);
            check(failures, aLost >= 1 && aLost <= Math.round(0.25F * d) + 1, "xai-porcupine-pair: o atacante perdeu " + aLost + ", golpe " + d);
        } finally {
            removeAll(a, b, other);
        }
    }

    /** The zombie first; with defense/knockback randomization in preswap mode it may already take no knockback. */
    private static final String[] KNOCKBACK_MOBS = {"zombie", "skeleton", "goblin", "human"};

    private static void testStubbornMule(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        for (String id : KNOCKBACK_MOBS) {
            Mob mob = null;
            try {
                mob = spawn(level, id, x, y);
                float before = mob.getKnockbackModifier();
                if (before == 0.0F) {
                    log.accept("IAs extras: Teimoso como Mula: " + id + " ja tem empurrao 0, outro mob");
                    continue;
                }
                ExtraAIRuntime.force(mob, "stubbornmule");
                float after = mob.getKnockbackModifier();
                log.accept("IAs extras: Teimoso como Mula em " + id + ": empurrao " + before + " -> " + after);
                check(failures, after == 0.0F, "xai-stubbornmule: empurrao de " + id + " " + after);
                return;
            } finally {
                removeAll(mob);
            }
        }
        check(failures, false, "xai-stubbornmule: nenhum mob de teste com empurrao");
    }

    private static void testNineLives(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) throws Exception {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "ninelives");
            int expected = 1 + Math.round(0.3F * zombie.getMaxHealth());
            hit(zombie, human, 100000);
            boolean alive = !zombie.removed();
            int health = zombie.getHealth();
            boolean invulnerable = has(zombie, BuffRegistry.INVULNERABLE_ACTIVE);
            zombie.buffManager.removeBuff(BuffRegistry.INVULNERABLE_ACTIVE, false);
            zombie.buffManager.forceUpdateBuffs();
            hit(zombie, human, 100000);
            boolean dead = zombie.removed();
            log.accept("IAs extras: Sete Vidas " + (alive ? "sobreviveu" : "MORREU") + " com " + health + " (esperado " + expected + "), invulneravel "
                    + invulnerable + ", segundo golpe " + (dead ? "matou" : "NAO matou"));
            check(failures, alive && Math.abs(health - expected) <= 1, "xai-ninelives: vivo " + alive + ", vida " + health + ", esperado " + expected);
            check(failures, invulnerable, "xai-ninelives: sem invulnerabilidade");
            check(failures, dead, "xai-ninelives: o segundo golpe letal nao matou");
        } finally {
            removeAll(zombie, human);
        }
        // A scripted death without attacker (an egg hatching, a portal closing): setHealth(0) kills it, nothing is spent
        Mob scripted = null;
        try {
            scripted = spawn(level, "zombie", x, y);
            ExtraAIRuntime.force(scripted, "ninelives");
            scripted.setHealth(0);
            boolean dead = scripted.removed();
            State s = ExtraAIRuntime.state(scripted);
            boolean spent = s != null && (s.used || s.pendingRevive);
            log.accept("IAs extras: Sete Vidas com setHealth(0) sem atacante: " + (dead ? "morreu" : "NAO morreu") + ", vida gasta " + spent);
            check(failures, dead && !spent, "xai-ninelives: setHealth(0) sem atacante: morreu " + dead + ", vida gasta " + spent);
        } finally {
            removeAll(scripted);
        }
        // A lethal health the game refuses (canTakeDamage false: a static mob) never arms the revive
        Mob still = null;
        Mob attacker = null;
        try {
            still = spawn(level, "zombie", x, y);
            attacker = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(still, "ninelives");
            java.lang.reflect.Field isStatic = Mob.class.getDeclaredField("isStatic");
            isStatic.setAccessible(true);
            int before = still.getHealth();
            isStatic.setBoolean(still, true);
            try {
                still.setHealthHidden(0, 0.0F, 0.0F, attacker);
            } finally {
                isStatic.setBoolean(still, false);
            }
            State s = ExtraAIRuntime.state(still);
            boolean spent = s != null && (s.used || s.pendingRevive);
            boolean same = !still.removed() && still.getHealth() == before;
            log.accept("IAs extras: Sete Vidas com vida letal recusada (mob estatico): vida igual " + same + ", vida gasta " + spent);
            check(failures, same && !spent, "xai-ninelives: vida letal recusada: vida igual " + same + ", vida gasta " + spent);
        } finally {
            removeAll(still, attacker);
        }
    }

    private static void testError(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob other = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            other = spawn(level, "zombie", x + 64, y);
            ExtraAIRuntime.force(zombie, "hyperactive");
            ExtraAIRuntime.force(other, "hyperactive");
            boolean warnedBefore = ExtraAIRuntime.wasWarned("hyperactive");
            int warnings = ExtraAIRuntime.warnings();
            boolean escaped = false;
            ExtraAIRuntime.testThrow = true;
            try {
                ExtraAIRuntime.tickWith(zombie, other);
                ExtraAIRuntime.tickWith(other, zombie);
            } catch (Throwable t) {
                escaped = true;
            } finally {
                ExtraAIRuntime.testThrow = false;
            }
            State s = ExtraAIRuntime.state(zombie);
            boolean disabled = s != null && s.disabled;
            int lines = ExtraAIRuntime.warnings() - warnings;
            boolean ticked = true;
            try {
                for (int t = 0; t < 3; t++) zombie.serverTick();
            } catch (Throwable t) {
                ticked = false;
                SelfTest.fail(failures, "xai-error serverTick", t);
            }
            log.accept("IAs extras: excecao de teste " + (escaped ? "ESCAPOU" : "contida") + ", IA " + (disabled ? "desligada" : "NAO desligada") + ", "
                    + lines + " linha(s) de aviso, serverTick " + (ticked ? "ok" : "com erro"));
            check(failures, !escaped, "xai-error: a excecao escapou");
            check(failures, disabled, "xai-error: IA nao foi desligada");
            check(failures, lines == (warnedBefore ? 0 : 1), "xai-error: " + lines + " linhas de aviso");
            check(failures, ticked, "xai-error: serverTick falhou");
        } finally {
            removeAll(zombie, other);
        }
    }

    /** The zombie first; if it never targets the human, the next hostile that does (logged). */
    private static final String[] HOOK_MOBS = {"zombie", "skeleton", "goblin", "frozendwarf"};

    private static void testHook(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        int cleared = clearHostiles(level, x, y, 800);
        StringBuilder why = new StringBuilder();
        for (String id : HOOK_MOBS) {
            Mob mob = null;
            Mob human = null;
            try {
                mob = MobRegistry.getMob(id, level);
                if (mob == null) continue;
                mob.canDespawn = false;
                level.entityManager.addMob(mob, x, y);
                human = spawn(level, "human", x + 128, y);
                ExtraAIRuntime.force(mob, "hyperactive");
                Mob target = null;
                for (int t = 0; t < 60 && !mob.removed(); t++) {
                    mob.serverTick();
                    if (target == null) target = mob.ai.blackboard.getObject(Mob.class, "currentTarget");
                }
                boolean haste = has(mob, ExtraAIBuffs.HASTE);
                log.accept("IAs extras: gancho com " + id + ": alvo " + (target == null ? "nenhum" : target.getStringID()) + ", "
                        + (haste ? "ganhou" : "NAO ganhou") + " pressa em 60 serverTicks");
                if (target == null) {
                    why.append(id).append(": ").append(around(level, human, mob)).append(" | ");
                    continue;
                }
                check(failures, haste, "xai-hook: " + id + " achou alvo e nao ganhou pressa");
                return;
            } finally {
                removeAll(mob, human);
            }
        }
        log.accept("IAs extras: xai-hook falhou, " + cleared + " hostis tirados antes: " + why);
        check(failures, false, "xai-hook: nenhum mob de teste mirou o human (" + why + ")");
    }


    // ===== Task 4: projectiles, events and allies =====

    private static int ownedProjectiles(Level level, Mob owner) {
        return (int) level.entityManager.projectiles.stream().filter(p -> p.getOwner() == owner).count();
    }

    private static List<necesse.entity.projectile.Projectile> ownedProjectileList(Level level, Mob owner) {
        List<necesse.entity.projectile.Projectile> out = new ArrayList<necesse.entity.projectile.Projectile>();
        level.entityManager.projectiles.stream().filter(p -> p.getOwner() == owner).forEach(out::add);
        return out;
    }

    private static void removeOwnedProjectiles(Level level, Mob owner) {
        for (necesse.entity.projectile.Projectile p : ownedProjectileList(level, owner)) p.remove();
    }

    private static <T extends necesse.entity.levelEvent.LevelEvent> List<T> events(Level level, Class<T> type) {
        List<T> out = new ArrayList<T>();
        level.entityManager.events.stream().filter(type::isInstance).forEach(e -> out.add(type.cast(e)));
        return out;
    }

    private static void testPebbleShower(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 128, y);
            ExtraAIRuntime.force(zombie, "pebbleshower");
            for (int t = 0; t < 60; t++) ExtraAIRuntime.tickWith(zombie, human);
            int one = ownedProjectiles(level, zombie);
            for (int t = 0; t < 60; t++) ExtraAIRuntime.tickWith(zombie, human);
            int two = ownedProjectiles(level, zombie);
            int idle = 0;
            Mob quiet = null;
            try {
                quiet = spawn(level, "zombie", x, y + 64);
                ExtraAIRuntime.force(quiet, "pebbleshower");
                for (int t = 0; t < 120; t++) ExtraAIRuntime.tickWith(quiet, null);
                idle = ownedProjectiles(level, quiet);
            } finally {
                removeOwnedProjectiles(level, quiet);
                removeAll(quiet);
            }
            log.accept("IAs extras: Chuva de Pedrinhas: " + one + " projetil aos 60 ticks, " + two + " aos 120, " + idle + " sem alvo");
            check(failures, one == 1, "xai-pebbleshower: " + one + " projeteis aos 60 ticks, esperado 1");
            check(failures, two == 2, "xai-pebbleshower: " + two + " projeteis aos 120 ticks, esperado 2");
            check(failures, idle == 0, "xai-pebbleshower: " + idle + " projeteis sem alvo");
        } finally {
            removeOwnedProjectiles(level, zombie);
            removeAll(zombie, human);
        }
    }

    private static void testFuriousFan(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 128, y);
            ExtraAIRuntime.force(zombie, "furiousfan");
            for (int t = 0; t < 100; t++) ExtraAIRuntime.tickWith(zombie, human);
            List<necesse.entity.projectile.Projectile> list = ownedProjectileList(level, zombie);
            Set<Integer> angles = new LinkedHashSet<Integer>();
            for (necesse.entity.projectile.Projectile p : list) angles.add(Math.round(p.getAngle() * 10.0F));
            log.accept("IAs extras: Leque Furioso: " + list.size() + " projeteis aos 100 ticks, " + angles.size() + " angulos distintos");
            check(failures, list.size() == 3, "xai-furiousfan: " + list.size() + " projeteis, esperado 3");
            check(failures, angles.size() == 3, "xai-furiousfan: " + angles.size() + " angulos distintos, esperado 3");
        } finally {
            removeOwnedProjectiles(level, zombie);
            removeAll(zombie, human);
        }
    }

    /** Runs a level event's ticks by hand until it ends (at most {@code max}); returns the ticks it took. */
    private static int runEvent(necesse.entity.levelEvent.LevelEvent event, int max) {
        int n = 0;
        while (!event.isOver() && n < max) {
            event.serverTick();
            n++;
        }
        return n;
    }

    private static void testShortFuse(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 32, y);
            ExtraAIRuntime.force(zombie, "shortfuse");
            int tx = zombie.getTileX();
            int ty = zombie.getTileY();
            List<Integer> before = new ArrayList<Integer>();
            for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) before.add(level.getTileID(tx + dx, ty + dy) * 100000 + level.getObjectID(tx + dx, ty + dy));
            int events = events(level, necesse.entity.levelEvent.explosionEvent.ExplosionEvent.class).size();
            int healthBefore = human.getHealth();
            hit(zombie, human, 100000);
            List<necesse.entity.levelEvent.explosionEvent.ExplosionEvent> now = events(level, necesse.entity.levelEvent.explosionEvent.ExplosionEvent.class);
            int created = now.size() - events;
            int ticks = 0;
            for (necesse.entity.levelEvent.explosionEvent.ExplosionEvent e : now) ticks += runEvent(e, 200);
            List<Integer> after = new ArrayList<Integer>();
            for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) after.add(level.getTileID(tx + dx, ty + dy) * 100000 + level.getObjectID(tx + dx, ty + dy));
            int lost = healthBefore - human.getHealth();
            log.accept("IAs extras: Pavio Curto: " + created + " explosao nova, o human ao lado perdeu " + lost + ", 5x5 " + (before.equals(after) ? "igual" : "MUDOU"));
            check(failures, zombie.removed(), "xai-shortfuse: o zombie nao morreu");
            check(failures, created == 1, "xai-shortfuse: " + created + " explosoes novas, esperado 1");
            check(failures, lost > 0, "xai-shortfuse: o human (alvo valido de um zombie) nao foi ferido");
            check(failures, before.equals(after), "xai-shortfuse: tiles ou objetos do 5x5 mudaram");
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testNurseOnCall(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob nurse = null;
        Mob ally = null;
        Mob human = null;
        try {
            nurse = spawn(level, "zombie", x, y);
            ally = spawn(level, "zombie", x + 64, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(nurse, "nurseoncall");
            int max = ally.getMaxHealth();
            ally.setHealth(max / 2);
            nurse.setHealth(nurse.getMaxHealth() / 2);
            human.setHealth(Math.max(1, human.getMaxHealth() / 2));
            int allyBefore = ally.getHealth();
            int selfBefore = nurse.getHealth();
            int humanBefore = human.getHealth();
            ExtraAIRuntime.tickWith(nurse, human);
            int gained = ally.getHealth() - allyBefore;
            int expected = Math.round(0.1F * max);
            log.accept("IAs extras: Enfermeira de Plantao: aliado " + allyBefore + " -> " + ally.getHealth() + " (esperado +" + expected + "), ela mesma "
                    + selfBefore + " -> " + nurse.getHealth() + ", o alvo " + humanBefore + " -> " + human.getHealth());
            check(failures, Math.abs(gained - expected) <= 1, "xai-nurseoncall: aliado ganhou " + gained + ", esperado " + expected);
            check(failures, nurse.getHealth() == selfBefore, "xai-nurseoncall: a enfermeira se curou");
            check(failures, human.getHealth() == humanBefore, "xai-nurseoncall: o alvo foi curado");
        } finally {
            removeAll(nurse, ally, human);
        }
    }

    private static void testWarCry(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob cryer = null;
        Mob ally = null;
        Mob human = null;
        try {
            cryer = spawn(level, "zombie", x, y);
            ally = spawn(level, "zombie", x + 64, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(cryer, "warcry");
            ExtraAIRuntime.tickWith(cryer, null);
            boolean idle = has(ally, ExtraAIBuffs.WAR_CRY);
            ExtraAIRuntime.tickWith(cryer, human);
            boolean allyBuff = has(ally, ExtraAIBuffs.WAR_CRY);
            boolean targetBuff = has(human, ExtraAIBuffs.WAR_CRY);
            log.accept("IAs extras: Grito de Guerra: sem alvo " + (idle ? "COM" : "sem") + " buff, aliado " + (allyBuff ? "com" : "SEM") + " buff, alvo " + (targetBuff ? "COM" : "sem") + " buff");
            check(failures, !idle, "xai-warcry: gritou sem alvo");
            check(failures, allyBuff, "xai-warcry: aliado sem buff");
            check(failures, !targetBuff, "xai-warcry: o alvo ganhou o buff");
        } finally {
            removeAll(cryer, ally, human);
        }
    }

    private static void testBlazingTrail(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        // Floor, not a cast: the surface spawn may be at negative coordinates
        int tx = (int) Math.floor(x / 32);
        int ty = (int) Math.floor(y / 32);
        if (hasEntity(level, tx, ty)) {
            log.accept("IAs extras: xai-blazingtrail pulado: o bloco do spawn tem uma entidade de objeto (bau?) e nao e mexido");
            return;
        }
        int objectBefore = level.getObjectID(tx, ty);
        try {
            level.setObject(tx, ty, necesse.engine.registries.ObjectRegistry.getObjectID("grass"));
            int grass = level.getObjectID(tx, ty);
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x, y + 8);
            ExtraAIRuntime.force(zombie, "blazingtrail");
            for (int t = 0; t < 20; t++) {
                zombie.dx = 1.0F;
                ExtraAIRuntime.tickWith(zombie, human);
            }
            List<ExtraAIGroundFireEvent> fires = events(level, ExtraAIGroundFireEvent.class);
            final Mob owner = zombie;
            int mine = (int) fires.stream().filter(f -> f.owner == owner).count();
            int created = mine;
            int healthBefore = human.getHealth();
            int worst = 0;
            for (ExtraAIGroundFireEvent f : fires) worst = Math.max(worst, runEvent(f, 200));
            int lost = healthBefore - human.getHealth();
            boolean objectKept = level.getObjectID(tx, ty) == grass;
            // Standing still: no new fire
            Mob still = null;
            int stillFires = 0;
            try {
                still = spawn(level, "zombie", x, y + 64);
                ExtraAIRuntime.force(still, "blazingtrail");
                int before = events(level, ExtraAIGroundFireEvent.class).size();
                for (int t = 0; t < 20; t++) {
                    still.dx = 0.0F;
                    still.dy = 0.0F;
                    ExtraAIRuntime.tickWith(still, human);
                }
                stillFires = events(level, ExtraAIGroundFireEvent.class).size() - before;
            } finally {
                for (ExtraAIGroundFireEvent f : events(level, ExtraAIGroundFireEvent.class)) f.over();
                removeAll(still);
            }
            log.accept("IAs extras: Rastro Flamejante: " + created + " fogos em 20 ticks andando, " + stillFires + " parado, o mais longo durou " + worst
                    + " ticks, o human embaixo perdeu " + lost + ", objeto " + (objectKept ? "ficou" : "SUMIU"));
            check(failures, created == 2, "xai-blazingtrail: " + created + " fogos, esperado 2");
            check(failures, stillFires == 0, "xai-blazingtrail: " + stillFires + " fogos parado");
            check(failures, worst <= 61, "xai-blazingtrail: o fogo durou " + worst + " ticks");
            check(failures, lost > 0, "xai-blazingtrail: o human (alvo valido de um zombie) nao foi ferido");
            check(failures, objectKept, "xai-blazingtrail: o objeto do bloco foi destruido");
        } finally {
            for (ExtraAIGroundFireEvent f : events(level, ExtraAIGroundFireEvent.class)) f.over();
            level.setObject(tx, ty, objectBefore);
            removeAll(zombie, human);
        }
    }

    /** Hostile mobs (never bosses) near the spot are removed, so a leftover one can't be the target of a test; returns how many. */
    private static int clearHostiles(Level level, float x, float y, int range) {
        List<Mob> found = new ArrayList<Mob>();
        level.entityManager.streamMobsAndPlayers(x, y, range)
                .filter(m -> !m.isPlayer && m.isHostile && !m.isBoss() && !m.removed()).forEach(found::add);
        for (Mob m : found) m.remove();
        return found.size();
    }

    /** What stood within 10 tiles of the human, to diagnose a test mob that never aimed at it. */
    private static String around(Level level, Mob human, Mob... testMobs) {
        StringBuilder sb = new StringBuilder("humano em " + Math.round(human.x) + "," + Math.round(human.y) + ";");
        for (Mob m : testMobs) if (m != null) sb.append(" distancia a ").append(m.getStringID()).append(" ").append(Math.round(m.getDistance(human))).append(";");
        sb.append(" mobs a menos de 10 blocos:");
        level.entityManager.streamMobsAndPlayers(human.x, human.y, 320).filter(m -> m != human && !m.removed())
                .forEach(m -> sb.append(" ").append(m.getStringID()).append(m.isHostile ? "(hostil)" : "").append("@").append(Math.round(m.getDistance(human))));
        return sb.toString();
    }

    /** Real ticks of a settler with Pebble Shower: it only ever aims at the hostile, hits it with its own AI's choice, and stops with none. */
    private static void testNpc(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        int cleared = clearHostiles(level, x, y, 800);
        String[] types = {"human", "guardhuman", "hunterhuman", "minerhuman"};
        boolean proved = false;
        StringBuilder tried = new StringBuilder();
        for (String type : types) {
            Mob npc = null;
            Mob zombie = null;
            Mob other = null;
            try {
                npc = spawn(level, type, x, y);
                zombie = spawn(level, "zombie", x + 160, y);
                zombie.canDespawn = false;
                other = spawn(level, "human", x - 96, y);
                ExtraAIRuntime.force(npc, "pebbleshower");
                Set<Object> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
                boolean badTarget = false;
                boolean aimedAtZombie = false;
                int projectiles = 0;
                int badDirection = 0;
                float worst = 0;
                for (int t = 0; t < 200; t++) {
                    npc.serverTick();
                    State s = ExtraAIRuntime.state(npc);
                    Mob last = s == null ? null : s.lastTarget();
                    if (last != null && !last.isHostile) badTarget = true;
                    if (last == zombie) aimedAtZombie = true;
                    for (necesse.entity.projectile.Projectile p : ownedProjectileList(level, npc)) {
                        if (!seen.add(p)) continue;
                        projectiles++;
                        double want = Math.atan2(zombie.y - npc.y, zombie.x - npc.x);
                        double got = Math.atan2(p.dy, p.dx);
                        double diff = Math.abs(Math.toDegrees(want - got)) % 360;
                        if (diff > 180) diff = 360 - diff;
                        worst = Math.max(worst, (float) diff);
                        if (diff > 30) badDirection++;
                    }
                }
                tried.append(type).append(aimedAtZombie ? " mirou" : " nao mirou").append("; ");
                if (!aimedAtZombie) continue;
                // The zombie leaves: nothing the NPC owns may appear at all
                removeOwnedProjectiles(level, npc);
                seen.clear();
                for (necesse.entity.projectile.Projectile p : ownedProjectileList(level, npc)) seen.add(p);
                zombie.remove();
                int after = 0;
                for (int t = 0; t < 200; t++) {
                    npc.serverTick();
                    for (necesse.entity.projectile.Projectile p : ownedProjectileList(level, npc)) if (seen.add(p)) after++;
                }
                log.accept("IAs extras: NPC (" + type + ") com Chuva de Pedrinhas em ticks reais: mirou o zombie, " + projectiles + " projeteis, "
                        + badDirection + " fora de 30 graus (pior " + Math.round(worst) + "), sem o zombie " + after + " projeteis novos, "
                        + cleared + " hostis tirados antes");
                check(failures, !badTarget, "xai-npc: o alvo da IA do NPC nao era hostil");
                check(failures, projectiles >= 1, "xai-npc: o NPC mirou o zombie e nao atirou");
                check(failures, badDirection == 0, "xai-npc: " + badDirection + " projeteis nao foram na direcao do zombie (pior " + Math.round(worst) + " graus)");
                check(failures, after == 0, "xai-npc: " + after + " projeteis novos sem o zombie");
                proved = true;
                break;
            } finally {
                removeOwnedProjectiles(level, npc);
                removeAll(npc, zombie, other);
            }
        }
        if (!proved) {
            log.accept("IAs extras: xai-npc: nenhum tipo de NPC mirou o zombie com a propria IA (" + tried + ")");
            check(failures, false, "xai-npc: nenhum NPC testado mirou o zombie com a propria IA: " + tried);
        }
    }

    /** A town NPC's explosion and fire never hurt another settler (the game's own side rules, through the event's owner). */
    private static void testNpcFriendly(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob a = null;
        Mob b = null;
        Mob c = null;
        Mob d = null;
        try {
            a = spawn(level, "human", x, y);
            b = spawn(level, "human", x + 24, y);
            ExtraAIRuntime.force(a, "shortfuse");
            int bBefore = b.getHealth();
            int events = events(level, necesse.entity.levelEvent.explosionEvent.ExplosionEvent.class).size();
            hit(a, b, 100000);
            List<necesse.entity.levelEvent.explosionEvent.ExplosionEvent> now = events(level, necesse.entity.levelEvent.explosionEvent.ExplosionEvent.class);
            int created = now.size() - events;
            for (necesse.entity.levelEvent.explosionEvent.ExplosionEvent e : now) runEvent(e, 200);
            int explosionLost = bBefore - b.getHealth();

            c = spawn(level, "human", x, y + 96);
            d = spawn(level, "human", x, y + 104);
            ExtraAIRuntime.force(c, "blazingtrail");
            ExtraAIRuntime.force(d, "stoneskin");
            int dBefore = d.getHealth();
            int firesBefore = events(level, ExtraAIGroundFireEvent.class).size();
            c.dx = 1.0F;
            ExtraAIRuntime.tickWith(c, d);
            List<ExtraAIGroundFireEvent> fires = events(level, ExtraAIGroundFireEvent.class);
            List<ExtraAIGroundFireEvent> fresh = fires.subList(firesBefore, fires.size());
            for (ExtraAIGroundFireEvent f : fresh) runEvent(f, 200);
            int fireLost = dBefore - d.getHealth();
            log.accept("IAs extras: NPC amigavel: " + created + " explosao, o outro human perdeu " + explosionLost + " dela e " + fireLost + " do fogo (" + fresh.size() + " fogo novo)");
            check(failures, created == 1, "xai-npc-friendly: " + created + " explosoes novas, esperado 1 (o teste so prova algo com a explosao criada)");
            check(failures, !fresh.isEmpty(), "xai-npc-friendly: o Rastro Flamejante nao criou fogo");
            check(failures, explosionLost == 0, "xai-npc-friendly: a explosao de um NPC feriu outro NPC (" + explosionLost + ")");
            check(failures, fireLost == 0, "xai-npc-friendly: o fogo de um NPC feriu outro NPC (" + fireLost + ")");
        } finally {
            for (ExtraAIGroundFireEvent f : events(level, ExtraAIGroundFireEvent.class)) f.over();
            removeAll(a, b, c, d);
        }
    }

    private static void testHookSpawn(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        int cleared = clearHostiles(level, x, y, 800);
        StringBuilder why = new StringBuilder();
        for (String id : HOOK_MOBS) {
            Mob mob = null;
            Mob human = null;
            try {
                mob = MobRegistry.getMob(id, level);
                if (mob == null) continue;
                mob.canDespawn = false;
                level.entityManager.addMob(mob, x, y);
                human = spawn(level, "human", x + 128, y);
                ExtraAIRuntime.force(mob, "pebbleshower");
                Mob target = null;
                int shots = 0;
                for (int t = 0; t < 120 && !mob.removed() && shots == 0; t++) {
                    mob.serverTick();
                    if (target == null) target = mob.ai.blackboard.getObject(Mob.class, "currentTarget");
                    shots = ownedProjectiles(level, mob);
                }
                log.accept("IAs extras: gancho com projetil, " + id + ": alvo " + (target == null ? "nenhum" : target.getStringID()) + ", " + shots + " projetil");
                if (target == null) {
                    why.append(id).append(": ").append(around(level, human, mob)).append(" | ");
                    continue;
                }
                check(failures, shots > 0, "xai-hook-spawn: " + id + " mirou e nao lancou projetil");
                return;
            } finally {
                removeOwnedProjectiles(level, mob);
                removeAll(mob, human);
            }
        }
        log.accept("IAs extras: xai-hook-spawn falhou, " + cleared + " hostis tirados antes: " + why);
        check(failures, false, "xai-hook-spawn: nenhum mob de teste mirou o human (" + why + ")");
    }

    // ===== Task 5: movement =====

    /** Tiles and objects (every layer, with rotation) of a rectangle of blocks, to put back after a test changed them. */
    private static final class Blocks {
        final int x0;
        final int y0;
        final int w;
        final int h;
        final int layers;
        final int[] tiles;
        final int[] objects;
        final byte[] rotations;

        Blocks(Level level, int x0, int y0, int w, int h) {
            this.x0 = x0;
            this.y0 = y0;
            this.w = w;
            this.h = h;
            this.layers = ObjectLayerRegistry.getTotalLayers();
            tiles = new int[w * h];
            objects = new int[w * h * layers];
            rotations = new byte[w * h * layers];
            for (int i = 0; i < w * h; i++) {
                int bx = x0 + i % w;
                int by = y0 + i / w;
                tiles[i] = level.getTileID(bx, by);
                for (int layer = 0; layer < layers; layer++) {
                    objects[i * layers + layer] = level.objectLayer.getObjectID(layer, bx, by);
                    rotations[i * layers + layer] = level.objectLayer.getObjectRotation(layer, bx, by);
                }
            }
        }

        void restore(Level level) {
            for (int i = 0; i < w * h; i++) {
                int bx = x0 + i % w;
                int by = y0 + i / w;
                if (level.getTileID(bx, by) != tiles[i]) level.setTile(bx, by, tiles[i]);
                for (int layer = 0; layer < layers; layer++) {
                    if (level.objectLayer.getObjectID(layer, bx, by) != objects[i * layers + layer]) {
                        level.objectLayer.setObject(layer, bx, by, objects[i * layers + layer]);
                    }
                    level.objectLayer.setObjectRotation(layer, bx, by, rotations[i * layers + layer]);
                }
            }
        }
    }

    /** Sets the block's tile (if not -1) and its object on layer 0, with no object on the other layers. */
    /**
     * Sets the block's tile (if not -1) and its object on layer 0, with no object on the other layers. A block with an
     * object entity (a chest and its items) is never touched: changing its object would delete the entity, and putting
     * the object back gives it an empty one. Returns false for such a block.
     */
    private static boolean put(Level level, int bx, int by, int tile, int object) {
        if (hasEntity(level, bx, by)) return false;
        if (tile >= 0) level.setTile(bx, by, tile);
        for (int layer = 0; layer < ObjectLayerRegistry.getTotalLayers(); layer++) level.objectLayer.setObject(layer, bx, by, layer == 0 ? object : 0);
        return true;
    }

    private static boolean hasEntity(Level level, int bx, int by) {
        return level.entityManager.getObjectEntity(bx, by) != null;
    }

    /** The first of the blocks that has an object entity, or null: a check that would change it is skipped. */
    private static Point withEntity(Level level, List<Point> blocks) {
        for (Point p : blocks) if (hasEntity(level, p.x, p.y)) return p;
        return null;
    }

    /**
     * Clears the blocks around the spawn the movement tests use (objects off, liquid turned into grass), so the
     * destinations they check are free whatever the world generated there. Blocks with an object entity (a chest) are
     * left alone ({@link #put}). {@code arena} holds the blocks as they were, taken before this changes any.
     */
    private static void clearArena(Level level, Blocks arena, Consumer<String> log) {
        int grass = TileRegistry.getTileID("grasstile");
        int kept = 0;
        for (int bx = arena.x0; bx < arena.x0 + arena.w; bx++) {
            for (int by = arena.y0; by < arena.y0 + arena.h; by++) {
                if (!put(level, bx, by, level.isLiquidTile(bx, by) ? grass : -1, 0)) kept++;
            }
        }
        log.accept("IAs extras: area dos testes de movimento limpa (" + arena.w + "x" + arena.h + ", " + kept + " blocos com entidade mantidos)");
    }

    /** A movement the extra AI never sets, standing for what the original AI set this tick. */
    private static MobMovementLevelPos original(Mob mob) {
        MobMovementLevelPos m = new MobMovementLevelPos(mob.x + 0.5F, mob.y + 0.5F);
        mob.setMovement(m);
        return m;
    }

    /** One AI tick after the "original AI" set its movement; returns the destination the extra AI overlaid, or null. */
    private static MobMovementLevelPos step(Mob mob, Mob target) {
        MobMovementLevelPos before = original(mob);
        ExtraAIRuntime.tickWith(mob, target);
        MobMovement now = mob.getCurrentMovement();
        return now instanceof MobMovementLevelPos && now != before ? (MobMovementLevelPos) now : null;
    }

    private static float dist(float x0, float y0, float x1, float y1) {
        return (float) Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0));
    }

    /** How far (px) the point goes along the line from (sx, sy) toward the target. */
    private static float along(float sx, float sy, Mob target, float px, float py) {
        float d = dist(sx, sy, target.x, target.y);
        return ((px - sx) * (target.x - sx) + (py - sy) * (target.y - sy)) / d;
    }

    /** The side (-1, 0, 1) of the point relative to the line from (sx, sy) to the target. */
    private static int sideOf(float sx, float sy, Mob target, float px, float py) {
        float cross = (target.x - sx) * (py - sy) - (target.y - sy) * (px - sx);
        return cross > 0.5F ? 1 : cross < -0.5F ? -1 : 0;
    }

    private static String pos(MobMovementLevelPos d) {
        return d == null ? "nenhum" : "(" + Math.round(d.levelX) + ", " + Math.round(d.levelY) + ")";
    }

    private static void testQuantumHopper(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "quantumhopper");
            float startSide = zombie.x - human.x;
            for (int t = 0; t < 120; t++) ExtraAIRuntime.tickWith(zombie, human);
            float d = zombie.getDistance(human);
            boolean opposite = (zombie.x - human.x) * startSide < 0;
            boolean free = Moves.free(zombie, zombie.x, zombie.y);
            log.accept("IAs extras: Saltitante Quantico em 120 ticks: a " + Math.round(d) + " px do alvo, " + (opposite ? "do outro lado" : "do MESMO lado")
                    + ", livre " + free);
            check(failures, d <= 64 && opposite && free, "xai-quantumhopper: a " + d + " px, outro lado " + opposite + ", livre " + free);
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testRunawayBull(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "runawaybull");
            MobMovementLevelPos first = step(zombie, human);
            boolean dash = has(zombie, ExtraAIBuffs.DASH);
            float beyond = first == null ? 0 : along(x, y, human, first.levelX, first.levelY);
            int charging = first == null ? 0 : 1;
            for (int t = 1; t < 20; t++) {
                if (step(zombie, human) != null) charging++;
            }
            boolean dashAfter = has(zombie, ExtraAIBuffs.DASH);
            log.accept("IAs extras: Touro Desgovernado: destino " + pos(first) + " " + Math.round(beyond) + " px na linha (alvo a 96), DASH " + dash + ", "
                    + charging + " ticks de investida, DASH depois " + dashAfter);
            check(failures, dash, "xai-runawaybull: sem DASH na investida");
            check(failures, first != null && beyond >= 96 + 64, "xai-runawaybull: destino " + pos(first) + " nao passa do alvo (" + beyond + " px)");
            check(failures, charging == 12, "xai-runawaybull: " + charging + " ticks de investida, esperado 12");
            check(failures, !dashAfter, "xai-runawaybull: DASH ficou depois da investida");
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testStrategicCoward(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "strategiccoward");
            MobMovementLevelPos healthy = step(zombie, human);
            int max = zombie.getMaxHealth();
            zombie.setHealth(Math.max(1, Math.round(max * 0.2F)));
            int before = zombie.getHealth();
            int away = 0;
            for (int t = 0; t < 80; t++) {
                MobMovementLevelPos d = step(zombie, human);
                if (d != null && dist(d.levelX, d.levelY, human.x, human.y) > zombie.getDistance(human) + 64) away++;
            }
            MobMovementLevelPos after = step(zombie, human);
            int gained = zombie.getHealth() - before;
            int expected = Math.round(0.08F * max);
            log.accept("IAs extras: Covarde Estrategico: com vida cheia destino " + pos(healthy) + ", a 20% " + away + " de 80 ticks fugindo, vida +"
                    + gained + " (esperado +" + expected + "), depois destino " + pos(after));
            check(failures, healthy == null, "xai-strategiccoward: fugiu com vida cheia");
            check(failures, away == 80, "xai-strategiccoward: " + away + " de 80 ticks fugindo");
            check(failures, Math.abs(gained - expected) <= 1, "xai-strategiccoward: vida +" + gained + ", esperado +" + expected);
            check(failures, after == null, "xai-strategiccoward: ainda fugindo depois de 80 ticks");
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testLivingBoomerang(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "livingboomerang");
            List<MobMovementLevelPos> dests = new ArrayList<MobMovementLevelPos>();
            boolean dashOut = false;
            boolean dashBack = false;
            for (int t = 0; t < 70; t++) {
                MobMovementLevelPos d = step(zombie, human);
                dests.add(d);
                if (t == 0) dashOut = has(zombie, ExtraAIBuffs.DASH);
                if (t == 30) dashBack = has(zombie, ExtraAIBuffs.DASH);
            }
            MobMovementLevelPos out = dests.get(0);
            float beyond = out == null ? 0 : along(x, y, human, out.levelX, out.levelY);
            int outTicks = 0;
            while (outTicks < dests.size() && out != null && dests.get(outTicks) != null && dests.get(outTicks).equals(out)) outTicks++;
            int backTicks = 0;
            while (outTicks + backTicks < dests.size() && dests.get(outTicks + backTicks) != null) backTicks++;
            int overlaid = 0;
            for (int i = outTicks + backTicks; i < dests.size(); i++) if (dests.get(i) != null) overlaid++;
            log.accept("IAs extras: Bumerangue Vivo: ida para " + pos(out) + " (" + Math.round(beyond) + " px na linha, alvo a 96) por " + outTicks
                    + " ticks, DASH " + dashOut + ", volta por " + backTicks + " ticks (DASH " + dashBack + ", ultimo destino "
                    + pos(backTicks > 0 ? dests.get(outTicks + backTicks - 1) : null) + "), " + overlaid + " sobreposicoes depois");
            check(failures, out != null && beyond >= 96 + 64, "xai-livingboomerang: a ida " + pos(out) + " nao passa do alvo");
            check(failures, dashOut, "xai-livingboomerang: sem DASH na ida");
            check(failures, outTicks == 30, "xai-livingboomerang: ida por " + outTicks + " ticks (o mob nao anda no teste), esperado 30");
            check(failures, backTicks == 20, "xai-livingboomerang: volta por " + backTicks + " ticks, esperado 20");
            check(failures, !dashBack, "xai-livingboomerang: DASH na volta");
            check(failures, overlaid == 0, "xai-livingboomerang: " + overlaid + " sobreposicoes depois da volta");
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testSlipperyDancer(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "slipperydancer");
            hit(zombie, human, 1);
            float moved = zombie.getDistance(x, y);
            boolean free = Moves.free(zombie, zombie.x, zombie.y);
            float sideways = Math.abs(zombie.y - y);
            hit(zombie, human, 1);
            float again = dist(x, y, zombie.x, zombie.y);
            log.accept("IAs extras: Dancarino Esquivo: pulou " + Math.round(moved) + " px (" + Math.round(sideways) + " para o lado), livre " + free
                    + "; segundo acerto na recarga: a " + Math.round(again) + " px do inicio");
            check(failures, moved >= 40 && moved <= 56 && free, "xai-slipperydancer: pulou " + moved + " px, livre " + free);
            check(failures, sideways >= 40, "xai-slipperydancer: so " + sideways + " px para o lado");
            check(failures, Math.abs(again - moved) < 0.5F, "xai-slipperydancer: pulou de novo na recarga");
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testZigzag(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 200, y);
            ExtraAIRuntime.force(zombie, "zigzag");
            StringBuilder sides = new StringBuilder();
            int changes = 0;
            int firstChange = -1;
            int last = 0;
            int missing = 0;
            for (int t = 0; t < 20; t++) {
                MobMovementLevelPos d = step(zombie, human);
                int side = d == null ? 0 : sideOf(zombie.x, zombie.y, human, d.levelX, d.levelY);
                if (side == 0) missing++;
                sides.append(side > 0 ? '+' : side < 0 ? '-' : '0');
                if (t > 0 && side != last) {
                    changes++;
                    if (firstChange < 0) firstChange = t;
                }
                last = side;
            }
            log.accept("IAs extras: Zigue-Zague, lados em 20 ticks: " + sides);
            check(failures, missing == 0, "xai-zigzag: " + missing + " ticks sem destino de lado");
            check(failures, changes == 1 && firstChange == 10, "xai-zigzag: lados " + sides + ", esperado 10 de um e 10 do outro");
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testOrbit(Level level, float x, float y, String ai, Map<String, Integer> failures, Consumer<String> log) {
        boolean spiral = "spiralorbit".equals(ai);
        int orbit = spiral ? 100 : 80;
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 160, y);
            ExtraAIRuntime.force(zombie, ai);
            float first = -1;
            float lastRadius = -1;
            float worst = 0;
            int missing = 0;
            int rising = 0;
            for (int t = 0; t < orbit; t++) {
                MobMovementLevelPos d = step(zombie, human);
                if (d == null) {
                    missing++;
                    continue;
                }
                float r = dist(d.levelX, d.levelY, human.x, human.y);
                if (first < 0) first = r;
                if (spiral) {
                    if (lastRadius >= 0 && r > lastRadius + 0.5F) rising++;
                } else {
                    worst = Math.max(worst, Math.abs(r - 128));
                }
                lastRadius = r;
            }
            int overlaid = 0;
            for (int t = 0; t < 60; t++) if (step(zombie, human) != null) overlaid++;
            MobMovementLevelPos again = step(zombie, human);
            log.accept("IAs extras: " + ai + ": " + (orbit - missing) + " de " + orbit + " ticks orbitando, raio " + Math.round(first) + " -> "
                    + Math.round(lastRadius) + (spiral ? ", " + rising + " subidas" : ", maior erro " + worst) + "; " + overlaid
                    + " sobreposicoes nos 60 ticks seguintes, depois " + (again != null ? "orbita de novo" : "NAO orbita"));
            check(failures, missing == 0, "xai-" + ai + ": " + missing + " ticks sem destino na orbita");
            if (spiral) {
                check(failures, Math.abs(first - 192) <= 8 && Math.abs(lastRadius - 32) <= 8 && rising == 0,
                        "xai-spiralorbit: raio " + first + " -> " + lastRadius + ", " + rising + " subidas");
            } else {
                check(failures, worst <= 8, "xai-steadyorbit: raio fora de 128 +-8 (" + worst + ")");
            }
            check(failures, overlaid == 0, "xai-" + ai + ": " + overlaid + " sobreposicoes na pausa");
            check(failures, again != null, "xai-" + ai + ": nao voltou a orbitar depois da pausa");
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testBrainSucker(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 40, y);
            ExtraAIRuntime.force(zombie, "brainsucker");
            int before = human.getHealth();
            int followed = 0;
            for (int t = 1; t <= 80; t++) {
                // The target moves; the mob follows it
                human.setPos(x + 40 + ((t + 1) % 2) * 16, y, true);
                ExtraAIRuntime.tickWith(zombie, human);
                if (Math.abs(zombie.x - human.x) <= 8 && Math.abs(zombie.y - human.y) <= 8) followed++;
            }
            boolean slowed = has(human, BuffRegistry.Debuffs.GENERIC_ICE_SLOW);
            int lost = before - human.getHealth();
            human.setPos(x + 40 + 64, y, true);
            ExtraAIRuntime.tickWith(zombie, human);
            State s = ExtraAIRuntime.state(zombie);
            boolean released = s != null && !s.isAttached() && zombie.getDistance(human) > 8;
            boolean free = Moves.free(zombie, zombie.x, zombie.y);
            removeAll(zombie, human);

            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 40, y);
            ExtraAIRuntime.force(zombie, "brainsucker");
            ExtraAIRuntime.tickWith(zombie, human);
            s = ExtraAIRuntime.state(zombie);
            boolean attached = s != null && s.isAttached();
            hit(zombie, human, (float) Math.ceil(0.2F * zombie.getMaxHealth()) + 1);
            boolean hitReleased = s != null && !s.isAttached();
            log.accept("IAs extras: Sugador de Cerebros: grudado " + followed + " de 80 ticks, o alvo perdeu " + lost + ", lento " + slowed + ", tick 81 "
                    + (released ? "soltou" : "NAO soltou") + " (livre " + free + "); outro grudou " + attached + ", acerto de 20% "
                    + (hitReleased ? "soltou" : "NAO soltou"));
            check(failures, followed == 80, "xai-brainsucker: grudado " + followed + " de 80 ticks");
            check(failures, lost > 0, "xai-brainsucker: o alvo nao perdeu vida");
            check(failures, slowed, "xai-brainsucker: o alvo nao ficou lento");
            check(failures, released && free, "xai-brainsucker: no tick 81 soltou " + released + ", livre " + free);
            check(failures, attached && hitReleased, "xai-brainsucker: grudou " + attached + ", acerto de 20% soltou " + hitReleased);
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testHitAndRun(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 96, y);
            ExtraAIRuntime.force(zombie, "hitandrun");
            MobMovementLevelPos idle = step(zombie, human);
            hit(human, zombie, 1);
            int away = 0;
            for (int t = 0; t < 40; t++) {
                MobMovementLevelPos d = step(zombie, human);
                if (d != null && dist(d.levelX, d.levelY, human.x, human.y) > 128) away++;
            }
            MobMovementLevelPos after = step(zombie, human);
            log.accept("IAs extras: Bate e Corre: antes do acerto destino " + pos(idle) + ", " + away + " de 40 ticks fugindo, depois " + pos(after));
            check(failures, idle == null, "xai-hitandrun: fugiu sem acertar");
            check(failures, away == 40, "xai-hitandrun: " + away + " de 40 ticks fugindo");
            check(failures, after == null, "xai-hitandrun: ainda fugindo depois de 40 ticks");
        } finally {
            removeAll(zombie, human);
        }
    }

    /**
     * Walls, then water, on the blocks behind the target and on the mob's sides: the Quantum Hopper and the Slippery
     * Dancer have nowhere to go and stay where they are (never ending up where they don't fit).
     */
    private static void testSafeMove(Level level, Point tile, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Blocks saved = new Blocks(level, tile.x - 2, tile.y - 3, 10, 7);
        int wall = ObjectRegistry.getObjectID("stonewall");
        int water = TileRegistry.getTileID("watertile");
        try {
            for (int pass = 0; pass < 2; pass++) {
                String what = pass == 0 ? "parede" : "agua";
                List<Point> blocked = new ArrayList<Point>();
                for (int bx = tile.x + 4; bx <= tile.x + 6; bx++) for (int by = tile.y - 1; by <= tile.y + 1; by++) blocked.add(new Point(bx, by));
                for (int bx = tile.x - 1; bx <= tile.x + 1; bx++) {
                    for (int by : new int[]{tile.y - 2, tile.y - 1, tile.y + 1, tile.y + 2}) blocked.add(new Point(bx, by));
                }
                Point kept = withEntity(level, blocked);
                if (kept != null) {
                    log.accept("IAs extras: xai-safe-move pulado: o bloco " + kept.x + "," + kept.y + " tem uma entidade de objeto (bau?) e nao e mexido");
                    return;
                }
                for (Point p : blocked) put(level, p.x, p.y, pass == 0 ? -1 : water, pass == 0 ? wall : 0);
                for (String ai : new String[]{"quantumhopper", "slipperydancer"}) {
                    Mob zombie = null;
                    Mob human = null;
                    try {
                        zombie = spawn(level, "zombie", x, y);
                        human = spawn(level, "human", x + 96, y);
                        boolean startFree = Moves.free(zombie, x, y);
                        ExtraAIRuntime.force(zombie, ai);
                        if ("quantumhopper".equals(ai)) {
                            for (int t = 0; t < 60; t++) ExtraAIRuntime.tickWith(zombie, human);
                        } else {
                            hit(zombie, human, 1);
                        }
                        float moved = zombie.getDistance(x, y);
                        boolean free = Moves.free(zombie, zombie.x, zombie.y);
                        log.accept("IAs extras: " + ai + " com " + what + " atras do alvo e dos lados: moveu " + Math.round(moved) + " px, livre " + free
                                + " (no inicio " + startFree + ")");
                        check(failures, startFree, "xai-safe-move: " + ai + " com " + what + ": o mob ja comecou preso");
                        check(failures, moved < 1 && free, "xai-safe-move: " + ai + " com " + what + " moveu " + moved + " px, livre " + free);
                    } finally {
                        removeAll(zombie, human);
                    }
                }
                saved.restore(level);
            }
        } finally {
            saved.restore(level);
        }
    }

    private static Buff[] modBuffs() {
        return new Buff[]{ExtraAIBuffs.DASH, ExtraAIBuffs.HASTE, ExtraAIBuffs.LAST_GASP, ExtraAIBuffs.WAR_CRY, ExtraAIBuffs.SHY};
    }

    private static List<String> movementAIs() {
        List<String> out = new ArrayList<String>();
        for (String id : ExtraAICatalog.IDS) if (ExtraAICatalog.MOVEMENT.contains(id)) out.add(id);
        return out;
    }

    /** A town NPC with each movement AI and no combat target: 200 ticks change nothing. */
    private static void testNpcIdle(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        int changed = 0;
        for (String ai : movementAIs()) {
            Mob npc = null;
            try {
                npc = spawn(level, "human", x, y);
                ExtraAIRuntime.force(npc, ai);
                MobMovementLevelPos movement = original(npc);
                float px = npc.x;
                float py = npc.y;
                long projectiles = level.entityManager.projectiles.stream().count();
                long events = level.entityManager.events.stream().count();
                for (int t = 0; t < 200; t++) ExtraAIRuntime.tickWith(npc, null);
                List<String> buffs = new ArrayList<String>();
                for (Buff b : modBuffs()) if (has(npc, b)) buffs.add(b.getStringID());
                boolean same = npc.x == px && npc.y == py && npc.getCurrentMovement() == movement;
                boolean created = level.entityManager.projectiles.stream().count() != projectiles || level.entityManager.events.stream().count() != events;
                State s = ExtraAIRuntime.state(npc);
                boolean ok = same && buffs.isEmpty() && !created && s != null && !s.disabled;
                if (!ok) {
                    changed++;
                    log.accept("IAs extras: NPC parado com " + ai + ": posicao/movimento iguais " + same + ", buffs " + buffs + ", criou algo " + created);
                }
                check(failures, ok, "xai-npc-idle: " + ai + " mudou o NPC sem combate (igual " + same + ", buffs " + buffs + ", criou " + created + ")");
            } finally {
                removeAll(npc);
            }
        }
        log.accept("IAs extras: NPC sem combate com cada IA de movimento por 200 ticks: " + changed + " mudaram");
    }

    /** A tree that does nothing: the tick of a {@link BehaviourTreeAI} built on it only runs the hook. */
    private static final class IdleNode extends AINode<Mob> {
        @Override
        protected void onRootSet(AINode<Mob> root, Mob mob, Blackboard<Mob> blackboard) {
        }

        @Override
        public void init(Mob mob, Blackboard<Mob> blackboard) {
        }

        @Override
        public AINodeResult tick(Mob mob, Blackboard<Mob> blackboard) {
            return AINodeResult.SUCCESS;
        }
    }

    private static final String[] PRACTICE_AIS = {"pebbleshower", "hyperactive", "runawaybull"};

    /**
     * A settler practicing on a training dummy ticks a second BehaviourTreeAI of its own (PracticeOnDummyTileLevelJob)
     * whose target is the dummy. Ticked through such an AI (one doing nothing, then the job's own tree), a town NPC with
     * a forced AI creates nothing, keeps its movement and position, gets no mod buff and its AI counts no tick. The
     * hook's body run once with that blackboard does act, so the dummy would count as a target.
     */
    private static void testPractice(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        StringBuilder summary = new StringBuilder();
        for (String ai : PRACTICE_AIS) {
            Mob npc = null;
            Mob dummy = null;
            try {
                npc = spawn(level, "human", x, y);
                dummy = spawn(level, "trainingdummy", x + 96, y);
                ExtraAIRuntime.force(npc, ai);
                MobMovementLevelPos movement = original(npc);
                float px = npc.x;
                float py = npc.y;
                long projectiles = level.entityManager.projectiles.stream().count();
                long events = level.entityManager.events.stream().count();
                BehaviourTreeAI<Mob> practice = new BehaviourTreeAI<Mob>(npc, new IdleNode());
                for (int t = 0; t < 100; t++) {
                    practice.blackboard.put("currentTarget", dummy);
                    practice.tick();
                }
                List<String> buffs = new ArrayList<String>();
                for (Buff b : modBuffs()) if (has(npc, b)) buffs.add(b.getStringID());
                boolean same = npc.x == px && npc.y == py && npc.getCurrentMovement() == movement;
                boolean created = level.entityManager.projectiles.stream().count() != projectiles || level.entityManager.events.stream().count() != events;
                State s = ExtraAIRuntime.state(npc);
                int ticks = s == null ? -1 : s.ticks;
                check(failures, same && buffs.isEmpty() && !created && ticks == 0, "xai-practice: " + ai + " no treino: igual " + same + ", buffs " + buffs
                        + ", criou " + created + ", ticks da IA " + ticks);
                // Control: the hook's body with the practice blackboard (as before the fix) acts against the dummy
                ExtraAIRuntime.afterAITick(npc, practice.blackboard);
                boolean acted = (level.entityManager.projectiles.stream().count() != projectiles || level.entityManager.events.stream().count() != events)
                        || npc.getCurrentMovement() != movement;
                for (Buff b : modBuffs()) if (has(npc, b)) acted = true;
                int after = s == null ? -1 : s.ticks;
                check(failures, acted && after == 1, "xai-practice: " + ai + " com o alvo do treino no corpo do gancho: agiu " + acted + ", ticks " + after
                        + " (o teste nao prova nada)");
                summary.append(ai).append(": treino igual ").append(same).append(", buffs ").append(buffs).append(", criou ").append(created)
                        .append(", ticks ").append(ticks).append(", controle agiu ").append(acted).append("; ");
            } finally {
                removeOwnedProjectiles(level, npc);
                removeAll(npc, dummy);
            }
        }
        // The job's own tree (ItemAttackerChaserAINode, the settler's own weapon attacks): still no stone and no AI tick
        Mob npc = null;
        Mob dummy = null;
        try {
            npc = spawn(level, "human", x, y);
            dummy = spawn(level, "trainingdummy", x + 96, y);
            ExtraAIRuntime.force(npc, "pebbleshower");
            HumanMob human = (HumanMob) npc;
            BehaviourTreeAI<HumanMob> practice = new BehaviourTreeAI<HumanMob>(human, new ItemAttackerChaserAINode<HumanMob>(), new AIMover(HumanMob.humanPathIterations));
            for (int t = 0; t < 100; t++) {
                practice.blackboard.put("currentTarget", dummy);
                practice.tick();
            }
            final Mob owner = npc;
            long stones = level.entityManager.projectiles.stream().filter(p -> p.getOwner() == owner && "stone".equals(p.getStringID())).count();
            State s = ExtraAIRuntime.state(npc);
            int ticks = s == null ? -1 : s.ticks;
            summary.append("arvore do trabalho: ").append(stones).append(" pedras, ticks ").append(ticks);
            check(failures, stones == 0 && ticks == 0, "xai-practice: com a arvore do trabalho " + stones + " pedras, ticks da IA " + ticks);
        } finally {
            removeOwnedProjectiles(level, npc);
            removeAll(npc, dummy);
        }
        log.accept("IAs extras: NPC treinando no boneco: " + summary);
    }

    /** Each movement AI with its effect started, then the target removed: the effect ends, nothing throws, the mob fits. */
    private static void testTargetGone(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        int wall = ObjectRegistry.getObjectID("stonewall");
        StringBuilder summary = new StringBuilder();
        for (String ai : movementAIs()) {
            Mob mob = null;
            Mob target = null;
            Blocks walled = null;
            try {
                float distance = "brainsucker".equals(ai) ? 40 : "zigzag".equals(ai) ? 200 : ai.endsWith("orbit") ? 160 : 96;
                mob = spawn(level, "zombie", x, y);
                target = spawn(level, "human", x + distance, y);
                ExtraAIRuntime.force(mob, ai);
                if ("slipperydancer".equals(ai)) {
                    hit(mob, target, 1);
                } else {
                    if ("hitandrun".equals(ai)) hit(target, mob, 1);
                    if ("strategiccoward".equals(ai)) mob.setHealth(Math.max(1, Math.round(mob.getMaxHealth() * 0.2F)));
                    ExtraAIRuntime.tickWith(mob, target);
                }
                State s = ExtraAIRuntime.state(mob);
                boolean attached = s != null && s.isAttached();
                if ("brainsucker".equals(ai)) {
                    // A wall where the attached mob is: letting go there would leave it stuck
                    int bx = mob.getTileX();
                    int by = mob.getTileY();
                    walled = new Blocks(level, bx, by, 1, 1);
                    if (!put(level, bx, by, -1, wall)) log.accept("IAs extras: xai-target-gone: o bloco do Sugador tem uma entidade de objeto, sem parede");
                }
                target.remove();
                MobMovementLevelPos movement = original(mob);
                boolean escaped = false;
                for (int t = 0; t < 40; t++) {
                    try {
                        ExtraAIRuntime.tickWith(mob, null);
                    } catch (Throwable e) {
                        escaped = true;
                    }
                }
                boolean disabled = s != null && s.disabled;
                boolean dash = has(mob, ExtraAIBuffs.DASH);
                boolean free = Moves.free(mob, mob.x, mob.y);
                boolean overlay = mob.getCurrentMovement() != movement;
                boolean stillAttached = s != null && s.isAttached();
                summary.append(ai).append(disabled || escaped || dash || !free || overlay || stillAttached ? " FALHOU" : " ok").append(", ");
                if ("brainsucker".equals(ai)) {
                    log.accept("IAs extras: Sugador grudado " + attached + ", alvo removido com parede embaixo: soltou " + !stillAttached + ", a "
                            + Math.round(mob.getDistance(x, y)) + " px do inicio, livre " + free);
                    check(failures, attached, "xai-target-gone: o Sugador nao grudou");
                }
                check(failures, !escaped && !disabled, "xai-target-gone: " + ai + " lancou excecao");
                check(failures, !dash, "xai-target-gone: " + ai + " ficou com DASH");
                check(failures, free, "xai-target-gone: " + ai + " terminou onde nao cabe");
                check(failures, !overlay, "xai-target-gone: " + ai + " ainda sobrepoe o movimento");
                check(failures, !stillAttached, "xai-target-gone: " + ai + " ainda grudado");
            } finally {
                if (walled != null) walled.restore(level);
                removeAll(mob, target);
            }
        }
        log.accept("IAs extras: alvo removido no meio do efeito: " + summary);
    }

    /**
     * An attached Brain Sucker whose AI stops running lets go where it fits: (1) the AI throws (turned off for the mob)
     * with walls on the mob and on the spot it left, so it goes to the nearest free block; (2) a town NPC Sucker turns
     * hostile (it no longer acts) with a wall on the mob, through the real hook.
     */
    private static void testBrainSuckerStop(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        int wall = ObjectRegistry.getObjectID("stonewall");
        // 1: the AI throws while attached
        Mob zombie = null;
        Mob human = null;
        Blocks walled = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 40, y);
            ExtraAIRuntime.force(zombie, "brainsucker");
            ExtraAIRuntime.tickWith(zombie, human);
            State s = ExtraAIRuntime.state(zombie);
            boolean attached = s != null && s.isAttached();
            List<Point> blocks = new ArrayList<Point>();
            blocks.add(new Point(zombie.getTileX(), zombie.getTileY()));
            blocks.add(new Point((int) Math.floor(x / 32), (int) Math.floor(y / 32)));
            Point kept = withEntity(level, blocks);
            if (kept != null) {
                log.accept("IAs extras: xai-brainsucker-stop (excecao) pulado: o bloco " + kept.x + "," + kept.y + " tem uma entidade de objeto");
            } else {
                int minX = Math.min(blocks.get(0).x, blocks.get(1).x);
                int minY = Math.min(blocks.get(0).y, blocks.get(1).y);
                walled = new Blocks(level, minX, minY, Math.abs(blocks.get(0).x - blocks.get(1).x) + 1, Math.abs(blocks.get(0).y - blocks.get(1).y) + 1);
                for (Point p : blocks) put(level, p.x, p.y, -1, wall);
                boolean stuck = !Moves.free(zombie, zombie.x, zombie.y);
                ExtraAIRuntime.testThrow = true;
                try {
                    ExtraAIRuntime.tickWith(zombie, human);
                } finally {
                    ExtraAIRuntime.testThrow = false;
                }
                for (int t = 0; t < 3; t++) ExtraAIRuntime.tickWith(zombie, human);
                boolean disabled = s != null && s.disabled;
                boolean released = s != null && !s.isAttached();
                boolean free = Moves.free(zombie, zombie.x, zombie.y);
                log.accept("IAs extras: Sugador grudado " + attached + " (preso na parede " + stuck + "), IA desligada por excecao " + disabled + ": soltou "
                        + released + ", livre " + free + " a " + Math.round(zombie.getDistance(x, y)) + " px do inicio (inicio emparedado)");
                check(failures, attached && stuck, "xai-brainsucker-stop: grudou " + attached + ", preso " + stuck + " (o teste nao prova nada)");
                check(failures, disabled, "xai-brainsucker-stop: a IA nao foi desligada");
                check(failures, released && free, "xai-brainsucker-stop: com a IA desligada soltou " + released + ", livre " + free);
            }
        } finally {
            if (walled != null) walled.restore(level);
            removeAll(zombie, human);
        }
        // 2: a town NPC Sucker turns hostile while attached (it no longer acts), through the hook
        Mob npc = null;
        Mob enemy = null;
        walled = null;
        try {
            Mob template = template("human");
            boolean npcType = template != null && ExtraAIAssign.kindOf(template) == ExtraAIAssign.Kind.NPC;
            npc = spawn(level, "human", x, y);
            enemy = spawn(level, "zombie", x + 40, y);
            ExtraAIRuntime.force(npc, "brainsucker");
            ExtraAIRuntime.tickWith(npc, enemy);
            State s = ExtraAIRuntime.state(npc);
            boolean attached = s != null && s.isAttached();
            int bx = npc.getTileX();
            int by = npc.getTileY();
            if (hasEntity(level, bx, by)) {
                log.accept("IAs extras: xai-brainsucker-stop (NPC) pulado: o bloco " + bx + "," + by + " tem uma entidade de objeto");
                return;
            }
            walled = new Blocks(level, bx, by, 1, 1);
            put(level, bx, by, -1, wall);
            boolean stuck = !Moves.free(npc, npc.x, npc.y);
            npc.isHostile = true;
            try {
                ExtraAIRuntime.afterAITick(npc, null);
            } finally {
                npc.isHostile = false;
            }
            boolean released = s != null && !s.isAttached();
            boolean free = Moves.free(npc, npc.x, npc.y);
            log.accept("IAs extras: Sugador NPC (tipo NPC " + npcType + ") grudado " + attached + " (preso " + stuck + "), ficou hostil: soltou " + released
                    + ", livre " + free + " a " + Math.round(npc.getDistance(x, y)) + " px do inicio");
            check(failures, npcType && attached && stuck, "xai-brainsucker-stop: NPC " + npcType + ", grudou " + attached + ", preso " + stuck + " (o teste nao prova nada)");
            check(failures, released && free, "xai-brainsucker-stop: NPC hostil soltou " + released + ", livre " + free);
        } finally {
            if (walled != null) walled.restore(level);
            removeAll(npc, enemy);
        }
    }

    /**
     * A steady orbit through the hook's packet handling, the "original AI" rewriting the movement every tick like the
     * game's mover and the target walking 2 px a tick: a movement packet goes out about every 4 ticks, not every tick.
     */
    private static void testSteerPackets(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        Mob human = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            human = spawn(level, "human", x + 160, y);
            ExtraAIRuntime.force(zombie, "steadyorbit");
            final Mob mob = zombie;
            ExtraAIRuntime.packetDueForTest(mob, true);
            int sent = 0;
            int steered = 0;
            for (int t = 0; t < 80; t++) {
                human.setPos(x + 160, y + 2 * t, false);
                ExtraAIRuntime.hookTickForTest(mob, human, () -> mob.setMovement(new MobMovementLevelPos(mob.x + 0.5F, mob.y + 0.5F)));
                if (mob.getCurrentMovement() instanceof MobMovementLevelPos && ((MobMovementLevelPos) mob.getCurrentMovement()).levelX != mob.x + 0.5F) steered++;
                if (ExtraAIRuntime.packetDueForTest(mob, true)) sent++;
            }
            log.accept("IAs extras: orbita com o alvo andando: " + steered + " de 80 ticks sobrepostos, " + sent + " pacotes de movimento");
            check(failures, steered == 80, "xai-steer-packets: " + steered + " de 80 ticks sobrepostos");
            check(failures, sent >= 2 && sent <= 22, "xai-steer-packets: " + sent + " pacotes em 80 ticks, esperado cerca de 20");
        } finally {
            removeAll(zombie, human);
        }
    }

    private static void testOff(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        Mob zombie = null;
        try {
            zombie = spawn(level, "zombie", x, y);
            String type = ExtraAIAssign.typeAI(zombie);
            for (int t = 0; t < 5 && !zombie.removed(); t++) zombie.serverTick();
            boolean hasState = ExtraAIRuntime.state(zombie) != null;
            log.accept("IAs extras desligadas: zombie com IA " + type + ", " + (hasState ? "COM" : "sem") + " estado depois de 5 serverTicks");
            check(failures, type == null, "xai-off: zombie com IA " + type);
            check(failures, !hasState, "xai-off: zombie ganhou estado");
        } finally {
            removeAll(zombie);
        }
    }
}
