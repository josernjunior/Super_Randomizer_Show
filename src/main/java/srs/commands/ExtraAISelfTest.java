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
import necesse.entity.mobs.GameDamage;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.MobWasHitEvent;
import necesse.entity.mobs.buffs.staticBuffs.Buff;
import necesse.level.maps.Level;
import java.awt.Point;
import srs.ai.ExtraAIAssign;
import srs.ai.ExtraAIBuffs;
import srs.ai.ExtraAICatalog;
import srs.ai.ExtraAIGroundFireEvent;
import srs.ai.ExtraAIRuntime;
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

    private static void testNineLives(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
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
                if (target == null) continue;
                check(failures, haste, "xai-hook: " + id + " achou alvo e nao ganhou pressa");
                return;
            } finally {
                removeAll(mob, human);
            }
        }
        check(failures, false, "xai-hook: nenhum mob de teste mirou o human");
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
        int tx = (int) (x / 32);
        int ty = (int) (y / 32);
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
                if (target == null) continue;
                check(failures, shots > 0, "xai-hook-spawn: " + id + " mirou e nao lancou projetil");
                return;
            } finally {
                removeOwnedProjectiles(level, mob);
                removeAll(mob, human);
            }
        }
        check(failures, false, "xai-hook-spawn: nenhum mob de teste mirou o human");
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
