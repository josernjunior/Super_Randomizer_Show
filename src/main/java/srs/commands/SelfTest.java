package srs.commands;

import java.awt.Point;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import necesse.engine.events.loot.ObjectLootTableDropsEvent;
import necesse.engine.journal.JournalChallenge;
import necesse.engine.journal.MultiJournalChallenge;
import necesse.engine.localization.Localization;
import necesse.engine.network.server.Server;
import necesse.engine.network.server.ServerClient;
import necesse.engine.registries.BuffRegistry;
import necesse.engine.registries.ClassIDDataContainer;
import necesse.engine.registries.ItemRegistry;
import necesse.engine.registries.JournalChallengeRegistry;
import necesse.engine.registries.LevelJobRegistry;
import necesse.engine.registries.MobRegistry;
import necesse.engine.registries.ObjectRegistry;
import necesse.engine.registries.ProjectileRegistry;
import necesse.engine.save.levelData.LevelEventSave;
import necesse.engine.storyObjectives.objectives.bossObjectives.DefeatEvilsProtectorStoryObjective;
import necesse.engine.util.GameRandom;
import necesse.entity.levelEvent.LevelEvent;
import necesse.entity.levelEvent.mobAbilityLevelEvent.MobAbilityLevelEvent;
import necesse.entity.mobs.EquipmentBuffManager;
import necesse.entity.mobs.GameDamage;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.buffs.ActiveBuff;
import necesse.entity.mobs.buffs.BuffModifiers;
import necesse.entity.mobs.buffs.EquipmentActiveBuff;
import necesse.entity.mobs.buffs.staticBuffs.Buff;
import necesse.entity.mobs.buffs.staticBuffs.armorBuffs.ArmorBuff;
import necesse.entity.mobs.friendly.human.HumanMob;
import necesse.entity.mobs.friendly.human.humanShop.BuyingShopItem;
import necesse.entity.mobs.friendly.human.humanShop.HumanShop;
import necesse.entity.mobs.friendly.human.humanShop.SellingShopItem;
import necesse.entity.mobs.hostile.FurnaceGolemMob;
import necesse.entity.mobs.hostile.bosses.ChieftainMob;
import necesse.entity.mobs.hostile.pirates.PirateCaptainMob;
import necesse.entity.mobs.job.JobTypeHandler;
import necesse.entity.pickup.ItemPickupEntity;
import necesse.entity.projectile.Projectile;
import necesse.inventory.InventoryItem;
import necesse.inventory.item.Item;
import necesse.inventory.item.ItemStatTipList;
import necesse.inventory.item.armorItem.ArmorItem;
import necesse.inventory.item.armorItem.SetHelmetArmorItem;
import necesse.inventory.item.baitItem.BaitItem;
import necesse.inventory.item.matItem.FishItemInterface;
import necesse.inventory.item.placeableItem.consumableItem.spawnItems.ReaperSpawnItem;
import necesse.inventory.item.placeableItem.consumableItem.spawnItems.VoidWizardSpawnItem;
import necesse.inventory.item.placeableItem.fishingRodItem.FishingRodItem;
import necesse.inventory.lootTable.LootList;
import necesse.inventory.lootTable.LootTable;
import necesse.inventory.recipe.CanCraft;
import necesse.inventory.recipe.Recipe;
import necesse.inventory.recipe.Recipes;
import necesse.level.gameObject.ForestryJobObject;
import necesse.level.gameObject.GameObject;
import necesse.level.gameObject.RoyalEggObject;
import necesse.level.maps.levelData.jobs.PlantSaplingLevelJob;
import necesse.level.maps.Level;
import necesse.level.maps.LevelTile;
import necesse.level.maps.biomes.FishingLootTable;
import necesse.level.maps.biomes.FishingSpot;
import necesse.level.maps.biomes.MobChance;
import necesse.level.maps.biomes.MobSpawnTable;
import necesse.level.maps.levelData.settlementData.settler.personalities.PotionSellerSettlerPersonality;
import srs.core.MobPools;
import srs.core.SaveSlots;
import srs.core.MobPools.Pool;
import srs.SRSSettings;
import srs.core.Presets;
import srs.core.SRS;
import srs.core.SpawnOrder;
import srs.random.ArenaBossGuard;
import srs.random.BossStandIn;
import srs.random.DropRandomizer;
import srs.random.EnchantmentRandomizer;
import srs.random.EquipmentRandomizer;
import srs.random.FishingRandomizer;
import srs.random.WorldGenPools;
import srs.random.WorldGenRandomizer;
import srs.random.MobDamageRandomizer;
import srs.random.MobHealthRandomizer;
import srs.random.MobStatRandomizer;
import srs.random.MobSpawnRandomizer;
import srs.random.ProgressionDrops;
import srs.random.ProjectileRandomizer;
import srs.random.QuestRewardRandomizer;
import srs.random.RecipeRandomizer;
import srs.random.ShopRandomizer;
import srs.ui.MobChoices;

/**
 * /srs test - runs the randomized code paths on the server's spawn level and reports what failed.
 * Meant for diagnosing problems: it spawns and kills mobs, fires every projectile type, equips buffs on a test
 * NPC and builds armor tooltips, catching every exception.
 */
public final class SelfTest {

    private SelfTest() {
    }

    public static void run(Server server, Consumer<String> log) {
        if (server == null || server.world == null) {
            log.accept("Sem servidor/mundo carregado.");
            return;
        }
        Level level = server.world.getLevel(server.world.worldEntity.spawnLevelIdentifier);
        Point tile = server.world.worldEntity.spawnTile;
        if (level == null || tile == null) {
            log.accept("Nivel de spawn nao carregado.");
            return;
        }
        float x = tile.x * 32 + 16;
        float y = tile.y * 32 + 16;
        Map<String, Integer> failures = new TreeMap<>();

        // Tela: pre-definicoes (logica pura, sem interface)
        testPresets(failures, log);
        testSlots(failures, log);

        // 1 - natural spawn remapping goes through MobSpawnTable
        int spawnChecked = 0;
        int spawnRemapped = 0;
        int spawnWrong = 0;
        List<String> natural = new ArrayList<>(MobPools.get(Pool.HOSTILE));
        natural.addAll(MobPools.get(Pool.CRITTER));
        natural.addAll(MobPools.get(Pool.ANIMAL));
        for (String id : natural) {
            try {
                MobChance chance = new MobSpawnTable().add(1, id).getRandomMob(level, (ServerClient) null, tile, GameRandom.globalRandom, "srstest");
                Mob mob = chance.getMob(level, null, tile);
                spawnChecked++;
                String expected = MobSpawnRandomizer.getMapping(id);
                if (expected == null) expected = id;
                if (mob != null && !mob.getStringID().equals(id)) spawnRemapped++;
                if (mob == null || !mob.getStringID().equals(expected)) spawnWrong++;
            } catch (Throwable e) {
                fail(failures, "spawn " + id, e);
            }
        }
        log.accept("Spawn natural: " + spawnChecked + " testados, " + spawnRemapped + " trocados, " + spawnWrong + " diferentes do esperado");

        // 2 - kill every randomized mob and count the drops
        int killed = 0;
        int drops = 0;
        // Animals placed when the world was generated (shows whether sheep, cows... were swapped)
        Map<String, Integer> animals = new TreeMap<>();
        level.entityManager.mobs.stream().filter(m -> MobPools.poolOf(m.getStringID()) == Pool.ANIMAL)
                .forEach(m -> animals.merge(m.getStringID(), 1, Integer::sum));
        log.accept("Animais carregados no mundo: " + (animals.isEmpty() ? "nenhum perto do spawn" : animals.toString())
                + " | grupo de animais: " + MobPools.get(Pool.ANIMAL));

        List<String> killList = new ArrayList<>(MobPools.get(Pool.HOSTILE));
        killList.addAll(MobPools.get(Pool.BOSS));
        killList.addAll(MobPools.get(Pool.CRITTER));
        killList.addAll(MobPools.get(Pool.ANIMAL));
        for (String id : killList) {
            try {
                Mob mob = MobRegistry.getMob(MobRegistry.getMobID(id), level);
                if (mob == null) continue;
                level.entityManager.addMob(mob, x, y);
                int before = level.entityManager.pickups.count();
                mob.remove(0.0F, 0.0F, null, true);
                drops += Math.max(0, level.entityManager.pickups.count() - before);
                killed++;
            } catch (Throwable e) {
                fail(failures, "kill " + id, e);
            }
        }
        level.entityManager.pickups.stream().forEach(p -> p.remove());
        log.accept("Mortes: " + killed + " mobs mortos, " + drops + " drops gerados");

        // 1 - bosses spawned by code that casts them or leaves them waiting in an arena
        testBossStandIns(level, tile, x, y, failures, log);

        // 1.3/1.4 - every mob picked to drop the Deep Cave Ladder or Dragon Souls must drop it when killed
        for (Map.Entry<String, Set<String>> e : ProgressionDrops.droppers().entrySet()) {
            String item = e.getKey();
            List<String> missing = new ArrayList<>();
            for (String id : e.getValue()) {
                Set<Integer> before = mobIDs(level);
                try {
                    Mob mob = MobRegistry.getMob(MobRegistry.getMobID(id), level);
                    level.entityManager.addMob(mob, x, y);
                    long dropped = countPickups(level, item);
                    mob.remove(0.0F, 0.0F, null, true);
                    if (countPickups(level, item) <= dropped) missing.add(id);
                } catch (Throwable t) {
                    fail(failures, item + " de " + id, t);
                } finally {
                    removeNew(level, before);
                }
            }
            log.accept("Drop garantido de " + item + ": " + e.getValue() + (missing.isEmpty() ? " (todos dropam)" : ", NAO dropou de " + missing));
            if (!missing.isEmpty()) failures.merge("mortos sem dropar " + item + ": " + missing, 1, Integer::sum);
        }

        // 1.3 - every Deep Cave Ladder sells for 1 coin, also after the game computed the values from recipes
        if (ItemRegistry.itemExists("deepladderdown")) {
            float ladders = new InventoryItem("deepladderdown", 3).getBrokerValue();
            log.accept("Valor de venda: 3 escadas de caverna profunda valem " + ladders);
            if (ladders != 3.0F) failures.merge("3 escadas de caverna profunda valem " + ladders + " em vez de 3", 1, Integer::sum);
        }

        // 2 - drop swaps: whatever drops something must only take the drops of something that also drops (and the other way
        // around); only checked groups take part; in group mode nothing leaves its group; mob <-> object drops must roll
        if (SRS.settings().drops) {
            boolean allMode = "all".equalsIgnoreCase(SRS.settings().dropsMode);
            Set<String> enabledGroups = SRS.parseList(SRS.settings().dropGroups);
            int swappedPairs = 0, crossGroup = 0, mobObject = 0;
            List<String> lostDrops = new ArrayList<>();
            List<String> gainedDrops = new ArrayList<>();
            for (Map.Entry<String, String> e : new TreeMap<>(DropRandomizer.getMapping()).entrySet()) {
                String fromGroup = DropRandomizer.candidateGroup(e.getKey());
                String toGroup = DropRandomizer.candidateGroup(e.getValue());
                if (!enabledGroups.contains(fromGroup) || !enabledGroups.contains(toGroup)) {
                    failures.merge("troca de drop num grupo desmarcado: " + e.getKey() + "->" + e.getValue(), 1, Integer::sum);
                }
                if (e.getKey().equals(e.getValue())) continue;
                swappedPairs++;
                if (!fromGroup.equals(toGroup)) crossGroup++;
                if (!allMode && !fromGroup.equals(toGroup)) failures.merge("troca de drop fora do grupo: " + e.getKey() + "->" + e.getValue(), 1, Integer::sum);
                boolean crossKind = e.getKey().startsWith(DropRandomizer.MOB) != e.getValue().startsWith(DropRandomizer.MOB);
                try {
                    boolean fromDrops = DropRandomizer.dropsSomething(e.getKey(), level, tile.x, tile.y);
                    boolean toDrops = DropRandomizer.dropsSomething(e.getValue(), level, tile.x, tile.y);
                    if (fromDrops && !toDrops) lostDrops.add(e.getKey() + "->" + e.getValue());
                    if (!fromDrops && toDrops) gainedDrops.add(e.getKey() + "->" + e.getValue());
                    if (crossKind) {
                        mobObject++;
                        if (DropRandomizer.rollDrops(e.getValue(), level, 0, tile.x, tile.y) == null) {
                            failures.merge("drops de " + e.getValue() + " nao foram gerados para " + e.getKey(), 1, Integer::sum);
                        }
                    }
                } catch (Throwable t) {
                    fail(failures, "drops de " + e.getKey() + " -> " + e.getValue(), t);
                }
            }
            if (!lostDrops.isEmpty()) failures.merge("trocas que ficaram sem drop: " + lostDrops, 1, Integer::sum);
            if (!gainedDrops.isEmpty()) failures.merge("trocas sem drop que passaram a dropar (drop dobrado): " + gainedDrops, 1, Integer::sum);
            List<String> missing = new ArrayList<>();
            for (String key : new String[]{"object:woodwall", "object:stonewall", "object:yellowflowerpatch", "object:wildsunflower",
                    "object:sunflowerseed4", "object:beetseed4", "mob:cropplercarrot"}) {
                String id = DropRandomizer.idOf(key);
                if (SRS.isItemExcluded(id) || SRS.isMobExcluded(id)) continue;
                String group = DropRandomizer.candidateGroup(key);
                if (group == null || enabledGroups.contains(group) && !DropRandomizer.getMapping().containsKey(key)) missing.add(id);
            }
            if (!missing.isEmpty()) failures.merge("fora da troca de drops: " + missing, 1, Integer::sum);
            // Crops that haven't grown only give their seed back: swapping them would turn planting and breaking a seed into free loot
            List<String> unripe = new ArrayList<>();
            for (String id : new String[]{"beetseed", "beetseed1", "beetseed3", "sunflowerseed2"}) {
                if (DropRandomizer.candidateGroup(DropRandomizer.OBJECT + id) != null) unripe.add(id);
            }
            if (!unripe.isEmpty()) failures.merge("plantacoes que ainda nao cresceram na troca de drops: " + unripe, 1, Integer::sum);
            String beet = DropRandomizer.getMapping().get(DropRandomizer.OBJECT + "beetseed4");
            String sunflower = DropRandomizer.getMapping().get(DropRandomizer.OBJECT + "sunflowerseed4");
            log.accept("Plantacoes: beterraba madura dropa como " + (beet == null ? "ela mesma" : beet)
                    + ", girassol maduro dropa como " + (sunflower == null ? "ele mesmo" : sunflower));
            log.accept("Drops (modo " + SRS.settings().dropsMode + ", grupos " + String.join(",", enabledGroups) + "): " + swappedPairs
                    + " trocados, " + crossGroup + " entre grupos diferentes, " + mobObject + " entre mob e objeto, " + lostDrops.size()
                    + " ficaram sem drop, " + gainedDrops.size() + " passaram a dropar; paredes/canteiros/safrinhos na troca: "
                    + (missing.isEmpty() ? "sim" : "faltam " + missing));
            testPlayerPlaced(level, tile, failures, log);
            testGrownCrop(level, tile, failures, log);
            testReplant(level, tile, failures, log);
        }

        // 3 - fire every projectile type and tick it a few times
        Mob owner = MobRegistry.getMob(MobRegistry.getMobID("zombie"), level);
        int fired = 0;
        int swapped = 0;
        if (owner != null) {
            level.entityManager.addMob(owner, x, y);
            int count = ProjectileRandomizer.registrySize();
            for (int id = 0; id < count; id++) {
                String stringID = ProjectileRegistry.getProjectileStringID(id);
                // Types that aren't swapped behave exactly like vanilla, which can't create all of them generically
                if (stringID == null || ProjectileRandomizer.getMapping(stringID) == null) continue;
                Projectile added = null;
                try {
                    Projectile p = ProjectileRegistry.getProjectile(id, level);
                    p.applyData(x, y, x + 300, y, 60.0F, 400, new GameDamage(10.0F), owner);
                    p.resetUniqueID(GameRandom.globalRandom);
                    level.entityManager.projectiles.add(p);
                    added = level.entityManager.projectiles.get(p.getUniqueID(), false);
                    if (added != null && added != p) swapped++;
                    if (added != null) {
                        for (int t = 0; t < 10 && !added.removed(); t++) added.serverTick();
                    }
                    fired++;
                } catch (Throwable e) {
                    fail(failures, "projectile " + stringID + (added != null ? " (virou " + added.getStringID() + ")" : ""), e);
                } finally {
                    if (added != null) added.remove();
                }
            }
            log.accept("Projeteis: " + fired + " disparados, " + swapped + " trocados");

            // Every type in the pool must survive being created generically, which is what a swap does
            int targetsOk = 0;
            Projectile template = ProjectileRegistry.getProjectile(ProjectileRegistry.getProjectileID("stonearrow"), level);
            template.applyData(x, y, x + 300, y, 60.0F, 400, new GameDamage(10.0F), owner);
            for (String type : ProjectileRandomizer.getPool()) {
                Projectile p = null;
                Set<Integer> mobsBefore = new HashSet<>();
                level.entityManager.mobs.stream().forEach(m -> mobsBefore.add(m.getUniqueID()));
                List<Mob> spawned = new ArrayList<>();
                try {
                    template.resetUniqueID(GameRandom.globalRandom);
                    p = ProjectileRandomizer.createLike(type, template, level);
                    level.entityManager.projectiles.addHidden(p);
                    // Fly until the end, up to 10 seconds: movement is where hits and impact effects happen
                    for (int t = 0; t < 200 && !p.removed(); t++) {
                        p.tickMovement(50.0F);
                        if (!p.removed()) p.serverTick();
                    }
                    // Mobs the projectile created (spikes, summons...) must work too
                    level.entityManager.mobs.stream().filter(m -> !mobsBefore.contains(m.getUniqueID())).forEach(spawned::add);
                    for (Mob m : spawned) {
                        for (int t = 0; t < 5 && !m.removed(); t++) {
                            m.tickMovement(50.0F);
                            m.serverTick();
                        }
                    }
                    targetsOk++;
                } catch (Throwable e) {
                    fail(failures, "substituto " + type + (spawned.isEmpty() ? "" : " (mobs criados: " + spawned.size() + ")"), e);
                } finally {
                    if (p != null) p.remove();
                    for (Mob m : spawned) m.remove();
                }
            }
            log.accept("Substitutos de projetil: " + targetsOk + "/" + ProjectileRandomizer.getPool().size() + " funcionam criados de forma generica");

            // Debug projectiles (mousetest draws "null" and numbers) must never be picked
            for (String type : ProjectileRandomizer.getPool()) {
                Projectile p = ProjectileRegistry.getProjectile(ProjectileRegistry.getProjectileID(type));
                if (p != null && p.getClass().getSimpleName().contains("Test")) failures.merge("projetil de teste no sorteio: " + type, 1, Integer::sum);
            }
            // 14 - speed: a projectile added to the level flies at its type's multiplier
            if (SRS.settings().projectileSpeed) {
                Projectile p = null;
                try {
                    p = ProjectileRegistry.getProjectile(ProjectileRegistry.getProjectileID("stonearrow"), level);
                    p.applyData(x, y, x + 300, y, 100.0F, 400, new GameDamage(10.0F), owner);
                    p.resetUniqueID(GameRandom.globalRandom);
                    level.entityManager.projectiles.add(p);
                    Projectile added = level.entityManager.projectiles.get(p.getUniqueID(), false);
                    if (added != null) {
                        float expected = 100.0F * ProjectileRandomizer.getSpeedFactor(added.getStringID());
                        log.accept("Velocidade: stonearrow (virou " + added.getStringID() + ") com velocidade 100 voa a " + Math.round(added.speed)
                                + " (esperado " + Math.round(expected) + ")");
                        if (Math.abs(added.speed - expected) > 0.5F) failures.merge("velocidade do projetil: " + added.speed + ", esperado " + expected, 1, Integer::sum);
                        added.remove();
                    }
                } catch (Throwable e) {
                    fail(failures, "velocidade de projetil", e);
                } finally {
                    if (p != null) p.remove();
                }
            }
            owner.remove();
        }

        // 4 - equipment: buffs on a test NPC and armor tooltips
        Mob human = MobRegistry.getMob(MobRegistry.getMobID("human"), level);
        int buffs = 0;
        int tooltips = 0;
        if (human != null) {
            level.entityManager.addMob(human, x, y);
            for (Buff buff : BuffRegistry.getBuffs()) {
                if (!(buff instanceof ArmorBuff)) continue;
                try {
                    human.buffManager.addBuff(new ActiveBuff(buff, human, 1000, null), false);
                    human.buffManager.removeBuff(buff, false);
                    buffs++;
                } catch (Throwable e) {
                    fail(failures, "buff " + buff.getStringID(), e);
                }
            }
            int equipped = 0;
            int armorDiffs = 0;
            for (Item item : ItemRegistry.getItems()) {
                if (!(item instanceof ArmorItem)) continue;
                try {
                    ((ArmorItem) item).addModifierTooltips(new ItemStatTipList(), new InventoryItem(item), null, human);
                    tooltips++;
                } catch (Throwable e) {
                    fail(failures, "tooltip " + item.getStringID(), e);
                }
                try {
                    // Same calls the game makes when a piece is equipped
                    EquipmentActiveBuff equipment = new EquipmentActiveBuff(BuffRegistry.EQUIPMENT_BUFF, human);
                    equipment.addArmorBuff(human, new InventoryItem(item), null);
                    human.buffManager.addBuff(equipment, false);
                    int armor = equipment.getModifier(BuffModifiers.ARMOR_FLAT);
                    if (armor != ((ArmorItem) item).getTotalArmorValue(new InventoryItem(item), human)) armorDiffs++;
                    human.buffManager.removeBuff(BuffRegistry.EQUIPMENT_BUFF.getID(), false);
                    equipped++;
                } catch (Throwable e) {
                    fail(failures, "equipar " + item.getStringID(), e);
                }
            }
            human.remove();
            log.accept("Armaduras equipadas: " + equipped + " (" + armorDiffs + " com valor de armadura diferente do original)");
        }
        log.accept("Equipamentos: " + buffs + " buffs aplicados, " + tooltips + " descricoes de armadura geradas");
        if (SRS.settings().armorSetBonuses && "double".equalsIgnoreCase(SRS.settings().armorSetBonusMode)) testDoubleSetBonus(level, x, y, failures, log);
        if (SRS.settings().enchantScrolls) {
            log.accept("Pergaminhos: " + EnchantmentRandomizer.changedCount() + " encantamentos com valores randomizados");
            if (EnchantmentRandomizer.changedCount() == 0) failures.merge("nenhum encantamento foi randomizado", 1, Integer::sum);
        }

        // 4 - shops: whole shops moved to other NPCs, and prices
        testShops(level, x, y, failures, log);

        // Spawn order fix: the furnace golem's heat event must wait for the golem and then be added with it as owner
        Mob golem = MobRegistry.getMob(MobRegistry.getMobID("furnacegolem"), level);
        if (golem instanceof FurnaceGolemMob) {
            try {
                int before = SpawnOrder.deferredCount();
                level.entityManager.addMob(golem, x, y);
                LevelEvent event = level.entityManager.events.get(((FurnaceGolemMob) golem).eventUniqueID, false);
                boolean owned = event instanceof MobAbilityLevelEvent && ((MobAbilityLevelEvent) event).owner == golem;
                log.accept("Ordem de spawn: evento de calor do golem " + (SpawnOrder.deferredCount() > before ? "esperou o golem" : "NAO esperou")
                        + " e " + (owned ? "foi adicionado com o golem como dono" : "NAO esta no nivel com o dono certo"));
                if (SpawnOrder.deferredCount() == before || !owned) failures.merge("evento de calor do golem fora de ordem", 1, Integer::sum);
            } catch (Throwable t) {
                fail(failures, "golem de fornalha", t);
            } finally {
                golem.remove();
            }
        }

        // 5.2/5.3 - enemy and boss damage
        int pooled = MobPools.get(Pool.HOSTILE).size() + MobPools.get(Pool.BOSS).size();
        String example = null;
        for (String id : MobPools.get(Pool.HOSTILE)) {
            if (MobDamageRandomizer.getFactor(id) != 1.0F) {
                example = id;
                break;
            }
        }
        String hitResult = "sem tipo com fator para testar";
        if (example != null) {
            Mob attackerMob = MobRegistry.getMob(MobRegistry.getMobID(example), level);
            Mob targetMob = MobRegistry.getMob(MobRegistry.getMobID("human"), level);
            try {
                level.entityManager.addMob(attackerMob, x + 64, y);
                level.entityManager.addMob(targetMob, x, y);
                GameDamage scaled = MobDamageRandomizer.modify(new GameDamage(100.0F), attackerMob, targetMob);
                float expected = 100.0F * MobDamageRandomizer.getFactor(example);
                targetMob.isServerHit(new GameDamage(100.0F), x, y, 0.0F, attackerMob);
                hitResult = Math.abs(scaled.damage - expected) < 0.01F
                        ? "golpe de 100 virou " + Math.round(scaled.damage) + " (esperado " + Math.round(expected) + ")"
                        : "ERRO: golpe de 100 virou " + scaled.damage + ", esperado " + expected;
                if (!hitResult.startsWith("golpe")) failures.merge(hitResult, 1, Integer::sum);
            } catch (Throwable e) {
                fail(failures, "golpe de " + example, e);
            } finally {
                attackerMob.remove();
                targetMob.remove();
            }
        }
        log.accept("Dano de inimigos/chefes: " + MobDamageRandomizer.measuredCount() + " de " + pooled + " tipos com dano medido"
                + (example == null ? "" : "; " + example + " (dano base " + MobDamageRandomizer.getBaseDamage(example) + ") bate x"
                + String.format(java.util.Locale.ROOT, "%.2f", MobDamageRandomizer.getFactor(example))) + "; " + hitResult);

        // 6 - health: a fresh mob of each group must start with the randomized max health
        List<String> healthLines = new ArrayList<>();
        for (Pool pool : new Pool[]{Pool.HOSTILE, Pool.TOWN, Pool.CRITTER, Pool.ANIMAL, Pool.BOSS}) {
            String id = null;
            for (String candidate : MobPools.get(pool)) {
                if (MobHealthRandomizer.getFactor(candidate) != 1.0F) {
                    id = candidate;
                    break;
                }
            }
            if (id == null) continue;
            Mob mob = MobRegistry.getMob(MobRegistry.getMobID(id), level);
            if (mob == null) continue;
            int flat = mob.getMaxHealthFlat();
            int max = mob.getMaxHealth();
            int expected = Math.max(1, Math.round(flat * MobHealthRandomizer.getFactor(id)));
            healthLines.add(id + " " + flat + "->" + max);
            if (Math.abs(max - expected) > 1 || mob.getHealth() != max) {
                failures.merge("vida de " + id + ": " + flat + " -> " + max + " (esperado " + expected + ", vida atual " + mob.getHealth() + ")", 1, Integer::sum);
            }
        }
        log.accept("Vida: " + (healthLines.isEmpty() ? "nenhum grupo com fator" : String.join(", ", healthLines)));

        // 7/8 - defense and knockback: the getters must return the randomized values
        List<String> statLines = new ArrayList<>();
        for (Pool pool : new Pool[]{Pool.HOSTILE, Pool.TOWN, Pool.CRITTER, Pool.ANIMAL, Pool.BOSS}) {
            List<String> ids = MobPools.get(pool);
            if (ids.isEmpty()) continue;
            String id = ids.get(ids.size() / 2);
            Mob mob = MobRegistry.getMob(MobRegistry.getMobID(id), level);
            if (mob == null) continue;
            try {
                float armor = mob.getArmor();
                float expectedArmor = MobStatRandomizer.modifyArmor(mob, mob.getArmorFlat());
                float knockback = mob.getKnockbackModifier();
                statLines.add(id + " defesa " + mob.getArmorFlat() + "->" + Math.round(armor) + ", empurrao " + String.format(java.util.Locale.ROOT, "%.2f", knockback));
                if (Math.abs(armor - expectedArmor) > 0.01F) failures.merge("defesa de " + id + ": " + armor + " (esperado " + expectedArmor + ")", 1, Integer::sum);
            } catch (Throwable e) {
                fail(failures, "defesa/empurrao de " + id, e);
            }
        }
        log.accept("Defesa/empurrao: " + String.join("; ", statLines));

        // 3 - free revival potion: the indexed recipes must need nothing and count as craftable
        if (SRS.settings().recipesFreeRevivalPotion) {
            int free = 0;
            for (Recipe r : Recipes.getRecipes()) {
                if (!r.resultStringID.equals(RecipeRandomizer.REVIVAL_POTION)) continue;
                if (r.ingredients.length == 0 && new CanCraft(r, false).canCraft()) free++;
                else failures.merge("receita de " + r.resultStringID + "@" + r.tech.getStringID() + " ainda pede ingredientes", 1, Integer::sum);
            }
            if (free == 0) failures.merge("nenhuma receita gratis de " + RecipeRandomizer.REVIVAL_POTION, 1, Integer::sum);
            log.accept("Pocao de Ressureicao gratis: " + free + " receita(s) sem ingredientes");
        }

        // 17 - quest rewards: the tables the game reads must be the wrapped ones, and every roll must give pool items
        if (SRS.settings().questRewards) {
            int elder = 0, journal = 0, rolledItems = 0;
            String rewardExample = null;
            Set<Item> pool = new HashSet<>(DropRandomizer.randomItemPool());
            for (Map.Entry<String, LootTable> e : QuestRewardRandomizer.getWrapped().entrySet()) {
                if (e.getKey().startsWith(QuestRewardRandomizer.ELDER)) elder++;
                else journal++;
                try {
                    for (InventoryItem item : e.getValue().getNewList(new GameRandom(1), 1.0F)) {
                        rolledItems++;
                        if (!pool.contains(item.item) && !SRS.isItemExcluded(item.item.getStringID())) {
                            failures.merge("recompensa de " + e.getKey() + " fora do sorteio: " + item.item.getStringID(), 1, Integer::sum);
                        }
                        if (rewardExample == null) rewardExample = e.getKey() + " -> " + item.item.getStringID() + " x" + item.getAmount();
                    }
                    LootList shown = new LootList();
                    e.getValue().addPossibleLoot(shown);
                    int shownCount = 0;
                    for (Item item : shown.getItems()) {
                        shownCount++;
                        if (!pool.contains(item) && !SRS.isItemExcluded(item.getStringID())) {
                            failures.merge("janela de " + e.getKey() + " mostra item fora do sorteio: " + item.getStringID(), 1, Integer::sum);
                        }
                    }
                    if (shownCount == 0) failures.merge("recompensa de " + e.getKey() + " sem itens na janela", 1, Integer::sum);
                } catch (Throwable t) {
                    fail(failures, "recompensa de " + e.getKey(), t);
                }
            }
            if (SRS.settings().questRewardsElder && (elder == 0 || !QuestRewardRandomizer.isWrapped(DefeatEvilsProtectorStoryObjective.rewards))) {
                failures.merge("recompensas do Mestre Anciao nao foram trocadas", 1, Integer::sum);
            }
            LootTable gettingStarted = QuestRewardRandomizer.getWrapped().get(QuestRewardRandomizer.ELDER + ": gettingstarted");
            if (gettingStarted != null && !SRS.isItemExcluded("leatherdashers")
                    && gettingStarted.getNewList(new GameRandom(1), 1.0F).stream().noneMatch(i -> i.item.getStringID().equals("leatherdashers"))) {
                failures.merge("o primeiro objetivo do Mestre Anciao nao da mais as Leather Dashers (o seguinte pede para equipa-las)", 1, Integer::sum);
            }
            if (SRS.settings().questRewardsJournal) {
                int journalWithReward = 0, journalWrapped = 0;
                for (JournalChallenge challenge : JournalChallengeRegistry.getChallenges()) {
                    if (!(challenge instanceof MultiJournalChallenge) || ((MultiJournalChallenge) challenge).reward == null) continue;
                    journalWithReward++;
                    if (QuestRewardRandomizer.isWrapped(challenge.getReward())) journalWrapped++;
                }
                if (journalWrapped != journalWithReward || journalWithReward == 0) {
                    failures.merge("desafios do diario trocados: " + journalWrapped + " de " + journalWithReward, 1, Integer::sum);
                }
            }
            log.accept("Recompensas: " + elder + " do Mestre Anciao e " + journal + " do diario trocadas, " + rolledItems
                    + " itens sorteados" + (rewardExample == null ? "" : " (ex.: " + rewardExample + ")"));
        }

        // 18 - fishing: powers live in the items' fields; catches go through FishingLootTable.getRandomItem (regions near the spawn are loaded, never changed, to find water)
        List<String> powerLines = new ArrayList<>();
        int powersChanged = 0;
        for (Item item : ItemRegistry.getItems()) {
            if (!(item instanceof BaitItem) && !(item instanceof FishingRodItem)) continue;
            int original = FishingRandomizer.originalPower(item.getStringID());
            if (original < 0) continue;
            int power = FishingRandomizer.getPower(item);
            boolean bait = item instanceof BaitItem;
            float a = bait ? SRS.settings().fishingBaitPowerMin : SRS.settings().fishingRodPowerMin;
            float b = bait ? SRS.settings().fishingBaitPowerMax : SRS.settings().fishingRodPowerMax;
            float min = Math.min(a, b), max = Math.max(a, b);
            if (power < 1 || power < Math.floor(original * min) - 1 || power > Math.ceil(original * max) + 1) {
                failures.merge("poder de pesca de " + item.getStringID() + " fora da faixa: " + power, 1, Integer::sum);
            }
            if (power != original) powersChanged++;
            powerLines.add(item.getStringID() + " " + original + "%->" + power + "%");
        }
        String catchLine = "pescaria desligada";
        if (SRS.settings().fishingCatches) {
            try {
                Set<Item> randomPool = new HashSet<>(DropRandomizer.randomItemPool());
                boolean allItems = "all".equalsIgnoreCase(SRS.settings().fishingCatchesMode);
                InventoryItem carp = new FishingLootTable().add(1, spot -> true, "carp").getRandomItem(null, new GameRandom(1));
                Item expected = FishingRandomizer.catchFor("carp");
                String expectedID = expected == null ? "carp" : expected.getStringID();
                if (carp == null || !carp.item.getStringID().equals(expectedID)) {
                    failures.merge("pescar carp deu " + (carp == null ? "nada" : carp.item.getStringID()) + " (esperado " + expectedID + ")", 1, Integer::sum);
                }
                catchLine = "carp vira " + expectedID;
                Point water = null;
                for (int r = 0; r <= 96 && water == null; r += 2) {
                    for (int dx = -r; dx <= r && water == null; dx += 2) {
                        for (int dy = -r; dy <= r && water == null; dy += 2) {
                            if (Math.max(Math.abs(dx), Math.abs(dy)) != r) continue;
                            if (level.regionManager.getRegionByTile(tile.x + dx, tile.y + dy, true) == null) continue;
                            if (level.getTile(tile.x + dx, tile.y + dy).isLiquid) water = new Point(tile.x + dx, tile.y + dy);
                        }
                    }
                }
                if (water != null) {
                    FishingSpot spot = new FishingSpot(new LevelTile(level, water.x, water.y), (FishingRodItem) ItemRegistry.getItem("woodfishingrod"), null);
                    FishingLootTable table = spot.getBiome().getFishingLootTable(spot);
                    TreeMap<String, Integer> caught = new TreeMap<>();
                    for (int i = 0; i < 200; i++) {
                        InventoryItem c = table.getRandomItem(spot, GameRandom.globalRandom);
                        if (c == null) continue;
                        caught.merge(c.item.getStringID(), 1, Integer::sum);
                        boolean ok = allItems ? randomPool.contains(c.item)
                                : c.item instanceof FishItemInterface || FishingRandomizer.catchFor(c.item.getStringID()) == null;
                        if (!ok) failures.merge("pescado inesperado: " + c.item.getStringID(), 1, Integer::sum);
                    }
                    catchLine += "; 200 tentativas na agua em " + water.x + "," + water.y + ": " + caught;
                } else {
                    catchLine += "; nenhuma agua perto do spawn";
                }
            } catch (Throwable t) {
                fail(failures, "pescaria", t);
            }
        }
        log.accept("Pesca: " + powersChanged + " de " + powerLines.size() + " poderes mudados (" + String.join(", ", powerLines) + "); " + catchLine);

        // 19 - mundo: pools de tiles e objetos
        if (WorldGenPools.active()) {
            try {
                for (GameObject o : WorldGenPools.objects()) {
                    if (o.isMultiTile() || o.toolType == necesse.inventory.item.toolItem.ToolType.UNBREAKABLE || o.isIncursionExtractionObject
                            || WorldGenPools.isProtectedObject(o)) {
                        fail(failures, "mundo-pools", new IllegalStateException("objeto invalido no pool: " + o.getStringID()));
                    }
                }
                for (String id : new String[]{"ladderdown", "deepladderdown", "dungeonentrance", "templeentrance"}) {
                    GameObject o = necesse.engine.registries.ObjectRegistry.getObject(id);
                    if (WorldGenPools.objects().contains(o) || !WorldGenPools.isProtectedObject(o)) {
                        fail(failures, "mundo-pools", new IllegalStateException("nao protegido: " + id));
                    }
                }
                for (necesse.level.gameTile.GameTile t : WorldGenPools.tiles()) {
                    if (t.getStringID().equals("emptytile")) fail(failures, "mundo-pools", new IllegalStateException("emptytile no pool"));
                }
                for (String id : new String[]{"watertile", "lavatile"}) {
                    if (WorldGenPools.tiles("liquid").stream().noneMatch(t -> t.getStringID().equals(id))) {
                        fail(failures, "mundo-pools", new IllegalStateException("sem " + id + " em liquid"));
                    }
                }
                for (String c : new String[]{"walls", "rocks", "plants", "trees", "traps", "signs", "chests", "furniture"}) {
                    if (WorldGenPools.objects(c).isEmpty()) fail(failures, "mundo-pools", new IllegalStateException("categoria vazia: " + c));
                }
                if (WorldGenPools.chestLoot().isEmpty()) fail(failures, "mundo-pools", new IllegalStateException("sem tabelas de bau"));
                log.accept("Mundo: " + WorldGenPools.tiles().size() + " chaos, " + WorldGenPools.objects().size() + " objetos, "
                        + WorldGenPools.chestLoot().size() + " tabelas de bau");
            } catch (Throwable t) {
                fail(failures, "mundo-pools", t);
            }
            // 19 - mundo: biomas (puro)
            try {
                testBiomeSwap(failures, log);
            } catch (Throwable t) {
                fail(failures, "wgb", t);
            }
            if (WorldGenPools.biomeMode()) {
                log.accept("mundo: modo de biomas, testes de blocos pulados");
                // 19 - mundo: biomas (geracao)
                try {
                    testBiomeGeneration(server, level, tile, failures, log);
                } catch (Throwable t) {
                    fail(failures, "wgb-gen", t);
                }
            } else {
            // 19 - mundo: regiao
            try {
                testWorldGen(server, level, tile, failures, log);
            } catch (Throwable t) {
                fail(failures, "wg", t);
            } finally {
                WorldGenRandomizer.debug = false;
            }
            // 19 - mundo: dungeon e templo
            try {
                testWorldGenDungeons(server, failures, log);
            } catch (Throwable t) {
                fail(failures, "wgd", t);
            } finally {
                WorldGenRandomizer.debug = false;
            }
            // 19 - mundo: incursoes
            Point[] veins = null;
            try {
                veins = veinOrder().clone();
                testWorldGenIncursions(server, failures, log);
            } catch (Throwable t) {
                fail(failures, "wgi", t);
            } finally {
                WorldGenRandomizer.debug = false;
                if (veins != null) System.arraycopy(veins, 0, veinOrder(), 0, veins.length);
            }
            // wgb-off: in a block mode the biome swap never turns on (the block tests above generated new regions)
            try {
                for (int id = 0; id < necesse.engine.registries.BiomeRegistry.getTotalBiomes(); id++) {
                    if (srs.random.BiomeSwap.terrain(id) != -1) {
                        fail(failures, "wgb-off", new IllegalStateException("bioma " + id + " com terreno " + srs.random.BiomeSwap.terrain(id)));
                    }
                }
                if (srs.random.BiomeSwap.generating() != 0 || srs.random.BiomeSwap.entered() != 0) {
                    fail(failures, "wgb-off", new IllegalStateException("marcador ligado: " + srs.random.BiomeSwap.generating()
                            + ", entradas " + srs.random.BiomeSwap.entered()));
                }
            } catch (Throwable t) {
                fail(failures, "wgb-off", t);
            }
            }
        }

        // 1.3 - extra AIs
        ExtraAISelfTest.run(server, level, tile, failures, log);

        String[][] bosses = MobChoices.bosses(SRS.settings().bossPool);
        String[][] npcs = MobChoices.townNPCs(SRS.settings().townNPCPool);
        log.accept("Tela de configuracao: " + bosses.length + " chefes para marcar: " + names(bosses));
        log.accept("Tela de configuracao: " + npcs.length + " NPCs para marcar: " + names(npcs));

        log.accept("Traducoes (exemplo): item.copperbar = \"" + Localization.translate("item", "copperbar")
                + "\", mob.zombie = \"" + Localization.translate("mob", "zombie") + "\"");

        if (failures.isEmpty()) {
            log.accept("Nenhuma falha encontrada.");
        } else {
            log.accept(failures.size() + " falhas:");
            for (Map.Entry<String, Integer> e : failures.entrySet()) log.accept("  " + e.getKey());
        }
    }

    /**
     * Bosses swapped by {@link BossStandIn}: a summoned one must be replaced when added (and its replacement's death
     * must redo the pirate captain's), a waiting one when it wakes up, the queen spider's egg must hatch the mapped
     * boss, and replacements that would wait to be hit must start their fight.
     */
    private static void testBossStandIns(Level level, Point tile, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        int summoned = 0, woken = 0, swappable = 0;
        for (String id : MobPools.get(Pool.BOSS)) {
            String to = MobSpawnRandomizer.bossReplacement(id);
            if (to == null) continue;
            swappable++;
            Set<Integer> before = mobIDs(level);
            try {
                Mob original = MobRegistry.getMob(MobRegistry.getMobID(id), level);
                BossStandIn.markPending(original, to);
                level.entityManager.addMob(original, x, y);
                Mob added = BossStandIn.current(original);
                if (added == original || !to.equals(added.getStringID()) || level.entityManager.mobs.get(added.getUniqueID(), false) != added) {
                    failures.merge("chefe invocado " + id + " nao virou " + to, 1, Integer::sum);
                } else {
                    summoned++;
                    for (int t = 0; t < 5 && !added.removed(); t++) added.serverTick();
                    // Evil's Protector flees by day: a replacement that left can't die
                    if (!added.removed()) {
                        int pirates = count(level, "piratehuman");
                        added.remove(0.0F, 0.0F, null, true);
                        if (id.equals("piratecaptain") && count(level, "piratehuman") <= pirates) {
                            failures.merge("substituto do piratecaptain morreu sem deixar o pirata", 1, Integer::sum);
                        }
                    }
                }
                Mob waiting = MobRegistry.getMob(MobRegistry.getMobID(id), level);
                level.entityManager.addMob(waiting, x, y);
                Mob replacement = BossStandIn.swapNow(waiting, to);
                if (replacement == null || !waiting.removed() || level.entityManager.mobs.get(replacement.getUniqueID(), false) != replacement) {
                    failures.merge("chefe acordado " + id + " nao virou " + to, 1, Integer::sum);
                } else {
                    woken++;
                    for (int t = 0; t < 5 && !replacement.removed(); t++) replacement.serverTick();
                }
            } catch (Throwable e) {
                fail(failures, "troca de " + id + " -> " + to, e);
            } finally {
                removeNew(level, before);
            }
        }

        // The game's own wake ups: the arena chieftain landing hostile after its gauntlet, the village captain starting a fight
        List<String> hooks = new ArrayList<>();
        // An arena is always loaded when its boss wakes up, and the guard tells a despawn from an unload by it
        level.regionManager.ensureTileIsLoaded(tile.x, tile.y);
        for (String id : new String[]{"chieftain", "piratecaptain"}) {
            String to = MobSpawnRandomizer.bossReplacement(id);
            if (to == null) continue;
            Set<Integer> before = mobIDs(level);
            try {
                Mob mob = MobRegistry.getMob(MobRegistry.getMobID(id), level);
                if (mob instanceof ChieftainMob) {
                    ((ChieftainMob) mob).spawnPos = new Point((int) x, (int) y);
                    level.entityManager.addMob(mob, x, y);
                    mob.isHostile = true;
                    mob.serverTick();
                } else if (mob instanceof PirateCaptainMob) {
                    ((PirateCaptainMob) mob).baseTile = new Point(tile);
                    level.entityManager.addMob(mob, x, y);
                    ((PirateCaptainMob) mob).setInCombatAbility.runAndSend(true);
                }
                Mob replacement = level.entityManager.mobs.stream()
                        .filter(m -> !before.contains(m.getUniqueID()) && !m.removed() && m.getStringID().equals(to)).findFirst().orElse(null);
                if (BossStandIn.fleesNow(to, level)) {
                    boolean kept = !mob.removed() && replacement == null;
                    hooks.add(id + (kept ? " luta como ele mesmo de dia (" + to + " foge de dia)" : " NAO ficou com a propria luta de dia"));
                    if (!kept) failures.merge(id + " virou " + to + " de dia, que foge na hora", 1, Integer::sum);
                    continue;
                }
                boolean replaced = mob.removed() && replacement != null;
                // The chieftain's replacement is killed, the captain's despawns
                hooks.add(id + (replaced ? " virou " + to + " e " + testGuard(level, mob, replacement, mob instanceof ChieftainMob, failures) : " NAO virou " + to));
                if (!replaced) failures.merge(id + " acordando no proprio lugar nao virou " + to, 1, Integer::sum);
            } catch (Throwable e) {
                fail(failures, id + " acordando no proprio lugar", e);
            } finally {
                removeNew(level, before);
            }
        }

        String eggLine = "sem ovo da rainha aranha";
        GameObject egg = ObjectRegistry.getObject(ObjectRegistry.getObjectID("royaleggobject"));
        if (egg instanceof RoyalEggObject) {
            Set<Integer> before = mobIDs(level);
            try {
                ((RoyalEggObject) egg).spawnBoss(level, tile.x, tile.y);
                String expected = MobSpawnRandomizer.bossReplacement("queenspider");
                if (expected == null || BossStandIn.fleesNow(expected, level)) expected = "queenspider";
                List<String> hatched = new ArrayList<>();
                level.entityManager.mobs.stream().filter(m -> !before.contains(m.getUniqueID())).forEach(m -> hatched.add(m.getStringID()));
                eggLine = "ovo da rainha aranha chocou " + hatched;
                if (!hatched.contains(expected)) failures.merge("ovo da rainha aranha chocou " + hatched + ", esperado " + expected, 1, Integer::sum);
            } catch (Throwable e) {
                fail(failures, "ovo da rainha aranha", e);
            } finally {
                removeNew(level, before);
            }
        }

        List<String> idle = new ArrayList<>();
        for (String id : new String[]{"voidwizard", "fallenwizard", "thecursedcrone", "piratecaptain", "chieftain"}) {
            if (MobRegistry.getMobID(id) < 0) continue;
            Set<Integer> before = mobIDs(level);
            try {
                Mob mob = MobRegistry.getMob(MobRegistry.getMobID(id), level);
                BossStandIn.markReplacement(mob);
                level.entityManager.addMob(mob, x, y);
                mob.serverTick();
                boolean fighting = mob instanceof PirateCaptainMob ? ((PirateCaptainMob) mob).isInCombat() : mob.isHostile;
                if (!fighting || mob.removed()) idle.add(id);
            } catch (Throwable e) {
                fail(failures, "substituto " + id + " acordando", e);
            } finally {
                removeNew(level, before);
            }
        }
        if (!idle.isEmpty()) failures.merge("substitutos que ficaram esperando levar um golpe: " + idle, 1, Integer::sum);

        // Bosses that only look for players close by: summoned 960 away (or on top of the player) they must be brought within reach
        List<String> close = new ArrayList<>();
        for (String id : MobPools.get(Pool.BOSS)) {
            try {
                Mob mob = MobRegistry.getMob(MobRegistry.getMobID(id), level);
                if (mob == null || !BossStandIn.looksClose(mob)) continue;
                close.add(id);
                List<String> outOfReach = new ArrayList<>();
                for (float[] from : new float[][]{{960, 0}, {0, -960}, {-680, 680}, {0, 0}}) {
                    mob.setPos(x + from[0], y + from[1], true);
                    BossStandIn.placeInReach(mob, x, y);
                    if (!BossStandIn.inReach(mob, x, y)) outOfReach.add((int) from[0] + "," + (int) from[1] + " -> " + (int) mob.getDistance(x, y));
                }
                if (!outOfReach.isEmpty()) failures.merge(id + " invocado fora do alcance do jogador: " + outOfReach, 1, Integer::sum);
            } catch (Throwable e) {
                fail(failures, id + " perto do jogador", e);
            }
        }

        // By day a summon that would become Evil's Protector (it flees by day) summons the original
        List<String> dayChecks = new ArrayList<>();
        for (String id : MobPools.get(Pool.BOSS)) {
            String to = MobSpawnRandomizer.bossReplacement(id);
            if (to == null) continue;
            boolean flees = BossStandIn.fleesNow(to, level);
            MobSpawnRandomizer.Decision item = MobSpawnRandomizer.decide(id, level, () -> ReaperSpawnItem.class.getName());
            MobSpawnRandomizer.Decision late = MobSpawnRandomizer.decide(id, level, () -> VoidWizardSpawnItem.class.getName());
            boolean right = flees ? item == null && late == null
                    : item != null && to.equals(item.spawnID) && late != null && id.equals(late.spawnID);
            if (!right) failures.merge("invocacao de " + id + " (vira " + to + ") " + (flees ? "trocada mesmo fugindo agora" : "nao trocada"), 1, Integer::sum);
            if (flees) dayChecks.add(id + " -> " + to);
        }
        String time = level.getWorldEntity().isNight() ? "noite" : "dia";
        log.accept("Chefes de spawn especial: " + swappable + " chefes trocam, " + summoned + " trocados ao serem invocados, " + woken
                + " trocados ao acordar" + (hooks.isEmpty() ? "" : " (" + String.join(", ", hooks) + ")") + "; " + eggLine
                + "; substitutos que acordam sozinhos: " + (idle.isEmpty() ? "todos" : "faltam " + idle)
                + "; trazidos para perto do jogador: " + close + "; agora e " + time
                + (dayChecks.isEmpty() ? ", nenhuma invocacao vira chefe que foge" : ", invocados como eles mesmos por fugirem agora: " + dayChecks));
    }

    /**
     * The guard left in the arena must survive a save and load, bring the original back when its replacement despawns,
     * and end without bringing it back when the replacement is killed.
     */
    private static String testGuard(Level level, Mob original, Mob replacement, boolean kill, Map<String, Integer> failures) {
        String id = original.getStringID();
        ArenaBossGuard guard = level.entityManager.events.stream().filter(e -> e instanceof ArenaBossGuard && !e.isOver())
                .map(e -> (ArenaBossGuard) e).filter(g -> id.equals(g.getOriginalID())).findFirst().orElse(null);
        if (guard == null) {
            failures.merge("nenhum guardiao de arena para " + id, 1, Integer::sum);
            return "sem guardiao";
        }
        try {
            LevelEvent copy = LevelEventSave.loadSaveData(LevelEventSave.getSave(guard).toLoadData(), level);
            Mob saved = copy instanceof ArenaBossGuard ? ((ArenaBossGuard) copy).loadOriginal() : null;
            if (saved == null || !id.equals(saved.getStringID()) || saved.getUniqueID() != original.getUniqueID()) {
                failures.merge("guardiao de " + id + " perde o chefe ao salvar e carregar", 1, Integer::sum);
            }
            if (kill) replacement.remove(0.0F, 0.0F, null, true);
            else replacement.remove();
            guard.check();
            Mob back = level.entityManager.mobs.get(original.getUniqueID(), false);
            boolean isBack = back != null && back != original && !back.removed() && id.equals(back.getStringID());
            if (kill) {
                if (isBack || !guard.isOver()) {
                    failures.merge(id + " voltou para a arena mesmo com o substituto morto", 1, Integer::sum);
                    return "voltou mesmo com o substituto morto";
                }
                return "nao voltou com o substituto morto";
            }
            if (!isBack) {
                failures.merge(id + " nao voltou para a arena quando o substituto sumiu sem morrer", 1, Integer::sum);
                return "NAO voltou quando o substituto sumiu";
            }
            return "voltou quando o substituto sumiu";
        } catch (Throwable e) {
            fail(failures, "guardiao de arena de " + id, e);
            return "erro no guardiao";
        } finally {
            guard.over();
        }
    }

    /**
     * 19: generates a region far from the spawn with the debug record on and checks it against the pure decisions,
     * the safe points, the preserved objects, broken multi-tile objects, chests and a save/unload/reload.
     */
    private static void testWorldGen(Server server, Level level, Point spawn, Map<String, Integer> failures, Consumer<String> log) {
        String mode = SRS.settings().worldGenMode;
        long key = WorldGenRandomizer.levelKey(level);

        // wg-deterministic: the pure decisions give the same answer twice
        GameRandom r = new GameRandom(19L);
        List<necesse.level.gameTile.GameTile> tiles = WorldGenPools.tiles();
        List<GameObject> objects = new ArrayList<>(WorldGenPools.objects());
        objects.add(ObjectRegistry.getObject(0));
        int differ = 0;
        for (int i = 0; i < 1000; i++) {
            int x = r.getIntBetween(-100000, 100000);
            int y = r.getIntBetween(-100000, 100000);
            necesse.level.gameTile.GameTile t = tiles.get(r.nextInt(tiles.size()));
            GameObject o = objects.get(r.nextInt(objects.size()));
            if (WorldGenRandomizer.decideTile(key, x, y, t, o) != WorldGenRandomizer.decideTile(key, x, y, t, o)
                    || WorldGenRandomizer.decideObject(key, x, y, o) != WorldGenRandomizer.decideObject(key, x, y, o)) differ++;
        }
        if (differ > 0) fail(failures, "wg-deterministic", new IllegalStateException(differ + " de 1000 posicoes mudaram"));

        // wg-protegidos: which objects are kept, which get a walkable ring and which are left out for side effects
        List<String> unknown = WorldGenPools.unknownClassNames();
        if (!unknown.isEmpty()) fail(failures, "wg-protegidos", new IllegalStateException("classes inexistentes: " + unknown));
        Set<String> entrances = new TreeSet<>();
        Set<String> protectedIDs = new TreeSet<>();
        Set<String> sideEffects = new TreeSet<>();
        for (GameObject o : ObjectRegistry.getObjects()) {
            if (o == null) continue;
            if (WorldGenPools.isEntrance(o)) entrances.add(o.getStringID());
            else if (WorldGenPools.isProtectedObject(o)) protectedIDs.add(o.getStringID());
            if (WorldGenPools.hasSideEffects(o)) sideEffects.add(o.getStringID());
            if (WorldGenPools.hasSideEffects(o) && WorldGenPools.objects().contains(o)) {
                fail(failures, "wg-protegidos", new IllegalStateException("no pool apesar dos efeitos: " + o.getStringID()));
            }
        }
        for (String id : new String[]{"burnedtree", "burnedbush", "burnedtreestump", "burnedleafpile", "basaltarrowtrap",
                "stonecandlepedestal", "snowcandlepedestal", "swampcandlepedestal", "desertcandlepedestal"}) {
            GameObject o = ObjectRegistry.getObject(id);
            if (o != null && o.getID() != 0 && WorldGenPools.isProtectedObject(o)) {
                fail(failures, "wg-protegidos", new IllegalStateException("protegido por engano: " + id));
            }
        }
        log.accept("Mundo: entradas com anel " + entrances + "; protegidos sem anel " + protectedIDs + "; fora do pool por efeitos " + sideEffects);

        // wg-chest: every chest of the pool gets an object entity with an inventory
        Set<String> noInventory = new TreeSet<>();
        for (GameObject o : WorldGenPools.objects()) {
            if (!WorldGenPools.isChest(o)) continue;
            necesse.entity.objectEntity.ObjectEntity oe = o.getNewObjectEntity(level, spawn.x, spawn.y);
            if (oe == null || !oe.implementsOEInventory()) noInventory.add(o.getStringID());
        }
        if (!noInventory.isEmpty()) fail(failures, "wg-chest", new IllegalStateException("baus do pool sem inventario: " + noInventory));

        // wg-safe: the spawn (processed when the world was created) and its 8 neighbors
        if (level.getIdentifier().equals(level.getWorldEntity().spawnLevelIdentifier)) {
            // grass grows by itself on grass tiles while the world runs (a second srs test); it is walkable. The spawn
            // was processed without the debug record, so its preserved blocks (skipped, like in the other ring checks)
            // are found by the same rules: a multi-tile object (still there, so kept), a protected one, and outside the
            // total chaos an object outside the pools or holding items
            Set<Point> kept = new HashSet<>();
            boolean totalMode = "total".equalsIgnoreCase(mode);
            int layerCount = necesse.engine.registries.ObjectLayerRegistry.getTotalLayers();
            for (int x = spawn.x - 1; x <= spawn.x + 1; x++) {
                for (int y = spawn.y - 1; y <= spawn.y + 1; y++) {
                    GameObject base = level.getObject(x, y);
                    boolean keep = WorldGenPools.isProtectedObject(base) || (!totalMode && base.getID() != 0
                            && (WorldGenPools.objectCategory(base) == null || holdsItems(level, x, y)));
                    for (int layer = 0; layer < layerCount && !keep; layer++) keep = level.getObject(layer, x, y).isMultiTile();
                    if (keep) kept.add(new Point(x, y));
                }
            }
            String bad = unsafeAround(level, spawn.x, spawn.y, null, kept, true);
            if (bad != null) fail(failures, "wg-safe", new IllegalStateException("spawn " + spawn.x + "," + spawn.y + ": " + bad));
        }

        // wg-region and the rest: a few new regions far from the spawn
        int[] stats = new int[6];
        int[][] offsets = {{3000, 0}, {3000, 400}, {3400, 200}, {3400, 600}, {3800, 0}, {3800, 400}, {4200, 200}, {4200, 600}};
        for (int[] o : offsets) testWorldGenRegion(level, key, mode, spawn.x + o[0], spawn.y + o[1], stats, failures, log);
        if (stats[2] + stats[3] >= 10 && (stats[2] == 0 || stats[3] == 0)) {
            fail(failures, "wg-chest", new IllegalStateException(stats[2] + " baus sorteados com itens e " + stats[3] + " vazios"));
        }
        testRings(level, spawn, failures);
        testRingAcrossRegions(level, spawn, failures, log);
        testArrival(server, level, spawn, true, failures);
        testArrival(server, level, spawn, false, failures);
        testArrivalKeeps(server, level, spawn, failures);
        log.accept("Mundo (" + mode + "): " + WorldGenRandomizer.processedRegions() + " regioes processadas, regiao de teste "
                + stats[0] + " chaos e " + stats[1] + " objetos trocados (" + offsets.length + " regioes de teste, " + stats[2]
                + " baus sorteados com itens, " + stats[3] + " vazios, " + stats[4] + " mobs, assinatura " + Integer.toHexString(stats[5]) + ")");
    }

    /**
     * wg-anel: puts a protected object that is not an entrance (a waystone, a settlement flag...) and a ladder in a new
     * region, processes it again, and checks that only the ladder gets a cleared walkable ring.
     */
    private static void testRings(Level level, Point spawn, Map<String, Integer> failures) {
        GameObject kept = null;
        for (String id : new String[]{"waystone", "homestone", "settlementflag", "teleportationstone"}) {
            GameObject o = ObjectRegistry.getObject(id);
            if (o != null && o.getID() != 0 && !o.isMultiTile() && WorldGenPools.isProtectedObject(o) && !WorldGenPools.isEntrance(o)) {
                kept = o;
                break;
            }
        }
        GameObject ladder = ObjectRegistry.getObject("ladderdown");
        if (kept == null || ladder == null || ladder.getID() == 0 || ladder.isMultiTile()) {
            fail(failures, "wg-anel", new IllegalStateException("sem objeto protegido de 1 bloco ou escada para o teste"));
            return;
        }
        int tx = spawn.x + 4600;
        int ty = spawn.y + 200;
        level.regionManager.ensureTileIsLoaded(tx, ty);
        necesse.level.maps.regionSystem.Region region = level.regionManager.getRegionByTile(tx, ty, false);
        int kx = region.tileXOffset + 4, ky = region.tileYOffset + 8;
        int lx = region.tileXOffset + 11, ly = region.tileYOffset + 8;
        level.setObject(kx, ky, kept.getID());
        level.setObject(lx, ly, ladder.getID());
        Set<Point> mobRings = new HashSet<>();
        synchronized (level.entityManager.lock) {
            for (Mob m : level.entityManager.mobs.getInRegion(region.regionX, region.regionY)) addRing(mobRings, m.getTileX(), m.getTileY());
        }
        WorldGenRandomizer.lastOriginals.clear();
        WorldGenRandomizer.lastKept.clear();
        WorldGenRandomizer.lastPreserved.clear();
        WorldGenRandomizer.debug = true;
        try {
            WorldGenRandomizer.process(level, region);
        } finally {
            WorldGenRandomizer.debug = false;
        }
        try {
            if (level.getObjectID(kx, ky) != kept.getID()) {
                fail(failures, "wg-anel", new IllegalStateException(kept.getStringID() + " nao foi mantido"));
            }
            for (int x = kx - 1; x <= kx + 1; x++) {
                for (int y = ky - 1; y <= ky + 1; y++) {
                    Point p = new Point(x, y);
                    if ((x != kx || y != ky) && !mobRings.contains(p) && WorldGenRandomizer.lastKept.contains(p)
                            && !WorldGenRandomizer.lastPreserved.contains(p)) {
                        fail(failures, "wg-anel", new IllegalStateException("anel seguro em volta de " + kept.getStringID() + " em " + x + "," + y));
                    }
                }
            }
            if (level.getObjectID(lx, ly) != ladder.getID()) {
                fail(failures, "wg-anel", new IllegalStateException("escada nao foi mantida"));
            }
            for (int x = lx - 1; x <= lx + 1; x++) {
                for (int y = ly - 1; y <= ly + 1; y++) {
                    if (!WorldGenRandomizer.lastKept.contains(new Point(x, y))) {
                        fail(failures, "wg-anel", new IllegalStateException("sem anel seguro em volta da escada em " + x + "," + y));
                    }
                }
            }
            String bad = unsafeAround(level, lx, ly, region, WorldGenRandomizer.lastPreserved, false);
            if (bad != null) fail(failures, "wg-anel", new IllegalStateException("anel da escada: " + bad));
        } finally {
            level.setObject(kx, ky, 0);
            level.setObject(lx, ly, 0);
        }
    }

    /**
     * wg-arrival: walls and water around a ladder placed by clearAndPlaceLadder (what a player arrives on) must go
     * away, while the ladder stays at the centre and nothing blocks the exit.
     */
    private static void testArrival(Server server, Level level, Point spawn, boolean withKept, Map<String, Integer> failures) {
        GameObject wall = ObjectRegistry.getObject("stonewall");
        GameObject up = ObjectRegistry.getObject("ladderup");
        GameObject kept = ObjectRegistry.getObject("waystone");
        if (wall == null || wall.getID() == 0 || up == null || up.getID() == 0) {
            fail(failures, "wg-arrival", new IllegalStateException("sem parede ou ladderup para o teste"));
            return;
        }
        int tx = spawn.x + 4600;
        int ty = spawn.y + 200;
        level.regionManager.ensureTileIsLoaded(tx, ty);
        necesse.level.maps.regionSystem.Region region = level.regionManager.getRegionByTile(tx, ty, false);
        int cx = region.tileXOffset + 8, cy = region.tileYOffset + 8;
        int layers = necesse.engine.registries.ObjectLayerRegistry.getTotalLayers();
        int waterID = necesse.engine.registries.TileRegistry.getTileID("watertile");
        int[][] oldTiles = new int[3][3];
        int[][][] oldObjects = new int[3][3][layers];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                oldTiles[i][j] = level.getTileID(cx - 1 + i, cy - 1 + j);
                for (int l = 0; l < layers; l++) oldObjects[i][j][l] = level.objectLayer.getObjectID(l, cx - 1 + i, cy - 1 + j);
                if (i == 1 && j == 1) continue;
                level.setObject(cx - 1 + i, cy - 1 + j, wall.getID());
                if ((i + j) % 2 == 0) level.setTile(cx - 1 + i, cy - 1 + j, waterID);
            }
        }
        boolean hasKept = withKept && kept != null && kept.getID() != 0 && !kept.isMultiTile() && WorldGenPools.isProtectedObject(kept);
        if (hasKept) level.setObject(cx + 1, cy, kept.getID());
        try {
            necesse.entity.objectEntity.LadderDownObjectEntity.clearAndPlaceLadder(server, level, cx, cy, up.getID(), true);
            if (level.getObjectID(cx, cy) != up.getID()) fail(failures, "wg-arrival", new IllegalStateException("escada nao foi colocada"));
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    if (i == 0 && j == 0) continue;
                    for (int l = 0; l < layers; l++) {
                        int id = level.objectLayer.getObjectID(l, cx + i, cy + j);
                        if (id == 0 || (hasKept && i == 1 && j == 0 && l == 0 && id == kept.getID())) continue;
                        fail(failures, "wg-arrival", new IllegalStateException("objeto " + ObjectRegistry.getObject(id).getStringID() + " restou em " + (cx + i) + "," + (cy + j)));
                    }
                    if (level.getTile(cx + i, cy + j).isLiquid) {
                        fail(failures, "wg-arrival", new IllegalStateException("liquido restou em " + (cx + i) + "," + (cy + j)));
                    }
                }
            }
            if (hasKept && level.getObjectID(cx + 1, cy) != kept.getID()) {
                fail(failures, "wg-arrival", new IllegalStateException(kept.getStringID() + " protegido foi limpo"));
            }
            if (!hasKept && level.preventsLadderPlacement(cx, cy) != null) {
                fail(failures, "wg-arrival", new IllegalStateException("saida bloqueada"));
            }
        } finally {
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    level.setTile(cx - 1 + i, cy - 1 + j, oldTiles[i][j]);
                    for (int l = 0; l < layers; l++) level.objectLayer.setObject(l, cx - 1 + i, cy - 1 + j, oldObjects[i][j][l]);
                }
            }
        }
    }

    /**
     * wg-anel (borda): a ladder on the edge of a loaded region, next to a region not generated yet. When that region is
     * generated, the ladder's ring blocks inside it must be walkable too.
     */
    private static void testRingAcrossRegions(Level level, Point spawn, Map<String, Integer> failures, Consumer<String> log) {
        GameObject ladder = ObjectRegistry.getObject("ladderdown");
        if (ladder == null || ladder.getID() == 0 || ladder.isMultiTile()) {
            fail(failures, "wg-anel", new IllegalStateException("sem escada para o teste da borda"));
            return;
        }
        int tx = spawn.x + 5000;
        int ty = spawn.y + 200;
        int rx = level.regionManager.getRegionCoordByTile(tx);
        int ry = level.regionManager.getRegionCoordByTile(ty);
        if (level.regionManager.isRegionGenerated(rx, ry)) {
            log.accept("Mundo: regiao do teste da borda " + rx + "x" + ry + " ja gerada (srs test repetido?), pulada");
            return;
        }
        level.regionManager.ensureTileIsLoaded(tx, ty);
        // the generation may generate a group of regions: walk east to the last generated one
        int ax = rx;
        while (ax < rx + 32 && level.regionManager.isRegionGenerated(ax + 1, ry)) ax++;
        if (level.regionManager.isRegionGenerated(ax + 1, ry)) {
            fail(failures, "wg-anel", new IllegalStateException("sem regiao vizinha nao gerada para o teste da borda"));
            return;
        }
        necesse.level.maps.regionSystem.Region a = level.regionManager.getRegion(ax, ry, true);
        int lx = a.tileXOffset + a.tileWidth - 1;
        int ly = a.tileYOffset + a.tileHeight / 2;
        level.setObject(lx, ly, ladder.getID());
        WorldGenRandomizer.lastOriginals.clear();
        WorldGenRandomizer.lastKept.clear();
        WorldGenRandomizer.lastPreserved.clear();
        try {
            WorldGenRandomizer.debug = true;
            try {
                level.regionManager.ensureTileIsLoaded(lx + 1, ly);
            } finally {
                WorldGenRandomizer.debug = false;
            }
            necesse.level.maps.regionSystem.Region b = level.regionManager.getRegionByTile(lx + 1, ly, false);
            if (b == null || !WorldGenRandomizer.lastOriginals.containsKey(new Point(lx + 1, ly))) {
                fail(failures, "wg-anel", new IllegalStateException("regiao vizinha nao foi processada"));
                return;
            }
            for (int y = ly - 1; y <= ly + 1; y++) {
                if (!WorldGenRandomizer.lastKept.contains(new Point(lx + 1, y))) {
                    fail(failures, "wg-anel", new IllegalStateException("anel da escada na borda cortado em " + (lx + 1) + "," + y));
                }
            }
            String bad = unsafeAround(level, lx, ly, b, WorldGenRandomizer.lastPreserved, false);
            if (bad != null) fail(failures, "wg-anel", new IllegalStateException("anel da escada na borda: " + bad));
        } finally {
            level.setObject(lx, ly, 0);
        }
    }

    /**
     * wg-arrival (mantidos): what the arrival must not clear, as in vanilla: a player-placed chest with items, a
     * generated chest with items, and a multi-tile object reaching out of the ring (it stays whole).
     */
    private static void testArrivalKeeps(Server server, Level level, Point spawn, Map<String, Integer> failures) {
        GameObject chest = ObjectRegistry.getObject("storagebox");
        GameObject up = ObjectRegistry.getObject("ladderup");
        GameObject multi = ObjectRegistry.getObject("oakdinnertable");
        if (chest == null || chest.getID() == 0 || up == null || up.getID() == 0 || multi == null || multi.getID() == 0 || !multi.isMultiTile()) {
            fail(failures, "wg-arrival", new IllegalStateException("sem bau, ladderup ou objeto multi-bloco para o teste"));
            return;
        }
        int tx = spawn.x + 4600;
        int ty = spawn.y + 200;
        level.regionManager.ensureTileIsLoaded(tx, ty);
        necesse.level.maps.regionSystem.Region region = level.regionManager.getRegionByTile(tx, ty, false);
        int cx = region.tileXOffset + 8, cy = region.tileYOffset + 8;
        int r = 3;
        int size = 2 * r + 1;
        level.regionManager.ensureTilesAreLoaded(cx - r, cy - r, cx + r, cy + r);
        int layers = necesse.engine.registries.ObjectLayerRegistry.getTotalLayers();
        int[][] oldTiles = new int[size][size];
        int[][][] oldObjects = new int[size][size][layers];
        int[][][] oldRotations = new int[size][size][layers];
        boolean[][][] oldPlaced = new boolean[size][size][layers];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                int x = cx - r + i, y = cy - r + j;
                oldTiles[i][j] = level.getTileID(x, y);
                for (int l = 0; l < layers; l++) {
                    oldObjects[i][j][l] = level.objectLayer.getObjectID(l, x, y);
                    oldRotations[i][j][l] = level.objectLayer.getObjectRotation(l, x, y);
                    oldPlaced[i][j][l] = level.objectLayer.isPlayerPlaced(l, x, y);
                }
            }
        }
        Point playerChest = new Point(cx + 1, cy);
        Point worldChest = new Point(cx - 1, cy + 1);
        java.awt.Rectangle ring = new java.awt.Rectangle(cx - 1, cy - 1, 3, 3);
        java.awt.Rectangle area = new java.awt.Rectangle(cx - r, cy - r, size, size);
        Point anchor = null;
        for (int ax = cx - r; ax <= cx + r && anchor == null; ax++) {
            for (int ay = cy - r; ay <= cy + r && anchor == null; ay++) {
                java.awt.Rectangle rect = multi.getMultiTile(0).getTileRectangle(ax, ay);
                if (!rect.intersects(ring) || ring.contains(rect) || !area.contains(rect) || rect.contains(cx, cy)
                        || rect.contains(playerChest) || rect.contains(worldChest)) continue;
                anchor = new Point(ax, ay);
            }
        }
        if (anchor == null) {
            fail(failures, "wg-arrival", new IllegalStateException("sem lugar para " + multi.getStringID() + " atravessando o anel"));
            return;
        }
        try {
            for (int i = 0; i < size; i++) {
                for (int j = 0; j < size; j++) {
                    for (int l = 0; l < layers; l++) level.objectLayer.setObject(l, cx - r + i, cy - r + j, 0);
                }
            }
            chest.placeObject(level, 0, playerChest.x, playerChest.y, 0, true);
            chest.placeObject(level, 0, worldChest.x, worldChest.y, 0, false);
            for (Point p : new Point[]{playerChest, worldChest}) {
                necesse.entity.objectEntity.ObjectEntity oe = level.entityManager.getObjectEntity(p.x, p.y);
                if (oe == null || !oe.implementsOEInventory()) {
                    fail(failures, "wg-arrival", new IllegalStateException(chest.getStringID() + " sem inventario"));
                    return;
                }
                ((necesse.entity.objectEntity.interfaces.OEInventory) oe).getInventory().setItem(0, new InventoryItem("coin", 7));
            }
            multi.placeObject(level, 0, anchor.x, anchor.y, 0, false);
            necesse.entity.objectEntity.LadderDownObjectEntity.clearAndPlaceLadder(server, level, cx, cy, up.getID(), true);
            if (level.getObjectID(cx, cy) != up.getID()) fail(failures, "wg-arrival", new IllegalStateException("escada nao foi colocada"));
            for (Point p : new Point[]{playerChest, worldChest}) {
                String which = (p == playerChest ? "colocado pelo jogador" : "gerado") + " em " + p.x + "," + p.y;
                necesse.entity.objectEntity.ObjectEntity oe = level.entityManager.getObjectEntity(p.x, p.y);
                if (level.getObjectID(p.x, p.y) != chest.getID()) {
                    fail(failures, "wg-arrival", new IllegalStateException("bau " + which + " foi limpo"));
                } else if (oe == null || !oe.implementsOEInventory()
                        || !hasItems(((necesse.entity.objectEntity.interfaces.OEInventory) oe).getInventory())) {
                    fail(failures, "wg-arrival", new IllegalStateException("bau " + which + " perdeu os itens"));
                }
            }
            final int fx = anchor.x, fy = anchor.y;
            boolean whole = level.getObjectID(fx, fy) == multi.getID() && multi.getMultiTile(level, 0, fx, fy).streamIDs(fx, fy)
                    .allMatch(e -> level.getObjectID(0, e.tileX, e.tileY) == e.value);
            if (!whole) fail(failures, "wg-arrival", new IllegalStateException(multi.getStringID() + " atravessando o anel ficou pela metade"));
        } finally {
            for (int i = 0; i < size; i++) {
                for (int j = 0; j < size; j++) {
                    int x = cx - r + i, y = cy - r + j;
                    level.setTile(x, y, oldTiles[i][j]);
                    for (int l = 0; l < layers; l++) {
                        level.objectLayer.setObject(l, x, y, oldObjects[i][j][l]);
                        level.objectLayer.setObjectRotation(l, x, y, oldRotations[i][j][l]);
                        level.objectLayer.setIsPlayerPlaced(l, x, y, oldPlaced[i][j][l]);
                    }
                }
            }
        }
    }

    /** stats: changed tiles, changed objects, drawn chests with items, empty drawn chests, mobs. */
    private static void testWorldGenRegion(Level level, long key, String mode, int tx, int ty, int[] stats, Map<String, Integer> failures, Consumer<String> log) {
        int rx = level.regionManager.getRegionCoordByTile(tx);
        int ry = level.regionManager.getRegionCoordByTile(ty);
        if (level.regionManager.isRegionGenerated(rx, ry)) {
            // a second srs test in the same world: the first one generated the region (it may be unloaded and saved since)
            log.accept("Mundo: regiao de teste " + rx + "x" + ry + " ja gerada (srs test repetido?), pulada");
            return;
        }
        int before = WorldGenRandomizer.processedRegions();
        int errorsBefore = WorldGenRandomizer.errors();
        WorldGenRandomizer.lastOriginals.clear();
        WorldGenRandomizer.lastKept.clear();
        WorldGenRandomizer.lastPreserved.clear();
        WorldGenRandomizer.debug = true;
        try {
            level.regionManager.ensureTileIsLoaded(tx, ty);
        } finally {
            WorldGenRandomizer.debug = false;
        }
        if (WorldGenRandomizer.processedRegions() <= before) {
            fail(failures, "wg-region", new IllegalStateException("processedRegions nao mudou (" + before + ")"));
            return;
        }
        if (WorldGenRandomizer.errors() > errorsBefore) {
            fail(failures, "wg-region", new IllegalStateException((WorldGenRandomizer.errors() - errorsBefore) + " excecoes ao processar"));
        }
        necesse.level.maps.regionSystem.Region region = level.regionManager.getRegion(rx, ry, false);
        int x0 = region.tileXOffset;
        int y0 = region.tileYOffset;
        int x1 = x0 + region.tileWidth;
        int y1 = y0 + region.tileHeight;
        int layers = necesse.engine.registries.ObjectLayerRegistry.getTotalLayers();

        int changedTiles = 0, changedObjects = 0, mismatch = 0, invalid = 0, broken = 0, modeBad = 0, preservedBad = 0;
        int chestsFull = 0, chestsEmpty = 0, chestsBad = 0;
        String firstMismatch = null;
        String firstPreserved = null;
        String firstMode = null;
        Set<String> badChests = new TreeSet<>();
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                Point p = new Point(x, y);
                int[] orig = WorldGenRandomizer.lastOriginals.get(p);
                if (orig == null) {
                    mismatch++;
                    if (firstMismatch == null) firstMismatch = x + "," + y + " sem original gravado";
                    continue;
                }
                int curTile = level.getTileID(x, y);
                int curObj = level.getObjectID(x, y);
                GameObject origObj = ObjectRegistry.getObject(orig[1]);
                GameObject cur = ObjectRegistry.getObject(curObj);
                if (curTile != orig[0]) changedTiles++;
                if (curObj != orig[1]) changedObjects++;
                boolean kept = WorldGenRandomizer.lastKept.contains(p);
                boolean preserved = WorldGenRandomizer.lastPreserved.contains(p);

                // wg-mode: protected objects and preserved blocks (multi-tile, chests with items...) never change, apart
                // from the game's own rules: water touching new lava turns into rock, an object next to new water
                // that can't stand on a shore is removed
                boolean gameRuleTile = curTile == necesse.engine.registries.TileRegistry.getTileID("rocktile") && touchesLava(level, x, y);
                boolean gameRuleObject = curObj == 0 && !origObj.isValid(level, 0, x, y);
                if ((WorldGenPools.isProtectedObject(origObj) || preserved)
                        && ((curObj != orig[1] && !gameRuleObject) || (preserved && curTile != orig[0] && !gameRuleTile))) {
                    preservedBad++;
                    if (firstPreserved == null) {
                        firstPreserved = x + "," + y + ": " + necesse.engine.registries.TileRegistry.getTile(orig[0]).getStringID() + "/"
                                + origObj.getStringID() + " -> " + level.getTile(x, y).getStringID() + "/" + cur.getStringID();
                    }
                } else if ((WorldGenPools.isProtectedObject(origObj) || preserved) && (curObj != orig[1] || curTile != orig[0])) {
                    log.accept("Mundo: bloco preservado mudado pelas regras do jogo em " + x + "," + y + ": "
                            + necesse.engine.registries.TileRegistry.getTile(orig[0]).getStringID() + "/" + origObj.getStringID() + " -> "
                            + level.getTile(x, y).getStringID() + "/" + cur.getStringID());
                }

                // wg-multitile: every piece of a multi-tile object is there
                for (int layer = 0; layer < layers; layer++) {
                    GameObject o = level.getObject(layer, x, y);
                    if (o.getID() == 0 || !o.isMultiTile()) continue;
                    final int fl = layer;
                    boolean whole = o.getMultiTile(level, layer, x, y).streamIDs(x, y)
                            .allMatch(e -> level.getObjectID(fl, e.tileX, e.tileY) == e.value);
                    if (!whole) broken++;
                }

                if (kept) continue;
                // wg-match
                int expectedTile = WorldGenRandomizer.decideTile(key, x, y, necesse.engine.registries.TileRegistry.getTile(orig[0]), origObj);
                int expectedObj = WorldGenRandomizer.decideObject(key, x, y, origObj);
                // the game's own rule: water touching lava turns into rock when the region is checked
                boolean quenched = curTile == necesse.engine.registries.TileRegistry.getTileID("rocktile") && touchesLava(level, x, y)
                        && (necesse.engine.registries.TileRegistry.getTile(expectedTile) instanceof necesse.level.gameTile.WaterTile
                        || necesse.engine.registries.TileRegistry.getTile(expectedTile) instanceof necesse.level.gameTile.SpiritWaterTile);
                boolean objOk = curObj == expectedObj || (curObj == 0 && (quenched || !ObjectRegistry.getObject(expectedObj).isValid(level, 0, x, y)));
                if ((curTile != expectedTile && !quenched) || !objOk) {
                    mismatch++;
                    if (firstMismatch == null) {
                        firstMismatch = x + "," + y + ": chao " + curTile + " esperado " + expectedTile + ", objeto " + cur.getStringID()
                                + " esperado " + ObjectRegistry.getObject(expectedObj).getStringID();
                    }
                }
                // wg-invalid
                if (curObj != 0 && !cur.isValid(level, 0, x, y)) invalid++;
                // wg-chest
                if (curObj != 0 && WorldGenPools.isChest(cur) && ("total".equals(mode) || curObj != orig[1])) {
                    necesse.entity.objectEntity.ObjectEntity oe = level.entityManager.getObjectEntity(x, y);
                    if (oe == null || !oe.implementsOEInventory()) {
                        chestsBad++;
                        badChests.add(cur.getStringID());
                    } else if (hasItems(((necesse.entity.objectEntity.interfaces.OEInventory) oe).getInventory())) {
                        chestsFull++;
                    } else {
                        chestsEmpty++;
                    }
                }
                // wg-mode (walls): only walls and rocks change (a painting or wall candle falls when the wall behind it
                // became a rock: the game removes it, without drops, when it checks the new region)
                if ("walls".equals(mode) && (curTile != orig[0] || (curObj != orig[1] && !WorldGenPools.walls().contains(origObj) && !gameRuleObject))) {
                    modeBad++;
                    if (firstMode == null) firstMode = x + "," + y + ": " + necesse.engine.registries.TileRegistry.getTile(orig[0]).getStringID() + "/" + origObj.getStringID() + " -> " + level.getTile(x, y).getStringID() + "/" + cur.getStringID();
                }
            }
        }
        if (mismatch > 0) fail(failures, "wg-match", new IllegalStateException(mismatch + " blocos diferentes, ex. " + firstMismatch));
        if (invalid > 0) fail(failures, "wg-invalid", new IllegalStateException(invalid + " objetos invalidos no seu bloco"));
        if (broken > 0) fail(failures, "wg-multitile", new IllegalStateException(broken + " objetos multi-bloco pela metade"));
        if (chestsBad > 0) fail(failures, "wg-chest", new IllegalStateException(chestsBad + " baus sem inventario: " + badChests));
        if (modeBad > 0) fail(failures, "wg-mode", new IllegalStateException(modeBad + " blocos mudaram fora de paredes/rochas, ex. " + firstMode));
        if (preservedBad > 0) fail(failures, "wg-mode", new IllegalStateException(preservedBad + " objetos preservados mudaram, ex. " + firstPreserved));

        // wg-safe: around every mob of the test region
        List<Mob> mobs = new ArrayList<>();
        synchronized (level.entityManager.lock) {
            for (Mob m : level.entityManager.mobs.getInRegion(rx, ry)) mobs.add(m);
        }

        // wg-kept: blocks left out of the decisions never change, except the walkable rings around the spawn,
        // ladders/entrances/exits and the mobs (altars, pedestals, burned trees, arrow traps... get no ring); the
        // game's own rules (water touching lava turns into rock, an object that can't stand there falls) are allowed
        Set<Point> rings = new HashSet<>();
        Point spawnAt = level.getWorldEntity().spawnTile;
        if (spawnAt != null && level.getIdentifier().equals(level.getWorldEntity().spawnLevelIdentifier)) addRing(rings, spawnAt.x, spawnAt.y);
        for (Mob m : mobs) addRing(rings, m.getTileX(), m.getTileY());
        // ladders and entrances inside the region and on the border of a loaded neighbour (their rings reach in)
        for (int x = x0 - 1; x <= x1; x++) {
            for (int y = y0 - 1; y <= y1; y++) {
                if (WorldGenPools.isEntrance(level.getObject(x, y))) addRing(rings, x, y);
            }
        }
        int keptBad = 0;
        String firstKept = null;
        int rockTile = necesse.engine.registries.TileRegistry.getTileID("rocktile");
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                Point p = new Point(x, y);
                int[] orig = WorldGenRandomizer.lastOriginals.get(p);
                if (orig == null || !WorldGenRandomizer.lastKept.contains(p) || rings.contains(p)) continue;
                int curTile = level.getTileID(x, y);
                boolean changed = curTile != orig[0] && !(curTile == rockTile && touchesLava(level, x, y));
                String what = null;
                for (int layer = 0; layer < layers && layer + 1 < orig.length; layer++) {
                    int curL = level.getObjectID(layer, x, y);
                    if (curL == orig[1 + layer]) continue;
                    if (curL == 0 && !ObjectRegistry.getObject(orig[1 + layer]).isValid(level, layer, x, y)) continue;
                    changed = true;
                    what = "camada " + layer + " " + ObjectRegistry.getObject(orig[1 + layer]).getStringID() + " -> " + ObjectRegistry.getObject(curL).getStringID();
                }
                if (changed) {
                    keptBad++;
                    if (firstKept == null) {
                        firstKept = x + "," + y + ": " + (what != null ? what : "chao " + necesse.engine.registries.TileRegistry.getTile(orig[0]).getStringID()
                                + " -> " + level.getTile(x, y).getStringID());
                    }
                }
            }
        }
        if (keptBad > 0) fail(failures, "wg-kept", new IllegalStateException(keptBad + " blocos mantidos mudaram fora dos aneis seguros, ex. " + firstKept));
        for (Mob m : mobs) {
            String bad = unsafeAround(level, m.getTileX(), m.getTileY(), region, WorldGenRandomizer.lastPreserved, false);
            if (bad != null) fail(failures, "wg-safe", new IllegalStateException(m.getStringID() + " em " + m.getTileX() + "," + m.getTileY() + ": " + bad));
        }

        // wg-reload: saved, unloaded and loaded again from the save, without being processed again
        int[] snapshot = regionSnapshot(level, x0, y0, x1, y1, layers);
        WorldGenRandomizer.lastOriginals.clear();
        WorldGenRandomizer.debug = true;
        try {
            if (!level.regionManager.unloadRegion(rx, ry)) {
                fail(failures, "wg-reload", new IllegalStateException("regiao nao descarregou"));
            } else {
                level.regionManager.ensureTileIsLoaded(tx, ty);
                if (WorldGenRandomizer.lastOriginals.containsKey(new Point(tx, ty))) {
                    fail(failures, "wg-reload", new IllegalStateException("regiao foi gerada de novo em vez de carregada"));
                }
                int[] again = regionSnapshot(level, x0, y0, x1, y1, layers);
                int diff = 0;
                for (int i = 0; i < snapshot.length; i++) if (snapshot[i] != again[i]) diff++;
                if (diff > 0) fail(failures, "wg-reload", new IllegalStateException(diff + " valores diferentes depois de recarregar"));
            }
        } finally {
            WorldGenRandomizer.debug = false;
        }

        stats[0] += changedTiles;
        stats[1] += changedObjects;
        stats[2] += chestsFull;
        stats[3] += chestsEmpty;
        stats[4] += mobs.size();
        stats[5] = 31 * stats[5] + java.util.Arrays.hashCode(snapshot);
    }

    /** Test runs of {@link #testWorldGenDungeons} in this session: each run uses level identifiers of its own. */
    private static int wgdRuns;

    /**
     * 19, stage 2: generates a Dungeon and a Temple in memory (identifiers of the test, never added to the world nor
     * saved: a level the server doesn't hold has no server, so it neither reads nor writes region files), with the
     * debug record on, and checks them; then the boss arenas, which must be left alone.
     */
    private static void testWorldGenDungeons(Server server, Map<String, Integer> failures, Consumer<String> log) {
        necesse.engine.world.WorldEntity world = server.world.worldEntity;
        String mode = SRS.settings().worldGenMode == null ? "respectful" : SRS.settings().worldGenMode.toLowerCase(java.util.Locale.ROOT);
        int run = ++wgdRuns;
        if (!SRS.settings().worldGenDungeons) {
            // wgd-off: nothing runs with the option off
            int before = WorldGenRandomizer.processedLevels();
            Level off = new necesse.level.maps.biomes.dungeon.DungeonLevel(new necesse.engine.util.LevelIdentifier("srstest-dungeonoff" + run), world);
            off.dispose();
            if (WorldGenRandomizer.processedLevels() != before) {
                fail(failures, "wgd-off", new IllegalStateException("dungeon processada com worldGenDungeons desligado"));
            }
            log.accept("Dungeon/Templo: opcao desligada, dungeon de teste nao processada (" + WorldGenRandomizer.processedLevels() + " niveis processados)");
            return;
        }
        int layers = necesse.engine.registries.ObjectLayerRegistry.getTotalLayers();
        int[] dungeonStats = new int[3];
        int[] templeStats = new int[3];
        List<String> notes = new ArrayList<>();
        for (int which = 0; which < 2; which++) {
            boolean temple = which == 1;
            String name = temple ? "templo" : "dungeon";
            necesse.engine.util.LevelIdentifier id = new necesse.engine.util.LevelIdentifier("srstest-" + name + run);
            Level level = generateTestLevel(temple, id, world, failures);
            if (level == null) continue;
            try {
                checkTestLevel(level, temple, mode, temple ? templeStats : dungeonStats, notes, failures);
                // wgd-deterministic: the same identifier gives the same level
                int[] first = regionSnapshot(level, 0, 0, level.tileWidth, level.tileHeight, layers);
                Level again = temple ? necesse.level.maps.biomes.temple.TempleLevel.generateNew(id, world)
                        : new necesse.level.maps.biomes.dungeon.DungeonLevel(id, world);
                try {
                    int[] second = regionSnapshot(again, 0, 0, again.tileWidth, again.tileHeight, layers);
                    int diff = 0;
                    for (int i = 0; i < Math.min(first.length, second.length); i++) if (first[i] != second[i]) diff++;
                    if (first.length != second.length || diff > 0) {
                        fail(failures, "wgd-deterministic", new IllegalStateException(name + ": " + diff + " valores diferentes ("
                                + first.length + " e " + second.length + ")"));
                    }
                } finally {
                    again.dispose();
                }
                (temple ? templeStats : dungeonStats)[2] = java.util.Arrays.hashCode(first);
                // after the snapshot above: this one changes the level
                if (!temple && !"total".equals(mode)) testRepair(level, notes, failures);
            } finally {
                level.dispose();
            }
        }

        // wgd-arena: the boss arenas are never processed, neither by their generation nor when handed to processLevel
        int before = WorldGenRandomizer.processedLevels();
        Level dungeonArena = new necesse.level.maps.biomes.dungeon.DungeonArenaLevel(new necesse.engine.util.LevelIdentifier("srstest-dungeon" + run + "-arena"), world);
        WorldGenRandomizer.processLevel(dungeonArena);
        dungeonArena.dispose();
        Level templeArena = new necesse.level.maps.biomes.temple.TempleArenaLevel(new necesse.engine.util.LevelIdentifier("srstest-templo" + run + "-arena"), world);
        WorldGenRandomizer.processLevel(templeArena);
        templeArena.dispose();
        if (WorldGenRandomizer.processedLevels() != before) {
            fail(failures, "wgd-arena", new IllegalStateException((WorldGenRandomizer.processedLevels() - before) + " arenas processadas"));
        }

        log.accept("Dungeon/Templo: " + String.join("; ", notes));
        log.accept("Dungeon/Templo (" + mode + "): " + dungeonStats[0] + " chaos e " + dungeonStats[1] + " objetos trocados na dungeon, "
                + templeStats[0] + " e " + templeStats[1] + " no templo, assinatura " + Integer.toHexString(31 * dungeonStats[2] + templeStats[2]));
    }

    /** wgd-processed: a Dungeon or Temple generated with the debug record on; processed once, without errors. */
    private static Level generateTestLevel(boolean temple, necesse.engine.util.LevelIdentifier id, necesse.engine.world.WorldEntity world, Map<String, Integer> failures) {
        int before = WorldGenRandomizer.processedLevels();
        int errorsBefore = WorldGenRandomizer.errors();
        startWorldGenRecord();
        Level level;
        try {
            level = temple ? necesse.level.maps.biomes.temple.TempleLevel.generateNew(id, world) : new necesse.level.maps.biomes.dungeon.DungeonLevel(id, world);
        } finally {
            WorldGenRandomizer.debug = false;
        }
        String name = temple ? "templo" : "dungeon";
        if (WorldGenRandomizer.errors() > errorsBefore) {
            fail(failures, "wgd-processed", new IllegalStateException(name + ": " + (WorldGenRandomizer.errors() - errorsBefore) + " excecoes ao processar"));
        }
        if (WorldGenRandomizer.processedLevels() != before + 1) {
            fail(failures, "wgd-processed", new IllegalStateException(name + ": processedLevels foi de " + before + " para " + WorldGenRandomizer.processedLevels()));
            level.dispose();
            return null;
        }
        return level;
    }

    /** wgd-match, wgd-ring, wgd-path and wgd-shrine on a level just generated. stats: changed tiles, changed objects. */
    private static void checkTestLevel(Level level, boolean temple, String mode, int[] stats, List<String> notes, Map<String, Integer> failures) {
        String name = temple ? "templo" : "dungeon";
        long key = WorldGenRandomizer.levelKey(level);
        int layers = necesse.engine.registries.ObjectLayerRegistry.getTotalLayers();
        int rockTile = necesse.engine.registries.TileRegistry.getTileID("rocktile");
        int exitID = ObjectRegistry.getObjectID(temple ? "templeexit" : "dungeonexit");
        int entranceID = ObjectRegistry.getObjectID(temple ? "templeentrance" : "dungeonentrance");
        Set<Integer> epic = new HashSet<>();
        for (String id : necesse.inventory.lootTable.presets.PaintingSelectionTable.epicPaintings.keySet()) epic.add(ObjectRegistry.getObjectID(id));

        int mismatch = 0, invalid = 0;
        String firstMismatch = null;
        String firstInvalid = null;
        Point exit = null;
        Point painting = null;
        List<Point> entrances = new ArrayList<>();
        Set<Point> targets = new HashSet<>();
        for (int x = 0; x < level.tileWidth; x++) {
            for (int y = 0; y < level.tileHeight; y++) {
                Point p = new Point(x, y);
                int[] orig = WorldGenRandomizer.lastOriginals.get(p);
                if (orig == null) {
                    mismatch++;
                    if (firstMismatch == null) firstMismatch = x + "," + y + " sem original gravado";
                    continue;
                }
                int curTile = level.getTileID(x, y);
                int curObj = level.getObjectID(x, y);
                GameObject cur = ObjectRegistry.getObject(curObj);
                if (curTile != orig[0]) stats[0]++;
                if (curObj != orig[1]) stats[1]++;
                if (curObj == exitID && exit == null) exit = p;
                if (curObj == entranceID) targets.add(p);
                if (WorldGenPools.isEntrance(cur)) entrances.add(p);
                for (int layer = 0; layer < layers && layer + 1 < orig.length; layer++) {
                    if (painting == null && epic.contains(orig[1 + layer])) painting = p;
                }
                if (curObj != 0 && !WorldGenRandomizer.lastPreserved.contains(p) && !cur.isValid(level, 0, x, y)) {
                    invalid++;
                    if (firstInvalid == null) firstInvalid = cur.getStringID() + " em " + x + "," + y;
                }
                // kept blocks are left out of the decisions; the path repair put its blocks back as generated
                if (WorldGenRandomizer.lastKept.contains(p) || WorldGenRandomizer.lastRepaired.contains(p)) continue;
                // wgd-match: the same decisions and tolerances as wg-match
                String bad = decisionMismatch(level, key, p, orig, rockTile);
                if (bad != null) {
                    mismatch++;
                    if (firstMismatch == null) firstMismatch = bad;
                }
            }
        }
        if (mismatch > 0) fail(failures, "wgd-match", new IllegalStateException(name + ": " + mismatch + " blocos diferentes, ex. " + firstMismatch));
        // wgd-invalid: no object left where it can't stand outside the preserved blocks (the level pass checks them
        // all again at the end, and the neighbours of each one it removes)
        if (invalid > 0) fail(failures, "wgd-invalid", new IllegalStateException(name + ": " + invalid + " objetos invalidos no seu bloco, ex. " + firstInvalid));

        // wgd-ring: every entrance/exit and every mob of the level stands in a walkable 3x3
        if (exit == null) fail(failures, "wgd-ring", new IllegalStateException(name + ": sem " + ObjectRegistry.getObject(exitID).getStringID()));
        List<Mob> mobs = new ArrayList<>();
        synchronized (level.entityManager.lock) {
            for (Mob m : level.entityManager.mobs) if (!m.removed()) mobs.add(m);
        }
        for (Point e : entrances) {
            String bad = unsafeAround(level, e.x, e.y, null, WorldGenRandomizer.lastPreserved, false);
            if (bad != null) fail(failures, "wgd-ring", new IllegalStateException(name + ": " + level.getObject(e.x, e.y).getStringID() + " em " + e.x + "," + e.y + ": " + bad));
        }
        for (Mob m : mobs) {
            String bad = unsafeAround(level, m.getTileX(), m.getTileY(), null, WorldGenRandomizer.lastPreserved, false);
            if (bad != null) fail(failures, "wgd-ring", new IllegalStateException(name + ": " + m.getStringID() + " em " + m.getTileX() + "," + m.getTileY() + ": " + bad));
        }

        // wgd-path: the modes that keep the layout keep a walkable path from the exit to the arena entrance (the
        // vanilla Dungeon's own path crosses pressure plates, so air alone is only logged)
        String path = "caminho nao conferido (" + mode + ")";
        if (!"total".equals(mode) && exit != null) {
            if (targets.isEmpty()) {
                fail(failures, "wgd-path", new IllegalStateException(name + ": sem " + ObjectRegistry.getObject(entranceID).getStringID()));
            } else {
                final Level l = level;
                boolean origAir = freePath(level, exit, targets, (x, y) -> originalObject(x, y).getID() == 0);
                boolean origWalk = freePath(level, exit, targets, (x, y) -> walkable(originalObject(x, y)));
                boolean air = freePath(level, exit, targets, (x, y) -> l.getObjectID(x, y) == 0);
                boolean walk = freePath(level, exit, targets, (x, y) -> walkable(l.getObject(x, y)));
                path = "caminho da saida ate a entrada da arena: original so por ar " + yes(origAir) + ", andando " + yes(origWalk)
                        + (origAir || !origWalk ? "" : " (objetos andaveis na borda do ar: " + walkableBorder(level, exit) + ")")
                        + "; agora so por ar " + yes(air) + ", andando " + yes(walk);
                if (!walk) fail(failures, "wgd-path", new IllegalStateException(name + ": sem caminho andando de " + exit.x + "," + exit.y + " ate " + targets));
            }
        }

        // wgd-shrine: the Temple's shrine (5x6 around its epic painting) is exactly as generated
        String shrine = "";
        if (temple) {
            if (painting == null) {
                shrine = ", santuario nao encontrado (pulado)";
            } else {
                int bad = 0;
                String firstBad = null;
                int sx = painting.x - WorldGenRandomizer.SHRINE_LEFT;
                int sy = painting.y - WorldGenRandomizer.SHRINE_TOP;
                for (int x = sx; x < sx + WorldGenRandomizer.SHRINE_WIDTH; x++) {
                    for (int y = sy; y < sy + WorldGenRandomizer.SHRINE_HEIGHT; y++) {
                        int[] orig = WorldGenRandomizer.lastOriginals.get(new Point(x, y));
                        boolean same = orig != null && level.getTileID(x, y) == orig[0];
                        for (int layer = 0; same && layer < layers && layer + 1 < orig.length; layer++) {
                            same = level.getObjectID(layer, x, y) == orig[1 + layer];
                        }
                        if (!same) {
                            bad++;
                            if (firstBad == null) firstBad = x + "," + y;
                        }
                    }
                }
                int size = WorldGenRandomizer.SHRINE_WIDTH * WorldGenRandomizer.SHRINE_HEIGHT;
                if (bad > 0) fail(failures, "wgd-shrine", new IllegalStateException(bad + " de " + size + " blocos do santuario mudaram, ex. " + firstBad));
                // the preset's door is on its bottom row, below the painting: the rectangle is where the preset was applied
                Point doorAt = new Point(painting.x, sy + WorldGenRandomizer.SHRINE_HEIGHT - 1);
                int[] door = WorldGenRandomizer.lastOriginals.get(doorAt);
                if (door == null || door[1] != ObjectRegistry.getObjectID("sandstonedoor")) {
                    fail(failures, "wgd-shrine", new IllegalStateException("sem a porta do santuario em " + doorAt.x + "," + doorAt.y));
                }
                shrine = ", santuario em " + sx + "," + sy + " (" + ObjectRegistry.getObject(level.getObjectID(painting.x, painting.y)).getStringID()
                        + " na camada " + paintingLayer(level, painting, epic) + ")";
            }
        }
        notes.add(name + " " + level.tileWidth + "x" + level.tileHeight + ": " + entrances.size() + " entradas/saidas, " + mobs.size() + " mobs, "
                + invalid + " objetos invalidos no seu bloco, " + WorldGenRandomizer.lastRepaired.size() + " blocos do caminho restaurados, "
                + path + shrine);
    }

    /**
     * wgd-match and wgi-match on a block left to the decisions: null when its tile and base object are what the
     * decisions give for its original ({@code orig}, as recorded), else what differs. Tolerances: water next to lava
     * turned into rock (the game's tile rule; the per-region pass runs it against the neighbours as they are then, so
     * the lava may be an original tile of a region processed later, since drawn into something else), and a drawn
     * object that is air because it can't stand there or the validity pass removed it (an object that needs its
     * neighbours may have fallen while a neighbour that fell after it was still there, and be valid again by now).
     */
    private static String decisionMismatch(Level level, long key, Point p, int[] orig, int rockTile) {
        int x = p.x;
        int y = p.y;
        int curTile = level.getTileID(x, y);
        int curObj = level.getObjectID(x, y);
        GameObject origObj = ObjectRegistry.getObject(orig[1]);
        int expectedTile = WorldGenRandomizer.decideTile(key, x, y, necesse.engine.registries.TileRegistry.getTile(orig[0]), origObj);
        int expectedObj = WorldGenRandomizer.decideObject(key, x, y, origObj);
        boolean quenched = curTile == rockTile && (touchesLava(level, x, y) || touchedLava(x, y))
                && (necesse.engine.registries.TileRegistry.getTile(expectedTile) instanceof necesse.level.gameTile.WaterTile
                || necesse.engine.registries.TileRegistry.getTile(expectedTile) instanceof necesse.level.gameTile.SpiritWaterTile);
        GameObject expected = ObjectRegistry.getObject(expectedObj);
        boolean objOk = curObj == expectedObj || (curObj == 0 && (quenched || !expected.isValid(level, 0, x, y)
                || WorldGenRandomizer.lastInvalidated.contains(p)));
        if ((curTile == expectedTile || quenched) && objOk) return null;
        return x + "," + y + ": chao " + curTile + " esperado " + expectedTile + ", objeto " + ObjectRegistry.getObject(curObj).getStringID()
                + " esperado " + expected.getStringID();
    }

    /** Test runs of {@link #testWorldGenIncursions} in this session: each run uses level identifiers of its own. */
    private static int wgiRuns;
    /**
     * The test incursions, {biome, mission}: an extraction on every biome that generates extraction objects (all 9 cave
     * and castle biomes), the Settlement Ruins with its own ascended mission (it counts the pylons), and one hunt.
     */
    private static final String[][] INCURSION_TESTS = {{"slimecave", "extracao"}, {"graveyard", "extracao"},
            {"spidercastle", "extracao"}, {"forestcave", "extracao"}, {"scrapyard", "extracao"}, {"snowcave", "extracao"},
            {"swampcave", "extracao"}, {"crystalhollow", "extracao"}, {"desertcave", "extracao"},
            {"settlementruins", "ascensao"}, {"slimecave", "caca"}};

    /**
     * 19, stage 3: generates every incursion in memory through the hooked path (a mission's getNewIncursionLevel), with
     * identifiers of the test and fixed incursion unique IDs (the generation is seeded by them), never added to the world
     * nor saved, with the debug record on, and checks them; then the Moon and Sun arenas, which must be left alone. The
     * missions make the level a server level: its region files manager only checks that no file exists for the test
     * identifier, and an incursion level is never deleted on dispose (it should save), so nothing is read or written.
     * The Settlement Ruins copies the area around an altar: here, a level in memory filled from an unprocessed slime
     * cave, so the real world is never read.
     */
    private static void testWorldGenIncursions(Server server, Map<String, Integer> failures, Consumer<String> log) {
        necesse.engine.world.WorldEntity world = server.world.worldEntity;
        String mode = SRS.settings().worldGenMode == null ? "respectful" : SRS.settings().worldGenMode.toLowerCase(java.util.Locale.ROOT);
        int run = ++wgiRuns;
        if (!SRS.settings().worldGenIncursions) {
            // wgi-off: nothing runs with the option off
            int before = WorldGenRandomizer.processedIncursions();
            Level off = newIncursion(server, world, "slimecave", "extracao", "srstest-incursao-off" + run, null, new necesse.level.maps.incursion.AltarData());
            try {
                if (WorldGenRandomizer.processedIncursions() != before) {
                    fail(failures, "wgi-off", new IllegalStateException("incursao processada com worldGenIncursions desligado"));
                }
            } finally {
                off.dispose();
            }
            log.accept("Incursoes: opcao desligada, incursao de teste nao processada (" + WorldGenRandomizer.processedIncursions() + " incursoes processadas)");
            return;
        }
        int layers = necesse.engine.registries.ObjectLayerRegistry.getTotalLayers();
        // changed tiles, changed objects, mission objects kept, signature, ore blocks kept, protected blocks
        int[] stats = new int[6];
        int levels = 0;
        List<String> notes = new ArrayList<>();
        Level ruinsSource = null;
        try {
            for (String[] test : INCURSION_TESTS) {
                String biome = test[0];
                String mission = test[1];
                String name = biome + "-" + mission;
                // one incursion with the bigger arena perk, so the wider circle is checked too
                necesse.level.maps.incursion.AltarData altarData = new necesse.level.maps.incursion.AltarData();
                if (biome.equals("spidercastle")) altarData.obtainPerk(necesse.engine.registries.IncursionPerksRegistry.BIGGER_ARENA);
                necesse.entity.objectEntity.FallenAltarObjectEntity altar = null;
                if (biome.equals("settlementruins")) {
                    ruinsSource = ruinsSource(server, world, run);
                    if (ruinsSource == null) {
                        notes.add("ruinas de assentamento puladas (precisa de altar)");
                        log.accept("Incursoes: ruinas de assentamento puladas (precisa de altar)");
                        continue;
                    }
                    altar = new necesse.entity.objectEntity.FallenAltarObjectEntity(ruinsSource, ruinsSource.tileWidth / 2, ruinsSource.tileHeight / 2);
                }
                String id = "srstest-incursao-" + name + run;
                int before = WorldGenRandomizer.processedIncursions();
                int errorsBefore = WorldGenRandomizer.errors();
                startWorldGenRecord();
                necesse.level.maps.IncursionLevel level;
                try {
                    level = newIncursion(server, world, biome, mission, id, altar, altarData);
                } finally {
                    WorldGenRandomizer.debug = false;
                }
                try {
                    // wgi-processed: once, without errors
                    if (WorldGenRandomizer.errors() > errorsBefore) {
                        fail(failures, "wgi-processed", new IllegalStateException(name + ": " + (WorldGenRandomizer.errors() - errorsBefore) + " excecoes ao processar"));
                    }
                    if (WorldGenRandomizer.processedIncursions() != before + 1) {
                        fail(failures, "wgi-processed", new IllegalStateException(name + ": processedIncursions foi de " + before + " para "
                                + WorldGenRandomizer.processedIncursions()));
                        continue;
                    }
                    levels++;
                    checkIncursion(level, name, mission, altarData, mode, stats, notes, failures);
                    // wgi-deterministic: the same identifier and data (same unique ID) give the same level
                    int[] first = regionSnapshot(level, 0, 0, level.tileWidth, level.tileHeight, layers);
                    java.util.Map<Point, int[]> firstOriginals = new java.util.HashMap<>(WorldGenRandomizer.lastOriginals);
                    startWorldGenRecord();
                    Level again;
                    try {
                        again = newIncursion(server, world, biome, mission, id, altar, altarData);
                    } finally {
                        WorldGenRandomizer.debug = false;
                    }
                    try {
                        int[] second = regionSnapshot(again, 0, 0, again.tileWidth, again.tileHeight, layers);
                        int diff = 0;
                        for (int i = 0; i < Math.min(first.length, second.length); i++) if (first[i] != second[i]) diff++;
                        if (first.length != second.length || diff > 0) {
                            // tells the game's generation apart from the drawing: blocks already different as generated
                            int generated = 0;
                            for (java.util.Map.Entry<Point, int[]> e : firstOriginals.entrySet()) {
                                if (!java.util.Arrays.equals(e.getValue(), WorldGenRandomizer.lastOriginals.get(e.getKey()))) generated++;
                            }
                            fail(failures, "wgi-deterministic", new IllegalStateException(name + ": " + diff + " valores diferentes ("
                                    + first.length + " e " + second.length + "), " + generated + " blocos ja diferentes como o jogo os gerou"));
                        }
                    } finally {
                        again.dispose();
                    }
                    stats[3] = 31 * stats[3] + java.util.Arrays.hashCode(first);
                } finally {
                    level.dispose();
                }
            }
        } finally {
            if (ruinsSource != null) ruinsSource.dispose();
        }

        // wgi-excluded: the Moon and Sun arenas are never processed, neither by their generation nor when handed over
        int before = WorldGenRandomizer.processedIncursions();
        for (String biome : new String[]{"moonarena", "sunarena"}) {
            necesse.level.maps.incursion.AltarData altarData = new necesse.level.maps.incursion.AltarData();
            necesse.level.maps.IncursionLevel arena = newIncursion(server, world, biome, "caca", "srstest-incursao-" + biome + run, null, altarData);
            try {
                WorldGenRandomizer.processIncursion(arena, altarData);
            } finally {
                arena.dispose();
            }
        }
        if (WorldGenRandomizer.processedIncursions() != before) {
            fail(failures, "wgi-excluded", new IllegalStateException((WorldGenRandomizer.processedIncursions() - before) + " arenas da Lua/Sol processadas"));
        }

        log.accept("Incursoes: " + String.join("; ", notes));
        log.accept("Incursoes (" + mode + "): " + levels + " niveis, " + stats[0] + " chaos e " + stats[1] + " objetos trocados, "
                + stats[2] + " objetos de missao mantidos, " + stats[4] + " minerios mantidos, " + stats[5] + " blocos protegidos, assinatura "
                + Integer.toHexString(stats[3]));
    }

    /**
     * An incursion generated through a mission's getNewIncursionLevel (the hooked path): {@code mission} is "extracao",
     * "ascensao" or "caca". The unique ID is fixed by biome and mission and the ore vein order is reset, so the same test
     * always generates the same level.
     */
    private static necesse.level.maps.IncursionLevel newIncursion(Server server, necesse.engine.world.WorldEntity world, String biomeID, String mission,
                                                                  String id, necesse.entity.objectEntity.FallenAltarObjectEntity altar,
                                                                  necesse.level.maps.incursion.AltarData altarData) {
        necesse.level.maps.incursion.IncursionBiome biome = necesse.engine.registries.IncursionBiomeRegistry.getBiome(biomeID);
        necesse.level.maps.incursion.BiomeMissionIncursionData data;
        if ("extracao".equals(mission)) {
            data = new necesse.level.maps.incursion.BiomeExtractionIncursionData(1F, biome, 1);
        } else if ("ascensao".equals(mission)) {
            data = new necesse.level.maps.incursion.BiomeAscendedIncursionData(1F, biome, 1);
        } else {
            data = new necesse.level.maps.incursion.BiomeHuntIncursionData(1F, biome, 1);
        }
        setIncursionUniqueID(data, ("srstest-incursao-" + biomeID + "-" + mission).hashCode());
        resetVeinOrder();
        return data.getNewIncursionLevel(altar, new necesse.engine.util.LevelIdentifier(id), server, world, altarData);
    }

    /**
     * GenerationTools.nextToGetters, which the game shuffles in place for every ore vein it grows (Collections.shuffle
     * on an Arrays.asList of the static array), so a vein's shape depends on every vein generated before it in the
     * session. The test incursions set it to its declared order first ({@link #resetVeinOrder}) so that the same
     * incursion generates the same ore veins; the order the session had is put back afterwards.
     */
    private static Point[] veinOrder() {
        try {
            java.lang.reflect.Field f = necesse.level.maps.generationModules.GenerationTools.class.getDeclaredField("nextToGetters");
            f.setAccessible(true);
            return (Point[]) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("GenerationTools.nextToGetters", e);
        }
    }

    /** Puts {@link #veinOrder} in its declared order: (0,-1), (-1,0), (1,0), (0,1), i.e. by y then x. */
    private static void resetVeinOrder() {
        java.util.Arrays.sort(veinOrder(), (a, b) -> a.y != b.y ? Integer.compare(a.y, b.y) : Integer.compare(a.x, b.x));
    }

    private static void setIncursionUniqueID(necesse.level.maps.incursion.IncursionData data, int uniqueID) {
        try {
            java.lang.reflect.Field f = necesse.level.maps.incursion.IncursionData.class.getDeclaredField("uniqueID");
            f.setAccessible(true);
            f.setInt(data, uniqueID == 0 || uniqueID == -1 ? 1 : uniqueID);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("IncursionData.uniqueID", e);
        }
    }

    /**
     * The level a test Settlement Ruins copies (an altar's level): 210x210 in memory, held by nobody (no server, so it
     * reads and writes no files), filled with the tiles and single-tile base objects of a slime cave generated straight
     * from its biome (not through the hook, so it is not processed), repeated. Null when it can't be built.
     */
    private static Level ruinsSource(Server server, necesse.engine.world.WorldEntity world, int run) {
        Level source = null;
        Level cave = null;
        try {
            source = new Level(new necesse.engine.util.LevelIdentifier("srstest-incursao-ruinasorigem" + run), 210, 210, world);
            necesse.level.maps.incursion.BiomeMissionIncursionData data = new necesse.level.maps.incursion.BiomeHuntIncursionData(1F,
                    necesse.engine.registries.IncursionBiomeRegistry.SLIME_CAVE, 1);
            setIncursionUniqueID(data, "srstest-incursao-ruinasorigem".hashCode());
            resetVeinOrder();
            cave = necesse.engine.registries.IncursionBiomeRegistry.SLIME_CAVE.getNewIncursionLevel(null,
                    new necesse.engine.util.LevelIdentifier("srstest-incursao-ruinascaverna" + run), data, server, world, new necesse.level.maps.incursion.AltarData());
            for (int x = 0; x < source.tileWidth; x++) {
                for (int y = 0; y < source.tileHeight; y++) {
                    int cx = x % cave.tileWidth;
                    int cy = y % cave.tileHeight;
                    source.setTile(x, y, cave.getTileID(cx, cy));
                    GameObject o = cave.getObject(cx, cy);
                    if (o.getID() != 0 && !o.isMultiTile()) source.setObject(x, y, o.getID());
                }
            }
            return source;
        } catch (Throwable t) {
            SRS.warn("selftest: origem da ruinas de assentamento: " + t);
            if (source != null) source.dispose();
            return null;
        } finally {
            if (cave != null) cave.dispose();
        }
    }

    /**
     * wgi-match, wgi-invalid, wgi-ring, wgi-extraction, wgi-pylons, wgi-ores and wgi-arena on an incursion just
     * generated. stats: changed tiles, changed objects, mission objects kept, (signature), ore blocks kept, protected
     * blocks.
     */
    private static void checkIncursion(necesse.level.maps.IncursionLevel level, String name, String mission, necesse.level.maps.incursion.AltarData altarData,
                                       String mode, int[] stats, List<String> notes, Map<String, Integer> failures) {
        long key = WorldGenRandomizer.levelKey(level);
        int layers = necesse.engine.registries.ObjectLayerRegistry.getTotalLayers();
        int rockTile = necesse.engine.registries.TileRegistry.getTileID("rocktile");
        int pylonID = ObjectRegistry.getObjectID("ascendedpylon");
        Point px = level.getReturnPortalPosition();
        Point portal = new Point(Math.floorDiv(px.x, 32), Math.floorDiv(px.y, 32));
        Point bx = level.getBossSpawnPosition();
        Point boss = bx == null ? portal : new Point(Math.floorDiv(bx.x, 32), Math.floorDiv(bx.y, 32));
        boolean total = "total".equals(mode);
        int radius = altarData.hasPerk(necesse.engine.registries.IncursionPerksRegistry.BIGGER_ARENA)
                ? WorldGenRandomizer.INCURSION_ARENA_RADIUS_BIG : WorldGenRandomizer.INCURSION_ARENA_RADIUS;

        int mismatch = 0, invalid = 0, missionKept = 0, missionLost = 0, extractionBase = 0, pylonsBase = 0;
        int oresKept = 0, oresLost = 0, arenaBad = 0, arenaQuenched = 0, protectedBlocks = 0, protectedBad = 0;
        String firstMismatch = null, firstInvalid = null, firstLost = null, firstOre = null, firstArena = null, firstProtected = null;
        List<Point> entrances = new ArrayList<>();
        for (int x = 0; x < level.tileWidth; x++) {
            for (int y = 0; y < level.tileHeight; y++) {
                Point p = new Point(x, y);
                int[] orig = WorldGenRandomizer.lastOriginals.get(p);
                if (orig == null) {
                    mismatch++;
                    if (firstMismatch == null) firstMismatch = x + "," + y + " sem original gravado";
                    continue;
                }
                int curObj = level.getObjectID(x, y);
                GameObject cur = ObjectRegistry.getObject(curObj);
                if (level.getTileID(x, y) != orig[0]) stats[0]++;
                if (curObj != orig[1]) stats[1]++;
                if (WorldGenPools.isEntrance(cur)) entrances.add(p);
                boolean hadMission = false, hadOre = false;
                for (int layer = 0; layer < layers && layer + 1 < orig.length; layer++) {
                    GameObject o = ObjectRegistry.getObject(orig[1 + layer]);
                    if (o.isIncursionExtractionObject || o.getID() == pylonID) hadMission = true;
                    if (o.isOre) hadOre = true;
                }
                if (ObjectRegistry.getObject(orig[1]).isIncursionExtractionObject) extractionBase++;
                if (orig[1] == pylonID) pylonsBase++;
                boolean same = sameAsGenerated(level, x, y, orig, rockTile);
                // wgi-extraction / wgi-pylons: a block with an object a mission counts is as generated
                if (hadMission) {
                    if (same) {
                        missionKept++;
                    } else {
                        missionLost++;
                        if (firstLost == null) firstLost = ObjectRegistry.getObject(orig[1]).getStringID() + " em " + x + "," + y;
                    }
                }
                // wgi-ores: every ore block (resource shards, essences, perk veins...) is as generated
                if (hadOre) {
                    if (same) {
                        oresKept++;
                    } else {
                        oresLost++;
                        if (firstOre == null) firstOre = ObjectRegistry.getObject(orig[1]).getStringID() + " em " + x + "," + y;
                    }
                }
                // wgi-arena: tile-protected blocks (the Scrapyard's arena, the ruins' border) as generated in every
                // mode; outside the total chaos, the circles around the return portal and the boss spawn too
                if (level.regionManager.isTileProtected(x, y)) {
                    protectedBlocks++;
                    if (!same) {
                        protectedBad++;
                        if (firstProtected == null) firstProtected = x + "," + y;
                    }
                }
                int dx = x - portal.x, dy = y - portal.y, ex = x - boss.x, ey = y - boss.y;
                if (!total && (dx * dx + dy * dy <= radius * radius || ex * ex + ey * ey <= radius * radius)) {
                    if (!same) {
                        arenaBad++;
                        if (firstArena == null) firstArena = x + "," + y;
                    } else if (level.getTileID(x, y) != orig[0]) {
                        arenaQuenched++;
                    }
                }
                if (curObj != 0 && !WorldGenRandomizer.lastPreserved.contains(p) && !cur.isValid(level, 0, x, y)) {
                    invalid++;
                    if (firstInvalid == null) firstInvalid = cur.getStringID() + " em " + x + "," + y;
                }
                if (WorldGenRandomizer.lastKept.contains(p)) continue;
                String bad = decisionMismatch(level, key, p, orig, rockTile);
                if (bad != null) {
                    mismatch++;
                    if (firstMismatch == null) firstMismatch = bad;
                }
            }
        }
        stats[2] += missionKept;
        stats[4] += oresKept;
        stats[5] += protectedBlocks;
        if (mismatch > 0) fail(failures, "wgi-match", new IllegalStateException(name + ": " + mismatch + " blocos diferentes, ex. " + firstMismatch));
        if (invalid > 0) fail(failures, "wgi-invalid", new IllegalStateException(name + ": " + invalid + " objetos invalidos no seu bloco, ex. " + firstInvalid));
        if (missionLost > 0) {
            fail(failures, "wgi-extraction", new IllegalStateException(name + ": " + missionLost + " objetos de missao trocados, ex. " + firstLost));
        }
        if (oresLost > 0) fail(failures, "wgi-ores", new IllegalStateException(name + ": " + oresLost + " minerios trocados, ex. " + firstOre));
        if (protectedBad > 0) {
            fail(failures, "wgi-arena", new IllegalStateException(name + ": " + protectedBad + " blocos protegidos mudaram, ex. " + firstProtected));
        }
        if (arenaBad > 0) fail(failures, "wgi-arena", new IllegalStateException(name + ": " + arenaBad + " blocos da arena mudaram, ex. " + firstArena));

        // the mission's event counts what it needs: extraction objects (at least the base layer ones generated), or
        // exactly the pylons generated
        String count = "";
        necesse.entity.levelEvent.IncursionLevelEvent event = level.getIncursionLevelEvent();
        if ("extracao".equals(mission)) {
            if (!(event instanceof necesse.entity.levelEvent.ExtractionIncursionEvent)) {
                fail(failures, "wgi-extraction", new IllegalStateException(name + ": sem evento de extracao"));
            } else {
                int start = ((necesse.entity.levelEvent.ExtractionIncursionEvent) event).startObjects;
                if (start <= 0 || start < extractionBase) {
                    fail(failures, "wgi-extraction", new IllegalStateException(name + ": o evento conta " + start + " objetos, " + extractionBase + " gerados"));
                }
                count = ", extracao conta " + start;
            }
        } else if ("ascensao".equals(mission)) {
            if (!(event instanceof necesse.entity.levelEvent.AscendedIncursionEvent)) {
                fail(failures, "wgi-pylons", new IllegalStateException(name + ": sem evento de ascensao"));
            } else {
                int start = ((necesse.entity.levelEvent.AscendedIncursionEvent) event).startObjects;
                if (start <= 0 || start != pylonsBase) {
                    fail(failures, "wgi-pylons", new IllegalStateException(name + ": o evento conta " + start + " pilares, " + pylonsBase + " gerados"));
                }
                count = ", ascensao conta " + start + " pilares";
            }
        }

        // wgi-ring: the arrival (the return portal) is a free 3x3 without liquid in every mode; every mob and entrance
        // stands in a walkable 3x3 (preserved blocks skipped, as in the other stages)
        String arrival = unsafeAround(level, portal.x, portal.y, null, null, false);
        if (arrival != null) fail(failures, "wgi-ring", new IllegalStateException(name + ": chegada em " + portal.x + "," + portal.y + ": " + arrival));
        List<Mob> mobs = new ArrayList<>();
        synchronized (level.entityManager.lock) {
            for (Mob m : level.entityManager.mobs) if (!m.removed()) mobs.add(m);
        }
        int others = 0;
        for (Mob m : mobs) {
            if (!(m instanceof necesse.entity.mobs.hostile.bosses.ReturnPortalMob)) others++;
            String bad = unsafeAround(level, m.getTileX(), m.getTileY(), null, WorldGenRandomizer.lastPreserved, false);
            if (bad != null) fail(failures, "wgi-ring", new IllegalStateException(name + ": " + m.getStringID() + " em " + m.getTileX() + "," + m.getTileY() + ": " + bad));
        }
        for (Point e : entrances) {
            String bad = unsafeAround(level, e.x, e.y, null, WorldGenRandomizer.lastPreserved, false);
            if (bad != null) fail(failures, "wgi-ring", new IllegalStateException(name + ": " + level.getObject(e.x, e.y).getStringID() + " em " + e.x + "," + e.y + ": " + bad));
        }
        String arena = total ? "arena nao conferida" : "arena de raio " + radius + (boss.equals(portal) ? "" : " no portal e no chefe em " + boss.x + "," + boss.y)
                + (arenaQuenched > 0 ? " (" + arenaQuenched + " agua virou rocha)" : "");
        notes.add(name + " " + level.tileWidth + "x" + level.tileHeight + ": portal em " + portal.x + "," + portal.y + ", " + arena
                + ", " + protectedBlocks + " blocos protegidos, " + others + " mobs alem do portal, " + entrances.size() + " entradas, "
                + missionKept + " objetos de missao mantidos" + count + ", " + oresKept + " minerios mantidos, "
                + WorldGenRandomizer.lastInvalidated.size() + " objetos sorteados viraram ar");
    }

    /**
     * The block is as generated: every layer's object, and the tile, except water or spirit water that the game's tile
     * rule turned into rock next to lava (now or as generated, see {@link #decisionMismatch}). Original lava that became
     * rock, or anything else, is a change.
     */
    private static boolean sameAsGenerated(Level level, int x, int y, int[] orig, int rockTile) {
        int layers = necesse.engine.registries.ObjectLayerRegistry.getTotalLayers();
        for (int layer = 0; layer < layers && layer + 1 < orig.length; layer++) {
            if (level.getObjectID(layer, x, y) != orig[1 + layer]) return false;
        }
        int tile = level.getTileID(x, y);
        if (tile == orig[0]) return true;
        necesse.level.gameTile.GameTile was = necesse.engine.registries.TileRegistry.getTile(orig[0]);
        return tile == rockTile && (was instanceof necesse.level.gameTile.WaterTile || was instanceof necesse.level.gameTile.SpiritWaterTile)
                && (touchesLava(level, x, y) || touchedLava(x, y));
    }

    /** Clears what the last debug-recorded processing kept and turns the record on. */
    private static void startWorldGenRecord() {
        WorldGenRandomizer.lastOriginals.clear();
        WorldGenRandomizer.lastKept.clear();
        WorldGenRandomizer.lastPreserved.clear();
        WorldGenRandomizer.lastInvalidated.clear();
        WorldGenRandomizer.lastRepaired.clear();
        WorldGenRandomizer.debug = true;
    }

    /**
     * wgd-repair: on a processed Dungeon, cuts every walkable path from the exit to the arena entrance (a solid wall on
     * every walkable block at the same BFS step count from the exit, halfway to the entrance: every path crosses that
     * step) and calls the path repair with the level as it was before the cut; the path must connect again.
     */
    private static void testRepair(Level level, List<String> notes, Map<String, Integer> failures) {
        int w = level.tileWidth;
        int h = level.tileHeight;
        int exitID = ObjectRegistry.getObjectID("dungeonexit");
        int entranceID = ObjectRegistry.getObjectID("dungeonentrance");
        Point exit = null;
        Set<Point> targets = new HashSet<>();
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                int id = level.getObjectID(x, y);
                if (id == exitID && exit == null) exit = new Point(x, y);
                if (id == entranceID) targets.add(new Point(x, y));
            }
        }
        if (exit == null || targets.isEmpty()) {
            fail(failures, "wgd-repair", new IllegalStateException("sem dungeonexit ou dungeonentrance"));
            return;
        }
        java.util.function.BiPredicate<Integer, Integer> walk = (x, y) -> walkable(level.getObject(x, y));
        int[] dist = new int[w * h];
        if (!bfs(level, exit, targets, walk, null, dist)) {
            fail(failures, "wgd-repair", new IllegalStateException("sem caminho andando antes do corte"));
            return;
        }
        int reach = Integer.MAX_VALUE;
        for (Point t : targets) {
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = t.x + d[0];
                int y = t.y + d[1];
                if (x >= 0 && y >= 0 && x < w && y < h && dist[x * h + y] >= 0) reach = Math.min(reach, dist[x * h + y]);
            }
        }
        if (reach < 2) {
            notes.add("reparo pulado (entrada a " + reach + " passos da saida)");
            return;
        }
        int cut = reach / 2;
        GameObject wall = ObjectRegistry.getObject("dungeonwall");
        if (wall == null || wall.getID() == 0 || walkable(wall)) {
            fail(failures, "wgd-repair", new IllegalStateException("sem parede solida para o corte"));
            return;
        }
        WorldGenRandomizer.Snapshot before = WorldGenRandomizer.capture(level);
        int blocked = 0;
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                if (dist[x * h + y] != cut) continue;
                level.objectLayer.setObject(0, x, y, wall.getID());
                blocked++;
            }
        }
        if (freePath(level, exit, targets, walk)) {
            fail(failures, "wgd-repair", new IllegalStateException("o corte de " + blocked + " blocos nao bloqueou o caminho"));
            return;
        }
        int restored = WorldGenRandomizer.repairPaths(level, before);
        if (!freePath(level, exit, targets, walk)) {
            fail(failures, "wgd-repair", new IllegalStateException("caminho continua bloqueado depois do reparo (" + restored + " blocos restaurados)"));
        }
        notes.add("reparo: corte de " + blocked + " blocos a " + cut + " passos da saida, " + restored + " restaurados");
    }

    private static int paintingLayer(Level level, Point p, Set<Integer> epic) {
        int layers = necesse.engine.registries.ObjectLayerRegistry.getTotalLayers();
        for (int layer = 0; layer < layers; layer++) if (epic.contains(level.getObjectID(layer, p.x, p.y))) return layer;
        return -1;
    }

    /**
     * BFS over 4-neighbour blocks that pass, from the exit; true when a reached block touches a target (the arena
     * entrance itself is an object).
     */
    private static boolean freePath(Level level, Point exit, Set<Point> targets, java.util.function.BiPredicate<Integer, Integer> passes) {
        return bfs(level, exit, targets, passes, null, null);
    }

    /** The original walkable objects (not air) touching the original air reached from the exit: what the air-only path stops at. */
    private static Set<String> walkableBorder(Level level, Point exit) {
        Set<String> out = new TreeSet<>();
        bfs(level, exit, java.util.Collections.<Point>emptySet(), (x, y) -> originalObject(x, y).getID() == 0, (x, y) -> {
            GameObject o = originalObject(x, y);
            if (walkable(o)) out.add(o.getStringID());
        }, null);
        return out;
    }

    /**
     * The BFS both share: 4 neighbours in a fixed order from {@code start}; true as soon as a block next to a reached
     * one is a target. {@code stopped} (may be null) gets every block reached that doesn't pass; {@code distance} (may
     * be null, {@code x * height + y}) gets the step count of every block that passes, -1 elsewhere.
     */
    private static boolean bfs(Level level, Point start, Set<Point> targets, java.util.function.BiPredicate<Integer, Integer> passes,
                               java.util.function.BiConsumer<Integer, Integer> stopped, int[] distance) {
        int w = level.tileWidth;
        int h = level.tileHeight;
        boolean[] seen = new boolean[w * h];
        int[] dist = distance != null ? distance : new int[w * h];
        java.util.Arrays.fill(dist, -1);
        java.util.ArrayDeque<Point> queue = new java.util.ArrayDeque<>();
        queue.add(start);
        seen[start.x * h + start.y] = true;
        dist[start.x * h + start.y] = 0;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        boolean reached = false;
        while (!queue.isEmpty()) {
            Point p = queue.poll();
            for (int[] d : dirs) {
                int x = p.x + d[0];
                int y = p.y + d[1];
                if (x < 0 || y < 0 || x >= w || y >= h || seen[x * h + y]) continue;
                if (targets.contains(new Point(x, y))) {
                    reached = true;
                    if (distance == null) return true;
                    continue;
                }
                seen[x * h + y] = true;
                if (passes.test(x, y)) {
                    dist[x * h + y] = dist[p.x * h + p.y] + 1;
                    queue.add(new Point(x, y));
                } else if (stopped != null) {
                    stopped.accept(x, y);
                }
            }
        }
        return reached;
    }

    /** The shared definition: no object, an object without collision (pressure plate, glyph trap...) or a door. */
    private static boolean walkable(GameObject o) {
        return WorldGenRandomizer.walkable(o);
    }

    /** The base layer object a block had before the last debug-recorded processing. */
    private static GameObject originalObject(int x, int y) {
        int[] orig = WorldGenRandomizer.lastOriginals.get(new Point(x, y));
        return ObjectRegistry.getObject(orig == null ? 0 : orig[1]);
    }

    private static String yes(boolean b) {
        return b ? "sim" : "nao";
    }

    /** Null when the block and its 8 neighbors are walkable: no object on any layer (grass allowed if asked) and no liquid. */
    private static String unsafeAround(Level level, int cx, int cy, necesse.level.maps.regionSystem.Region region, Set<Point> preserved, boolean allowGrass) {
        int layers = necesse.engine.registries.ObjectLayerRegistry.getTotalLayers();
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int y = cy - 1; y <= cy + 1; y++) {
                if (region != null && (x < region.tileXOffset || y < region.tileYOffset
                        || x >= region.tileXOffset + region.tileWidth || y >= region.tileYOffset + region.tileHeight)) continue;
                if (preserved != null && preserved.contains(new Point(x, y))) continue;
                if (level.isLiquidTile(x, y)) return "liquido em " + x + "," + y;
                for (int layer = 0; layer < layers; layer++) {
                    GameObject o = level.getObject(layer, x, y);
                    if (o.getID() != 0 && !(allowGrass && o.isGrass) && !(x == cx && y == cy && WorldGenPools.isProtectedObject(o))) {
                        return o.getStringID() + " em " + x + "," + y;
                    }
                }
            }
        }
        return null;
    }

    private static void addRing(Set<Point> rings, int cx, int cy) {
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int y = cy - 1; y <= cy + 1; y++) rings.add(new Point(x, y));
        }
    }

    private static boolean touchesLava(Level level, int x, int y) {
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                if ((i != 0 || j != 0) && level.getTile(x + i, y + j) instanceof necesse.level.gameTile.LavaTile) return true;
            }
        }
        return false;
    }

    /** A neighbour of the block was lava before the last debug-recorded processing. */
    private static boolean touchedLava(int x, int y) {
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                int[] orig = WorldGenRandomizer.lastOriginals.get(new Point(x + i, y + j));
                if ((i != 0 || j != 0) && orig != null && necesse.engine.registries.TileRegistry.getTile(orig[0]) instanceof necesse.level.gameTile.LavaTile) return true;
            }
        }
        return false;
    }

    private static int[] regionSnapshot(Level level, int x0, int y0, int x1, int y1, int layers) {
        int[] out = new int[(x1 - x0) * (y1 - y0) * (1 + layers * 2)];
        int i = 0;
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                out[i++] = level.getTileID(x, y);
                for (int layer = 0; layer < layers; layer++) {
                    out[i++] = level.getObjectID(layer, x, y);
                    out[i++] = level.getObjectRotation(layer, x, y);
                }
            }
        }
        return out;
    }

    /** The block's object entity holds items (a chest the generation filled), as the world generation reads it. */
    private static boolean holdsItems(Level level, int x, int y) {
        necesse.entity.objectEntity.ObjectEntity oe = level.entityManager.getObjectEntity(x, y);
        if (oe == null || !oe.implementsOEInventory()) return false;
        necesse.inventory.Inventory inventory = ((necesse.entity.objectEntity.interfaces.OEInventory) oe).getInventory();
        return inventory != null && hasItems(inventory);
    }

    private static boolean hasItems(necesse.inventory.Inventory inventory) {
        for (int i = 0; i < inventory.getSize(); i++) {
            if (!inventory.isSlotClear(i)) return true;
        }
        return false;
    }

    private static Set<Integer> mobIDs(Level level) {
        Set<Integer> ids = new HashSet<>();
        level.entityManager.mobs.stream().forEach(m -> ids.add(m.getUniqueID()));
        return ids;
    }

    private static long countPickups(Level level, String itemID) {
        return level.entityManager.pickups.stream().filter(p -> !p.removed() && p instanceof ItemPickupEntity
                && ((ItemPickupEntity) p).item != null && itemID.equals(((ItemPickupEntity) p).item.item.getStringID())).count();
    }

    private static int count(Level level, String stringID) {
        return (int) level.entityManager.mobs.stream().filter(m -> !m.removed() && m.getStringID().equals(stringID)).count();
    }

    /** Removes the mobs added since the snapshot (fighters a boss spawned too) and every item on the ground. */
    private static void removeNew(Level level, Set<Integer> before) {
        List<Mob> added = new ArrayList<>();
        level.entityManager.mobs.stream().filter(m -> !before.contains(m.getUniqueID())).forEach(added::add);
        for (Mob m : added) m.remove();
        level.entityManager.pickups.stream().forEach(p -> p.remove());
    }

    /**
     * Breaking a swapped object: when a player placed it, it must give itself back; when it grew naturally, the swap
     * applies. Uses an empty-looking tile next to the spawn and restores its player-placed flag afterwards.
     */
    private static void testPlayerPlaced(Level level, Point tile, Map<String, Integer> failures, Consumer<String> log) {
        String from = null;
        for (Map.Entry<String, String> e : new TreeMap<>(DropRandomizer.getMapping()).entrySet()) {
            String id = DropRandomizer.idOf(e.getKey());
            if (e.getKey().startsWith(DropRandomizer.OBJECT) && !e.getKey().equals(e.getValue()) && ItemRegistry.itemExists(id) && id.contains("wall")) {
                from = id;
                break;
            }
        }
        if (from == null) return;
        GameObject object = ObjectRegistry.getObject(from);
        boolean before = level.objectLayer.isPlayerPlaced(0, tile.x, tile.y);
        try {
            String[] results = new String[2];
            for (int placed = 0; placed < 2; placed++) {
                level.objectLayer.setIsPlayerPlaced(0, tile.x, tile.y, placed == 1);
                ArrayList<InventoryItem> drops = new ArrayList<>();
                drops.add(new InventoryItem(from, 1));
                ObjectLootTableDropsEvent event = new ObjectLootTableDropsEvent(object, level, 0, tile.x, tile.y,
                        new Point(tile.x * 32 + 16, tile.y * 32 + 16), drops, new ArrayList<>());
                DropRandomizer.onObjectDrops(event);
                results[placed] = event.objectDrops == null || event.objectDrops.isEmpty() ? "nada" : event.objectDrops.get(0).item.getStringID();
            }
            if (!results[1].equals(from)) failures.merge(from + " colocado pelo jogador deu " + results[1] + " (esperado o proprio item)", 1, Integer::sum);
            if (results[0].equals(from)) failures.merge(from + " natural nao trocou o drop", 1, Integer::sum);
            log.accept("Quebrar " + from + ": natural -> " + results[0] + ", colocado pelo jogador -> " + results[1]);
        } catch (Throwable t) {
            fail(failures, "teste de objeto colocado", t);
        } finally {
            level.objectLayer.setIsPlayerPlaced(0, tile.x, tile.y, before);
        }
    }

    /**
     * Breaking a grown beet a player planted: its drops (seeds + beets) aren't its own item, so the swap must apply
     * and give only what the other object can drop.
     */
    private static void testGrownCrop(Level level, Point tile, Map<String, Integer> failures, Consumer<String> log) {
        String from = DropRandomizer.OBJECT + "beetseed4";
        String to = DropRandomizer.getMapping().get(from);
        if (to == null || to.equals(from)) return;
        GameObject crop = ObjectRegistry.getObject(DropRandomizer.idOf(from));
        boolean before = level.objectLayer.isPlayerPlaced(0, tile.x, tile.y);
        try {
            level.objectLayer.setIsPlayerPlaced(0, tile.x, tile.y, true);
            ObjectLootTableDropsEvent event = new ObjectLootTableDropsEvent(crop, level, 0, tile.x, tile.y, new Point(tile.x * 32 + 16, tile.y * 32 + 16),
                    crop.getObjectDroppedItems(level, 0, tile.x, tile.y, "onDestroyed"), new ArrayList<>());
            DropRandomizer.onObjectDrops(event);
            List<String> got = new ArrayList<>();
            for (InventoryItem item : event.objectDrops) got.add(item.item.getStringID() + " x" + item.getAmount());
            if (to.startsWith(DropRandomizer.OBJECT)) {
                LootList possible = new LootList();
                ObjectRegistry.getObject(DropRandomizer.idOf(to)).getLootTable(level, 0, tile.x, tile.y).addPossibleLoot(possible);
                Set<Item> allowed = new HashSet<>();
                for (Item item : possible.getItems()) allowed.add(item);
                for (InventoryItem item : event.objectDrops) {
                    if (!allowed.contains(item.item)) failures.merge("beterraba madura plantada deu " + item.item.getStringID() + " (troca com " + to + ")", 1, Integer::sum);
                }
                if (event.objectDrops.isEmpty()) failures.merge("beterraba madura plantada nao dropou nada (troca com " + to + ")", 1, Integer::sum);
            }
            log.accept("Quebrar beterraba madura plantada pelo jogador (dropa como " + to + "): " + got);
        } catch (Throwable t) {
            fail(failures, "teste de plantacao madura", t);
        } finally {
            level.objectLayer.setIsPlayerPlaced(0, tile.x, tile.y, before);
        }
    }

    /**
     * A settler without the sapling replants a chopped tree whose drops are swapped (the replanting job the chopping adds
     * is valid), but still needs one for the forestry zone's auto planting and for a tree that drops its own sapling.
     */
    private static void testReplant(Level level, Point tile, Map<String, Integer> failures, Consumer<String> log) {
        Map<String, String> swappedSaplings = new TreeMap<>();
        List<String> keptSaplings = new ArrayList<>();
        for (GameObject object : ObjectRegistry.getObjects()) {
            if (!(object instanceof ForestryJobObject)) continue;
            String sapling = ((ForestryJobObject) object).getSaplingStringID();
            if (sapling == null || ObjectRegistry.getObjectID(sapling) < 0) continue;
            String key = DropRandomizer.OBJECT + object.getStringID();
            String to = DropRandomizer.getMapping().get(key);
            if (to != null && !to.equals(key)) swappedSaplings.putIfAbsent(sapling, object.getStringID());
            else keptSaplings.add(sapling);
        }
        keptSaplings.removeAll(swappedSaplings.keySet());
        if (swappedSaplings.isEmpty()) {
            log.accept("Replantio: nenhuma arvore com drops trocados, aldeoes usam a muda como no jogo original");
            return;
        }
        HumanMob settler = null;
        for (String id : MobPools.get(Pool.TOWN)) {
            Mob mob = MobRegistry.getMob(MobRegistry.getMobID(id), level);
            if (mob instanceof HumanMob) {
                settler = (HumanMob) mob;
                break;
            }
        }
        if (settler == null) {
            failures.merge("replantio: nenhum aldeao para testar", 1, Integer::sum);
            return;
        }
        try {
            JobTypeHandler.TypePriority priority = settler.getJobTypeHandler().getPriority(LevelJobRegistry.getJobTypeID(PlantSaplingLevelJob.class));
            List<String> notReplanted = new ArrayList<>();
            for (String sapling : swappedSaplings.keySet()) {
                int id = ObjectRegistry.getObjectID(sapling);
                if (!new PlantSaplingLevelJob(tile.x, tile.y, id, true).getActiveJob(settler, priority, true).isValid(true)) notReplanted.add(sapling);
            }
            String first = swappedSaplings.keySet().iterator().next();
            boolean autoPlant = new PlantSaplingLevelJob(tile.x, tile.y, ObjectRegistry.getObjectID(first), false).getActiveJob(settler, priority, true).isValid(true);
            String kept = keptSaplings.isEmpty() ? null : keptSaplings.get(0);
            boolean keptFree = kept != null && new PlantSaplingLevelJob(tile.x, tile.y, ObjectRegistry.getObjectID(kept), true).getActiveJob(settler, priority, true).isValid(true);
            log.accept("Replantio sem muda: " + (swappedSaplings.size() - notReplanted.size()) + " de " + swappedSaplings.size()
                    + " mudas de arvores com drops trocados; plantio automatico de " + first + " " + (autoPlant ? "NAO pede a muda" : "ainda pede a muda")
                    + (kept == null ? "" : "; " + kept + " (drops originais) " + (keptFree ? "NAO pede a muda" : "ainda pede a muda")));
            if (!notReplanted.isEmpty()) failures.merge("aldeao sem muda nao replanta arvores com drops trocados: " + notReplanted, 1, Integer::sum);
            if (autoPlant) failures.merge("plantio automatico de " + first + " sem precisar da muda", 1, Integer::sum);
            if (keptFree) failures.merge("replantio de " + kept + " (drops originais) sem precisar da muda", 1, Integer::sum);
        } catch (Throwable t) {
            fail(failures, "replantio de mudas", t);
        }
    }

    /** Wearing a full set adds the set's own bonus and the extra one; taking the helmet off removes both. */
    private static void testDoubleSetBonus(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        SetHelmetArmorItem helmet = null;
        for (Item item : ItemRegistry.getItems()) {
            if (!(item instanceof SetHelmetArmorItem) || EquipmentRandomizer.getExtraSetBonus(item.getStringID()) == null) continue;
            SetHelmetArmorItem candidate = (SetHelmetArmorItem) item;
            if (candidate.setChestStringID != null && candidate.setBootsStringID != null
                    && ItemRegistry.itemExists(candidate.setChestStringID) && ItemRegistry.itemExists(candidate.setBootsStringID)) {
                helmet = candidate;
                break;
            }
        }
        if (helmet == null) {
            failures.merge("bonus duplo ligado, mas nenhum capacete ganhou bonus extra", 1, Integer::sum);
            return;
        }
        String extra = EquipmentRandomizer.getExtraSetBonus(helmet.getStringID());
        Mob human = MobRegistry.getMob(MobRegistry.getMobID("human"), level);
        try {
            level.entityManager.addMob(human, x, y);
            final InventoryItem[] armor = {new InventoryItem(helmet), new InventoryItem(helmet.setChestStringID), new InventoryItem(helmet.setBootsStringID)};
            EquipmentBuffManager manager = new EquipmentBuffManager(human) {
                @Override
                public InventoryItem getArmorItem(int slot) {
                    return armor[slot];
                }

                @Override
                public InventoryItem getCosmeticItem(int slot) {
                    return null;
                }

                @Override
                public ArrayList<InventoryItem> getTrinketItems() {
                    return new ArrayList<>();
                }
            };
            manager.updateArmorBuffs();
            boolean own = human.buffManager.hasBuff(helmet.buffType);
            boolean extraOn = human.buffManager.hasBuff(extra);
            armor[0] = null;
            manager.updateArmorBuffs();
            boolean extraAfter = human.buffManager.hasBuff(extra);
            log.accept("Bonus duplo: " + helmet.getStringID() + " com o conjunto -> " + helmet.buffType + " " + (own ? "ativo" : "INATIVO")
                    + " + " + extra + " " + (extraOn ? "ativo" : "INATIVO") + "; sem o capacete o extra " + (extraAfter ? "CONTINUA" : "sai"));
            if (!own || !extraOn || extraAfter) failures.merge("bonus duplo de " + helmet.getStringID() + " nao funcionou", 1, Integer::sum);
        } catch (Throwable t) {
            fail(failures, "bonus duplo", t);
        } finally {
            human.remove();
        }
    }

    private static void testShops(Level level, float x, float y, Map<String, Integer> failures, Consumer<String> log) {
        List<String> lines = new ArrayList<>();
        // Every shop NPC must still be constructible with its swapped shop (a duplicate shop item throws in the constructor)
        int shopNPCs = 0;
        for (ClassIDDataContainer<Mob> container : MobRegistry.getMobs()) {
            try {
                if (container.newInstance() instanceof HumanShop) shopNPCs++;
            } catch (Throwable t) {
                Throwable cause = t.getCause() != null ? t.getCause() : t;
                fail(failures, "criar " + container.getIDData().getStringID(), cause);
            }
        }
        lines.add(shopNPCs + " NPCs de loja criados");
        String npc = "blacksmithhuman";
        String to = ShopRandomizer.getNpcShop(npc);
        if (to != null && !to.equals(npc)) {
            Mob mob = MobRegistry.getMob(MobRegistry.getMobID(npc), level);
            try {
                level.entityManager.addMob(mob, x, y);
                // HumanShop.init adds the potion seller personality's slots to whatever shop the NPC has: they're its own
                Set<String> got = new TreeSet<>();
                int potionSlots = 0;
                for (SellingShopItem item : ((HumanShop) mob).shop.sellingShop.getItems()) {
                    if (item.getStringID().startsWith(PotionSellerSettlerPersonality.SHOP_ITEMS_PREFIX)) potionSlots++;
                    else got.add(item.getStringID());
                }
                Set<String> expected = new TreeSet<>();
                for (SellingShopItem item : ((HumanShop) MobRegistry.getMob(MobRegistry.getMobID(to))).shop.sellingShop.getItems()) expected.add(item.getStringID());
                lines.add(npc + " vende como " + to + " " + got + " (+" + potionSlots + " vagas de pocao da personalidade)");
                if (!got.equals(expected)) failures.merge(npc + " devia vender como " + to + " " + expected + ", vende " + got, 1, Integer::sum);
            } catch (Throwable t) {
                fail(failures, "loja de " + npc, t);
            } finally {
                mob.remove();
            }
        }
        if (SRS.settings().shopPrices) {
            Mob template = MobRegistry.getMob(MobRegistry.getMobID(npc));
            for (BuyingShopItem item : ((HumanShop) template).shop.buyingShop.getItems()) {
                int price = ShopRandomizer.modifyBuyingPrice(item, 100);
                float a = SRS.settings().shopPricesMin, b = SRS.settings().shopPricesMax;
                if (price < Math.floor(100 * Math.min(a, b)) - 1 || price > Math.ceil(100 * Math.max(a, b)) + 1) {
                    failures.merge("preco de " + item.getStringID() + " fora da faixa: " + price, 1, Integer::sum);
                }
                if (lines.size() < 3) lines.add(item.getStringID() + " compra por 100 -> " + price);
            }
        }
        if (!lines.isEmpty()) log.accept("Lojas: " + String.join("; ", lines));
    }

    private static String names(String[][] entries) {
        StringBuilder sb = new StringBuilder();
        for (String[] e : entries) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e[1]);
        }
        return sb.toString();
    }

    private static void testBiomeSwap(Map<String, Integer> failures, Consumer<String> log) {
        for (long seed = 0; seed < 50; seed++) {
            Map<String, String> t = srs.random.BiomeSwap.terrainMap(seed);
            if (!t.keySet().equals(new HashSet<>(srs.random.BiomeSwap.SURFACE)) || !new HashSet<>(t.values()).equals(new HashSet<>(srs.random.BiomeSwap.SURFACE))) {
                fail(failures, "wgb-derangement", new IllegalStateException("nao e bijecao, seed " + seed + ": " + t));
            }
            for (Map.Entry<String, String> e : t.entrySet()) {
                if (e.getKey().equals(e.getValue())) fail(failures, "wgb-derangement", new IllegalStateException("ponto fixo, seed " + seed + ": " + t));
            }
            Map<String, String> id = srs.random.BiomeSwap.identityMap(seed, WorldGenPools.ALL_BIOMES);
            if (!id.keySet().equals(new HashSet<>(srs.random.BiomeSwap.SURFACE))) {
                fail(failures, "wgb-identity", new IllegalStateException("origens erradas, seed " + seed + ": " + id));
            }
            for (Map.Entry<String, String> e : id.entrySet()) {
                if (!srs.random.BiomeSwap.ALL_CANDIDATES.contains(e.getValue()) || srs.random.BiomeSwap.EXCLUDED_IDENTITIES.contains(e.getValue())) {
                    fail(failures, "wgb-identity", new IllegalStateException("identidade invalida, seed " + seed + ": " + e));
                }
            }
            if (!id.containsValue("desert")) {
                fail(failures, "wgb-identity", new IllegalStateException("sem desert, seed " + seed + ": " + id));
            }
            Map<String, String> free = srs.random.BiomeSwap.freeIdentityMap(seed);
            if (free.containsValue("desert") && !free.equals(id)) {
                fail(failures, "wgb-identity", new IllegalStateException("sorteio com desert mudou, seed " + seed + ": " + free + " -> " + id));
            }
            if (!srs.random.BiomeSwap.identityMap(seed, WorldGenPools.BIOMES).equals(t)) {
                fail(failures, "wgb-identity", new IllegalStateException("biomes != terreno, seed " + seed));
            }
            if (!t.equals(srs.random.BiomeSwap.terrainMap(seed)) || !id.equals(srs.random.BiomeSwap.identityMap(seed, WorldGenPools.ALL_BIOMES))) {
                fail(failures, "wgb-deterministic", new IllegalStateException("seed " + seed));
            }
        }
        long cur = SRS.seed();
        log.accept("Biomas: terreno " + srs.random.BiomeSwap.terrainMap(cur) + ", identidade " + srs.random.BiomeSwap.identityMap(cur, WorldGenPools.ALL_BIOMES));
    }

    /**
     * 19, biome modes: new surface regions far from the spawn, the cave regions below two of them and the deep cave region
     * below one must be generated as the swapped terrain and record it in every block (mobs, music and fishing read it);
     * the spawn stays a surface biome; a generation that throws leaves no swap on; in allbiomes the identity reaches only
     * the cave chest rooms and ruins (presetBiome), the rain rows and the wind, never other presets (shore tiles); every
     * identity's weather and cave rooms work.
     */
    private static void testBiomeGeneration(Server server, Level level, Point spawn, Map<String, Integer> failures, Consumer<String> log) throws Exception {
        String mode = SRS.settings().worldGenMode;
        long seed = SRS.seed();
        Map<String, String> terrainMap = srs.random.BiomeSwap.terrainMap(seed);
        Map<String, String> identityMap = srs.random.BiomeSwap.identityMap(seed, mode);

        // wgb-arrays: the numeric lookups match the pure string decisions
        for (String o : srs.random.BiomeSwap.SURFACE) {
            int oid = biomeID(o);
            int t = srs.random.BiomeSwap.terrain(oid);
            int et = biomeID(terrainMap.get(o));
            int ei = biomeID(identityMap.get(o));
            int i = srs.random.BiomeSwap.identityForTerrain(t);
            if (oid < 0 || t < 0 || et < 0 || ei < 0 || t != et || i != ei) {
                fail(failures, "wgb-arrays", new IllegalStateException(o + ": terreno " + t + " (esperado " + et + "), identidade " + i + " (esperado " + ei + ")"));
            }
        }

        Level cave = server.world.getLevel(necesse.engine.util.LevelIdentifier.CAVE_IDENTIFIER);
        Level deep = server.world.getLevel(necesse.engine.util.LevelIdentifier.DEEP_CAVE_IDENTIFIER);
        int[][] offsets = {{-3000, 0}, {-4500, 1500}, {-6000, -1500}, {-1500, -4500}, {-1500, 4500}, {-7500, 0}};
        List<necesse.level.maps.regionSystem.Region> surfaceRegions = new ArrayList<>();
        List<necesse.level.maps.regionSystem.Region> caveRegions = new ArrayList<>();
        List<necesse.level.maps.regionSystem.Region> deepRegions = new ArrayList<>();
        // wgb-presets (generation): every call presetBiome answers while the test regions generate (the cave chest rooms
        // and ruins placed there) gives the identity in a cave in allbiomes, while Level.getBiome there gives the terrain
        final boolean identityOn = srs.random.BiomeSwap.identityOn;
        final List<String> presetProblems = java.util.Collections.synchronizedList(new ArrayList<String>());
        final int[] presetCalls = new int[2];
        // wgb-shore (generation): at the first room placed by a real preset run, a preset laying shore tiles reads the
        // terrain (every cave preset of the region runs in the same runPresetGenerationInRegion call)
        final List<String> genShoreProblems = java.util.Collections.synchronizedList(new ArrayList<String>());
        final boolean[] genShoreDone = new boolean[1];
        srs.random.BiomeSwap.presetBiomeProbe = (l, x, y, given) -> {
            checkPresetBiome(l, x, y, given, identityOn, presetProblems, presetCalls);
            if (!genShoreDone[0] && (l.getClass() == necesse.level.maps.CaveLevel.class || l.getClass() == necesse.level.maps.DeepCaveLevel.class)) {
                genShoreDone[0] = true;
                String p = shoreCheck(l, new Point(x, y), log);
                if (p != null) genShoreProblems.add("na geracao: " + p);
            }
        };
        try {
            for (int k = 0; k < offsets.length; k++) {
                necesse.level.maps.regionSystem.Region r = generateTestRegion(level, spawn.x + offsets[k][0], spawn.y + offsets[k][1], log);
                if (r != null) surfaceRegions.add(r);
                if (k < 2 && cave != null) {
                    r = generateTestRegion(cave, spawn.x + offsets[k][0], spawn.y + offsets[k][1], log);
                    if (r != null) caveRegions.add(r);
                }
                if (k < 1 && deep != null) {
                    r = generateTestRegion(deep, spawn.x + offsets[k][0], spawn.y + offsets[k][1], log);
                    if (r != null) deepRegions.add(r);
                }
            }
        } finally {
            srs.random.BiomeSwap.presetBiomeProbe = null;
        }
        log.accept("Biomas: " + presetCalls[0] + " salas de bau/ruinas na geracao das regioes de teste, " + presetCalls[1] + " com identidade");
        for (String p : genShoreProblems) fail(failures, "wgb-shore", new IllegalStateException(p));

        // wgb-presets (direct): every place function of ChestRoomWorldPreset and CaveRuinsWorldPreset, run on a test cave
        // region, goes through presetBiome once (only when the rewrite is installed, in allbiomes); inside it a preset
        // laying shore tiles reads the terrain (wgb-shore)
        if (identityOn && srs.patches.PresetPlaceBiomePatch.transformed() == 0) {
            fail(failures, "wgb-presets", new IllegalStateException("nenhuma funcao de sala de bau/ruina reescrita"));
        }
        final Point caveCentre = cave == null ? null : differingTile(cave, caveRegions, null);
        if (cave != null && !caveRegions.isEmpty()) {
            final Level cl = cave;
            necesse.level.maps.regionSystem.Region r0 = caveRegions.get(0);
            Point roomTile = new Point(r0.tileXOffset + 2, r0.tileYOffset + 2);
            final boolean[] shoreDone = new boolean[1];
            final List<String> shoreProblems = new ArrayList<>();
            List<String> placed = new ArrayList<>();
            for (String outerName : new String[]{"necesse.engine.world.worldPresets.ChestRoomWorldPreset", "necesse.engine.world.worldPresets.CaveRuinsWorldPreset"}) {
                Object outer = Class.forName(outerName).newInstance();
                for (int i = 1; i <= 16; i++) {
                    Class<?> c;
                    try {
                        c = Class.forName(outerName + "$" + i);
                    } catch (ClassNotFoundException end) {
                        break;
                    }
                    if (!necesse.engine.world.worldPresets.LevelPresetsRegion.WorldPresetPlaceFunction.class.isAssignableFrom(c)) continue;
                    java.lang.reflect.Constructor<?> k = c.getDeclaredConstructors()[0];
                    k.setAccessible(true);
                    Object[] args = new Object[k.getParameterCount()];
                    for (int a = 0; a < args.length; a++) {
                        Class<?> t = k.getParameterTypes()[a];
                        args[a] = t == int.class ? (Object) 0 : t == Point.class ? roomTile : outer;
                    }
                    necesse.engine.world.worldPresets.LevelPresetsRegion.WorldPresetPlaceFunction f =
                            (necesse.engine.world.worldPresets.LevelPresetsRegion.WorldPresetPlaceFunction) k.newInstance(args);
                    final int[] calls = new int[2];
                    srs.random.BiomeSwap.presetBiomeProbe = (l, x, y, given) -> {
                        checkPresetBiome(l, x, y, given, identityOn, presetProblems, calls);
                        if (!shoreDone[0] && caveCentre != null) {
                            // inside a chest room's place: other presets still read the terrain
                            shoreDone[0] = true;
                            String p = shoreCheck(cl, caveCentre, log);
                            if (p != null) shoreProblems.add("dentro de uma sala de bau: " + p);
                        }
                    };
                    try {
                        f.place(new GameRandom(19L + i), cave, null);
                    } finally {
                        srs.random.BiomeSwap.presetBiomeProbe = null;
                    }
                    if (identityOn && calls[0] != 1) {
                        presetProblems.add(c.getName() + ".place passou " + calls[0] + " vezes por presetBiome (esperado 1)");
                    }
                    placed.add(c.getName().substring(c.getName().lastIndexOf('.') + 1) + "=" + calls[0]);
                }
            }
            if (placed.size() != 4) presetProblems.add("funcoes de sala de bau/ruina encontradas: " + placed);
            if (identityOn && !shoreDone[0]) presetProblems.add("nenhuma sala de bau passou pela sonda");
            log.accept("Biomas: salas de bau/ruinas aplicadas em " + roomTile.x + "," + roomTile.y + " (" + cave.getIdentifier() + "): " + placed);
            for (String p : shoreProblems) fail(failures, "wgb-shore", new IllegalStateException(p));
            // wgb-shore outside any room: the same
            if (caveCentre != null) {
                String p = shoreCheck(cave, caveCentre, log);
                if (p != null) fail(failures, "wgb-shore", new IllegalStateException(p));
            }
        }
        for (String p : presetProblems) fail(failures, "wgb-presets", new IllegalStateException(p));
        if (srs.random.BiomeSwap.generating() != 0) {
            fail(failures, "wgb-leak", new IllegalStateException("marcador ligado depois da geracao: " + srs.random.BiomeSwap.generating()));
        }
        necesse.engine.world.biomeGenerator.BiomeGeneratorStack stack = generatorStack(level);
        necesse.engine.world.biomeGenerator.BiomeGeneratorStack caveStack = cave == null ? null : generatorStack(cave);
        necesse.engine.world.biomeGenerator.BiomeGeneratorStack deepStack = deep == null ? null : generatorStack(deep);

        // wgb-regions: every block's biome is the terrain of the biome the game would have generated there (both modes)
        TreeMap<String, Integer> perOrigin = new TreeMap<>();
        int mismatch = 0;
        String firstMismatch = null;
        String[] passNames = {"superficie", "caverna", "caverna profunda"};
        for (int pass = 0; pass < 3; pass++) {
            List<necesse.level.maps.regionSystem.Region> regions = pass == 0 ? surfaceRegions : pass == 1 ? caveRegions : deepRegions;
            necesse.engine.world.biomeGenerator.BiomeGeneratorStack s = pass == 0 ? stack : pass == 1 ? caveStack : deepStack;
            if (regions.isEmpty()) continue;
            if (s == null) {
                fail(failures, "wgb-regions", new IllegalStateException("sem generatorStack na " + passNames[pass]));
                continue;
            }
            for (necesse.level.maps.regionSystem.Region r : regions) {
                for (int x = 0; x < r.tileWidth; x++) {
                    for (int y = 0; y < r.tileHeight; y++) {
                        int origin = s.getExpensiveBiomeID(r.tileXOffset + x, r.tileYOffset + y);
                        String originName = necesse.engine.registries.BiomeRegistry.getBiome(origin).getStringID();
                        String expectedName = terrainMap.containsKey(originName) ? terrainMap.get(originName) : originName;
                        int actual = r.biomeLayer.getBiomeIDByRegion(x, y);
                        perOrigin.merge((pass == 0 ? "" : pass == 1 ? "caverna:" : "profunda:") + originName + "->" + expectedName, 1, Integer::sum);
                        if (actual != biomeID(expectedName)) {
                            mismatch++;
                            if (firstMismatch == null) {
                                firstMismatch = passNames[pass] + " " + (r.tileXOffset + x) + "," + (r.tileYOffset + y) + ": origem "
                                        + originName + ", esperado " + expectedName + ", gravado " + necesse.engine.registries.BiomeRegistry.getBiome(actual).getStringID();
                            }
                        }
                    }
                }
            }
        }
        if (mismatch > 0) fail(failures, "wgb-regions", new IllegalStateException(mismatch + " blocos, primeiro " + firstMismatch));
        log.accept("Biomas (" + mode + "): " + surfaceRegions.size() + " regioes de superficie, " + caveRegions.size()
                + " de caverna e " + deepRegions.size() + " de caverna profunda novas; blocos por origem->identidade " + perOrigin);

        // wgb-terrain: the land blocks of each origin got the terrain tile of the biome it was generated as
        if (stack != null && !surfaceRegions.isEmpty()) {
            TreeMap<String, int[]> land = new TreeMap<>();
            TreeMap<String, TreeMap<String, Integer>> landTiles = new TreeMap<>();
            int[] ashBlocks = new int[1];
            for (necesse.level.maps.regionSystem.Region r : surfaceRegions) {
                for (int x = 0; x < r.tileWidth; x++) {
                    for (int y = 0; y < r.tileHeight; y++) {
                        int tx = r.tileXOffset + x, ty = r.tileYOffset + y;
                        if (stack.isSurfaceExpensiveWater(tx, ty) || stack.isSurfaceRockOrFloor(tx, ty) || stack.isSurfaceOceanOrRiverOrBeach(tx, ty)) continue;
                        // the ground comes from the spread biome (blended at biome borders), not the expensive one
                        String originName = necesse.engine.registries.BiomeRegistry.getBiome(stack.getSpreadBiomeID(tx, ty)).getStringID();
                        if (!terrainMap.containsKey(originName)) continue;
                        int tileID = level.getTileID(tx, ty);
                        // the charred forest mini biome (CharredForestMiniBiomeWorldPreset) lays ash over whole regions
                        // after the terrain: those blocks say nothing about the terrain (2 test regions once were all ash)
                        if (tileID == necesse.engine.registries.TileRegistry.ashID) {
                            ashBlocks[0]++;
                            continue;
                        }
                        int[] c = land.computeIfAbsent(originName, k -> new int[3]);
                        landTiles.computeIfAbsent(originName, k -> new TreeMap<>()).merge(necesse.engine.registries.TileRegistry.getTile(tileID).getStringID(), 1, Integer::sum);
                        c[0]++;
                        if (tileID == necesse.engine.registries.BiomeRegistry.getBiome(terrainMap.get(originName)).getGenerationTerrainTileID()) c[1]++;
                        if (tileID == necesse.engine.registries.BiomeRegistry.getBiome(originName).getGenerationTerrainTileID()) c[2]++;
                    }
                }
            }
            List<String> lines = new ArrayList<>();
            for (Map.Entry<String, int[]> e : land.entrySet()) {
                int[] c = e.getValue();
                String to = terrainMap.get(e.getKey());
                boolean differ = necesse.engine.registries.BiomeRegistry.getBiome(to).getGenerationTerrainTileID()
                        != necesse.engine.registries.BiomeRegistry.getBiome(e.getKey()).getGenerationTerrainTileID();
                lines.add(e.getKey() + "->" + to + ": " + c[0] + " blocos de terra, " + c[1] + " com o chao novo, " + c[2] + " com o original"
                        + (differ ? "" : " (mesmo chao)") + " " + landTiles.get(e.getKey()));
                // at least a fifth with the new ground: a swamp lays mud patches over much of its grass (once only 109 of 332 blocks were swamp grass)
                if (c[0] >= 200 && differ && (c[1] * 5 < c[0] || c[2] * 10 > c[0])) {
                    fail(failures, "wgb-terrain", new IllegalStateException(lines.get(lines.size() - 1)));
                }
            }
            log.accept("Biomas: chao " + lines + (ashBlocks[0] > 0 ? "; " + ashBlocks[0] + " blocos de cinza (floresta queimada) fora da conta" : ""));
        }

        // wgb-spawn: the spawn block records a surface biome (the terrain), in both modes
        if (stack != null && level.getIdentifier().equals(necesse.engine.util.LevelIdentifier.SURFACE_IDENTIFIER)) {
            Point centre = level.getWorldEntity().defaultSpawnTile != null ? level.getWorldEntity().defaultSpawnTile : spawn;
            level.regionManager.ensureTileIsLoaded(centre.x, centre.y);
            String originName = necesse.engine.registries.BiomeRegistry.getBiome(stack.getExpensiveBiomeID(centre.x, centre.y)).getStringID();
            String recordedName = necesse.engine.registries.BiomeRegistry.getBiome(level.biomeLayer.getBiomeID(centre.x, centre.y)).getStringID();
            if (!srs.random.BiomeSwap.SURFACE.contains(recordedName)) {
                fail(failures, "wgb-spawn", new IllegalStateException("bioma gravado no spawn: " + recordedName + " (origem " + originName + ")"));
            }
            log.accept("Biomas: spawn " + centre.x + "," + centre.y + " origem " + originName + ", gravado como " + recordedName);
        }

        // wgb-leak: a generation that throws (a null region throws before the presets start) turns the swap off again
        if (srs.random.BiomeSwap.generating() != 0) fail(failures, "wgb-leak", new IllegalStateException("marcador ligado antes: " + srs.random.BiomeSwap.generating()));
        int enteredBefore = srs.random.BiomeSwap.entered();
        boolean threw = false;
        try {
            level.generateRegion(null);
        } catch (Throwable expected) {
            threw = true;
        }
        if (!threw) fail(failures, "wgb-leak", new IllegalStateException("a geracao de teste nao lancou"));
        if (srs.random.BiomeSwap.entered() <= enteredBefore) fail(failures, "wgb-leak", new IllegalStateException("a geracao de teste nao ligou o marcador"));
        if (srs.random.BiomeSwap.generating() != 0) fail(failures, "wgb-leak", new IllegalStateException("marcador ligado depois da excecao: " + srs.random.BiomeSwap.generating()));
        if (stack != null) {
            java.lang.reflect.Field spread = necesse.engine.world.biomeGenerator.BiomeGeneratorStack.class.getDeclaredField("biomeSpreadBranch");
            spread.setAccessible(true);
            necesse.engine.world.biomeGenerator.GeneratorStack spreadBranch = (necesse.engine.world.biomeGenerator.GeneratorStack) spread.get(stack);
            GameRandom r = new GameRandom(1919L);
            int differ = 0;
            for (int i = 0; i < 500; i++) {
                int x = spawn.x + r.getIntBetween(-8000, 8000), y = spawn.y + r.getIntBetween(-8000, 8000);
                if (stack.getExpensiveBiomeID(x, y) != stack.get(x, y) || stack.getSpreadBiomeID(x, y) != spreadBranch.get(x, y)) differ++;
            }
            if (differ > 0) fail(failures, "wgb-leak", new IllegalStateException(differ + " de 500 posicoes trocadas fora da geracao"));
        }

        // wgb-context: level.getBiome gives the terrain outside a context and the identity of that terrain inside one
        // (allbiomes only); a context closed by an exception closes; with identityOn off it never swaps
        // a test region far from the rest has no loaded neighbour, so its rooms are small and none of it is outside;
        // the loaded regions around the spawn are
        List<necesse.level.maps.regionSystem.Region> surfaceCandidates = new ArrayList<>(surfaceRegions);
        int srx = level.regionManager.getRegionCoordByTile(spawn.x), sry = level.regionManager.getRegionCoordByTile(spawn.y);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                necesse.level.maps.regionSystem.Region r = level.regionManager.getRegion(srx + dx, sry + dy, false);
                if (r != null) surfaceCandidates.add(r);
            }
        }
        Point surfaceTile = differingTile(level, surfaceCandidates, spawn);
        if (identityOn) {
            // without a block whose identity differs from its terrain the checks below can't tell them apart
            necesse.level.maps.biomes.Biome sr = recordedBiome(level, surfaceTile.x, surfaceTile.y);
            if (identityOf(sr) == sr) fail(failures, "wgb-context", new IllegalStateException("nenhum bloco da superficie com identidade diferente do terreno"));
            if (cave != null && (caveCentre == null || identityOf(recordedBiome(cave, caveCentre.x, caveCentre.y)) == recordedBiome(cave, caveCentre.x, caveCentre.y))) {
                fail(failures, "wgb-context", new IllegalStateException("nenhum bloco da caverna com identidade diferente do terreno"));
            }
        }
        for (int pass = 0; pass < 2; pass++) {
            Level l = pass == 0 ? level : cave;
            Point p = pass == 0 ? surfaceTile : caveCentre;
            if (l == null || p == null) continue;
            String where = l.getIdentifier() + " " + p.x + "," + p.y;
            necesse.level.maps.biomes.Biome rec = recordedBiome(l, p.x, p.y);
            necesse.level.maps.biomes.Biome expected = identityOn ? identityOf(rec) : rec;
            if (l.getBiome(p.x, p.y) != rec) fail(failures, "wgb-context", new IllegalStateException(where + ": fora do contexto " + l.getBiome(p.x, p.y).getStringID() + ", gravado " + rec.getStringID()));
            boolean entered = srs.random.BiomeSwap.enterIdentityContext();
            necesse.level.maps.biomes.Biome inside;
            try {
                inside = l.getBiome(p.x, p.y);
            } finally {
                if (entered) srs.random.BiomeSwap.exitIdentityContext();
            }
            if (entered != identityOn) fail(failures, "wgb-context", new IllegalStateException(where + ": contexto aberto " + entered + ", identityOn " + identityOn));
            if (inside != expected) fail(failures, "wgb-context", new IllegalStateException(where + ": dentro do contexto " + inside.getStringID() + ", esperado " + expected.getStringID()));
            if (l.getBiome(p.x, p.y) != rec) fail(failures, "wgb-context", new IllegalStateException(where + ": depois do contexto " + l.getBiome(p.x, p.y).getStringID()));
            try {
                boolean e = srs.random.BiomeSwap.enterIdentityContext();
                try {
                    throw new IllegalStateException("srs-teste");
                } finally {
                    if (e) srs.random.BiomeSwap.exitIdentityContext();
                }
            } catch (IllegalStateException expectedException) {
                // the exception closes the context through the finally
            }
            if (l.getBiome(p.x, p.y) != rec) fail(failures, "wgb-context", new IllegalStateException(where + ": depois de uma excecao " + l.getBiome(p.x, p.y).getStringID()));
            log.accept("Biomas: contexto em " + where + ": gravado " + rec.getStringID() + ", dentro " + inside.getStringID() + ", esperado " + expected.getStringID());
        }
        {
            boolean saved = srs.random.BiomeSwap.identityOn;
            srs.random.BiomeSwap.identityOn = false;
            try {
                boolean e = srs.random.BiomeSwap.enterIdentityContext();
                try {
                    if (level.getBiome(surfaceTile.x, surfaceTile.y) != recordedBiome(level, surfaceTile.x, surfaceTile.y)) {
                        fail(failures, "wgb-context", new IllegalStateException("identityOn falso trocou o bioma"));
                    }
                } finally {
                    if (e) srs.random.BiomeSwap.exitIdentityContext();
                }
                if (e) fail(failures, "wgb-context", new IllegalStateException("identityOn falso abriu um contexto"));
            } finally {
                srs.random.BiomeSwap.identityOn = saved;
            }
        }
        if (cave != null && caveCentre != null) {
            // a generation running inside a context (one level deeper) reads the terrain; back at the context's depth,
            // the identity again
            necesse.level.maps.biomes.Biome rec = recordedBiome(cave, caveCentre.x, caveCentre.y);
            boolean e = srs.random.BiomeSwap.enterIdentityContext();
            try {
                srs.random.BiomeSwap.enterGeneration(cave);
                try {
                    if (cave.getBiome(caveCentre.x, caveCentre.y) != rec) {
                        fail(failures, "wgb-context", new IllegalStateException("geracao dentro do contexto leu " + cave.getBiome(caveCentre.x, caveCentre.y).getStringID()));
                    }
                } finally {
                    srs.random.BiomeSwap.exitGeneration(cave, null, false);
                }
                necesse.level.maps.biomes.Biome after = cave.getBiome(caveCentre.x, caveCentre.y);
                if (after != (identityOn ? identityOf(rec) : rec)) {
                    fail(failures, "wgb-context", new IllegalStateException("depois da geracao dentro do contexto: " + after.getStringID()));
                }
            } finally {
                if (e) srs.random.BiomeSwap.exitIdentityContext();
            }
        }

        // wgb-rain: the patched rain row lambda (RainRowPatch, a custom patch: synthetic methods are out of reach of
        // @ModMethodPatch) reads the identity
        {
            final Level l = level;
            final Point p = surfaceTile;
            final necesse.level.maps.biomes.Biome[] seen = new necesse.level.maps.biomes.Biome[1];
            final int[] seenAt = new int[2];
            final int[] row = {p.y};
            necesse.gfx.camera.GameCamera camera = new necesse.gfx.camera.GameCamera(0, 0, 100, 100) {
                @Override
                public int getTileDrawY(int tileY) {
                    row[0] = tileY;
                    return super.getTileDrawY(tileY);
                }

                @Override
                public int getTileDrawX(int tileX) {
                    // called inside the row loop, right before level.getBiome, only for outside tiles
                    // and throws, so the lambda ends by an exception, which must close its context too
                    seen[0] = l.getBiome(tileX, row[0]);
                    seenAt[0] = tileX;
                    seenAt[1] = row[0];
                    throw new IllegalStateException("srs-teste-chuva");
                }
            };
            // one block, a row of 1: the lambda never loads (or generates) a neighbour
            int x0 = p.x, y0 = p.y;
            necesse.gfx.drawables.LevelDrawUtils.DrawArea area = new necesse.gfx.drawables.LevelDrawUtils.DrawArea(l, x0, x0, y0, y0);
            java.lang.reflect.Method lambda = null;
            try {
                lambda = necesse.gfx.drawables.LevelDrawUtils.class.getDeclaredMethod(srs.random.BiomeSwap.RAIN_ROW_LAMBDA,
                        necesse.gfx.drawables.LevelDrawUtils.DrawArea.class, int.class, int.class, long.class, necesse.gfx.camera.GameCamera.class,
                        float.class, necesse.gfx.drawOptions.texture.SharedTextureDrawOptions.class, necesse.engine.gameLoop.tickManager.TickManager.class);
                lambda.setAccessible(true);
            } catch (NoSuchMethodException missing) {
                fail(failures, "wgb-rain", missing);
            }
            String thrown = "nada";
            if (lambda != null) {
                try {
                    lambda.invoke(new necesse.gfx.drawables.LevelDrawUtils(l), area, 0, 1, 0L, camera, 1f, null, null);
                } catch (java.lang.reflect.InvocationTargetException e) {
                    thrown = String.valueOf(e.getCause());
                }
            }
            if (lambda == null) {
                // already reported
            } else if (seen[0] == null) {
                fail(failures, "wgb-rain", new IllegalStateException("nenhum bloco ao ar livre em " + x0 + "," + y0 + " (ao ar livre: " + level.isOutside(p.x, p.y) + "), o lambda lancou " + thrown));
            } else {
                necesse.level.maps.biomes.Biome rec = recordedBiome(l, seenAt[0], seenAt[1]);
                necesse.level.maps.biomes.Biome expected = identityOn ? identityOf(rec) : rec;
                if (seen[0] != expected) fail(failures, "wgb-rain", new IllegalStateException("na chuva " + seen[0].getStringID() + ", esperado " + expected.getStringID()));
                if (l.getBiome(seenAt[0], seenAt[1]) != rec) fail(failures, "wgb-rain", new IllegalStateException("depois da chuva " + l.getBiome(seenAt[0], seenAt[1]).getStringID()));
                if (!thrown.contains("srs-teste-chuva")) fail(failures, "wgb-rain", new IllegalStateException("o lambda lancou " + thrown));
                log.accept("Biomas: chuva em " + seenAt[0] + "," + seenAt[1] + ": gravado " + rec.getStringID() + ", lido " + seen[0].getStringID()
                        + ", esperado " + expected.getStringID() + "; o lambda lancou " + thrown);
            }
        }

        // wgb-wind: the patched WeatherLevelLayer.tickTileEffects (WeatherTickTileEffectsPatch) reads the identity; a
        // throw from inside closes its context
        {
            final Level l = level;
            Point p = null;
            necesse.level.maps.regionSystem.Region pr = l.regionManager.getRegionByTile(surfaceTile.x, surfaceTile.y, false);
            // a block with wind under the biome read there; first one whose identity differs from its terrain
            for (int pass = 0; pass < 2 && p == null; pass++) {
                for (int dx = 0; dx < pr.tileWidth && p == null; dx++) {
                    for (int dy = 0; dy < pr.tileHeight && p == null; dy++) {
                        int x = pr.tileXOffset + dx, y = pr.tileYOffset + dy;
                        necesse.level.maps.biomes.Biome rec = recordedBiome(l, x, y);
                        necesse.level.maps.biomes.Biome expected = identityOn ? identityOf(rec) : rec;
                        if (pass == 0 && expected == rec) continue;
                        if (expected.getWindModifier(l, x, y) > 0) p = new Point(x, y);
                    }
                }
            }
            if (p == null) {
                log.accept("Biomas: nenhum bloco com vento perto de " + surfaceTile.x + "," + surfaceTile.y + ", wgb-wind pulado");
            } else {
                final Point wp = p;
                final necesse.level.maps.biomes.Biome[] seen = new necesse.level.maps.biomes.Biome[1];
                necesse.level.maps.layers.WeatherLevelLayer layer = new necesse.level.maps.layers.WeatherLevelLayer(l) {
                    @Override
                    public float getWindSpeed() {
                        // called inside the tile loop, after level.getBiome and a positive wind modifier
                        seen[0] = l.getBiome(wp.x, wp.y);
                        throw new IllegalStateException("srs-teste-vento");
                    }
                };
                boolean savedWind = necesse.engine.Settings.windEffects;
                necesse.engine.Settings.windEffects = true;
                String thrown = "nada";
                try {
                    layer.tickTileEffects(null, null, new necesse.gfx.drawables.LevelDrawUtils.DrawArea(l, wp.x, wp.x + 1, wp.y, wp.y + 1));
                } catch (IllegalStateException e) {
                    thrown = e.getMessage();
                } finally {
                    necesse.engine.Settings.windEffects = savedWind;
                }
                necesse.level.maps.biomes.Biome rec = recordedBiome(l, wp.x, wp.y);
                necesse.level.maps.biomes.Biome expected = identityOn ? identityOf(rec) : rec;
                if (seen[0] != expected) fail(failures, "wgb-wind", new IllegalStateException("no vento " + (seen[0] == null ? "nada" : seen[0].getStringID()) + ", esperado " + expected.getStringID()));
                if (l.getBiome(wp.x, wp.y) != rec) fail(failures, "wgb-wind", new IllegalStateException("depois do vento " + l.getBiome(wp.x, wp.y).getStringID()));
                log.accept("Biomas: vento em " + wp.x + "," + wp.y + ": gravado " + rec.getStringID() + ", lido " + (seen[0] == null ? "nada" : seen[0].getStringID())
                        + ", esperado " + expected.getStringID() + "; lancou " + thrown);
            }
        }
        if (srs.random.BiomeSwap.openContexts() != 0) fail(failures, "wgb-context", new IllegalStateException(srs.random.BiomeSwap.openContexts() + " contextos abertos no fim"));

        // wgb-identities: what an identity still does works for every candidate: weather on the surface, cave and deep
        // cave chest rooms and ruins (a null room counts as a failure)
        List<String> excludedLines = new ArrayList<>();
        int passed = 0;
        for (String id : srs.random.BiomeSwap.ALL_CANDIDATES) {
            necesse.level.maps.biomes.Biome b = necesse.engine.registries.BiomeRegistry.getBiome(id);
            String problem = null;
            try {
                b.canRain(level);
                if (b.getRainColor(level, surfaceTile.x, surfaceTile.y) == null) throw new IllegalStateException("cor da chuva nula");
                b.getWindModifier(level, surfaceTile.x, surfaceTile.y);
                b.getWindSpeedParticleLimit(level);
                b.getWindAmountParticleLimit(level);
                b.getWindParticleBufferModifier(level);
                for (long s = 0; s < 8; s++) {
                    if (b.getNewCaveChestRoomPreset(new GameRandom(s), new java.util.concurrent.atomic.AtomicInteger((int) s)) == null) throw new IllegalStateException("sala de bau nula");
                    if (b.getNewDeepCaveChestRoomPreset(new GameRandom(s), new java.util.concurrent.atomic.AtomicInteger((int) s)) == null) throw new IllegalStateException("sala de bau profunda nula");
                    if (b.getNewCaveRuinsPreset(new GameRandom(s), new java.util.concurrent.atomic.AtomicInteger((int) s)) == null) throw new IllegalStateException("ruina nula");
                    if (b.getNewDeepCaveRuinsPreset(new GameRandom(s), new java.util.concurrent.atomic.AtomicInteger((int) s)) == null) throw new IllegalStateException("ruina profunda nula");
                }
            } catch (Throwable t) {
                problem = t.toString();
            }
            boolean excluded = srs.random.BiomeSwap.EXCLUDED_IDENTITIES.contains(id);
            if (problem != null) {
                if (excluded) excludedLines.add(id + " (" + problem + ")");
                else fail(failures, "wgb-identities", new IllegalStateException(id + ": " + problem));
            } else {
                passed++;
                if (excluded) excludedLines.add(id + " (passou agora, mas fora da lista)");
            }
        }
        log.accept("Biomas: " + passed + " identidades funcionam; fora: " + excludedLines);

        // wgb-mobs: mobs drawn on a block of a new region (any mode) come from the table of the terrain biome recorded there
        {
            Level mobLevel = null;
            Point mobTile = null;
            for (int pass = 0; pass < 2 && mobTile == null; pass++) {
                List<necesse.level.maps.regionSystem.Region> list = pass == 0 ? surfaceRegions : caveRegions;
                if (!list.isEmpty()) {
                    necesse.level.maps.regionSystem.Region r = list.get(0);
                    mobLevel = pass == 0 ? level : cave;
                    mobTile = new Point(r.tileXOffset + r.tileWidth / 2, r.tileYOffset + r.tileHeight / 2);
                }
            }
            if (mobTile == null) {
                log.accept("Biomas: nenhum bloco de teste, wgb-mobs pulado");
            } else {
                necesse.level.maps.biomes.Biome terrainBiome = mobLevel.getBiome(mobTile.x, mobTile.y);
                Set<MobChance> allowed = mobChances(terrainBiome.getMobSpawnTable(mobLevel));
                MobSpawnTable table = mobLevel.getMobSpawnTable(mobTile.x, mobTile.y);
                GameRandom r = new GameRandom(20L);
                int drawn = 0, outside = 0;
                for (int i = 0; i < 20; i++) {
                    MobChance c = table.getRandomMob(mobLevel, null, mobTile, r, "mobspawning");
                    if (c == null) continue;
                    drawn++;
                    if (!allowed.contains(c)) outside++;
                }
                if (drawn == 0 || outside > 0) {
                    fail(failures, "wgb-mobs", new IllegalStateException(terrainBiome.getStringID() + " em " + mobTile.x + "," + mobTile.y + ": "
                            + drawn + " sorteados, " + outside + " fora da tabela"));
                }
                log.accept("Biomas: " + drawn + " mobs sorteados em " + mobTile.x + "," + mobTile.y + " (" + mobLevel.getIdentifier() + ", "
                        + terrainBiome.getStringID() + "), " + outside + " fora da tabela");
            }
        }
    }

    /** The biome recorded in the block, read without Level.getBiome (no identity), with the level's fallback. */
    private static necesse.level.maps.biomes.Biome recordedBiome(Level level, int tileX, int tileY) {
        necesse.level.maps.biomes.Biome b = level.biomeLayer.getBiome(tileX, tileY);
        return b == necesse.engine.registries.BiomeRegistry.UNKNOWN ? level.baseBiome : b;
    }

    /** The identity of a recorded terrain biome (the biome itself when it is not a swapped terrain). */
    private static necesse.level.maps.biomes.Biome identityOf(necesse.level.maps.biomes.Biome terrain) {
        return necesse.engine.registries.BiomeRegistry.getBiome(srs.random.BiomeSwap.identityForTerrain(terrain.getID()));
    }

    /**
     * A block of one of these regions whose identity differs from its terrain, so the identity tests can tell them
     * apart, preferably outside (rain and wind only happen there); the best found, or the fallback when there is none.
     */
    private static Point differingTile(Level level, List<necesse.level.maps.regionSystem.Region> regions, Point fallback) {
        Point[] best = new Point[4];
        for (necesse.level.maps.regionSystem.Region r : regions) {
            for (int dx = 0; dx < r.tileWidth; dx++) {
                for (int dy = 0; dy < r.tileHeight; dy++) {
                    int x = r.tileXOffset + dx, y = r.tileYOffset + dy;
                    necesse.level.maps.biomes.Biome rec = recordedBiome(level, x, y);
                    int rank = (identityOf(rec) != rec ? 2 : 0) + (level.isOutside(x, y) ? 1 : 0);
                    if (best[rank] == null) best[rank] = new Point(x, y);
                }
            }
            if (best[3] != null) return best[3];
        }
        for (int rank = 2; rank >= 0; rank--) if (best[rank] != null) return best[rank];
        return fallback;
    }

    /**
     * One answer of BiomeSwap.presetBiome (the centre read of a cave chest room or ruin): the identity of the recorded
     * terrain in a server cave or deep cave in allbiomes, the terrain otherwise; Level.getBiome at the same block, read
     * while the room's place function runs, still gives the terrain.
     */
    private static void checkPresetBiome(Level l, int x, int y, necesse.level.maps.biomes.Biome given, boolean identityOn, List<String> problems, int[] calls) {
        necesse.level.maps.biomes.Biome rec = recordedBiome(l, x, y);
        boolean caves = identityOn && !l.isClient()
                && (l.getClass() == necesse.level.maps.CaveLevel.class || l.getClass() == necesse.level.maps.DeepCaveLevel.class);
        necesse.level.maps.biomes.Biome expected = caves ? identityOf(rec) : rec;
        calls[0]++;
        if (caves) calls[1]++;
        if (given != expected) {
            problems.add(l.getIdentifier() + " " + x + "," + y + ": sala de bau de " + given.getStringID() + ", gravado " + rec.getStringID() + ", esperado " + expected.getStringID());
        }
        necesse.level.maps.biomes.Biome plain = l.getBiome(x, y);
        if (plain != rec) problems.add(l.getIdentifier() + " " + x + "," + y + ": getBiome dentro da sala de bau deu " + plain.getStringID() + ", terreno " + rec.getStringID());
    }

    /**
     * Turns 3x3 blocks of a loaded cave region at this block into water, applies a preset whose only content is
     * PresetUtils.addShoreTiles (as many cave presets do) and checks that every block got the cave tile of its recorded
     * terrain, not of its identity; the tiles are put back. Returns the problem, or null.
     */
    private static String shoreCheck(Level l, Point p, Consumer<String> log) {
        necesse.level.maps.regionSystem.Region r = l.regionManager.getRegionByTile(p.x, p.y, false);
        if (r == null) return "regiao de " + p.x + "," + p.y + " nao carregada";
        int sx = Math.max(r.tileXOffset, Math.min(p.x, r.tileXOffset + r.tileWidth - 3));
        int sy = Math.max(r.tileYOffset, Math.min(p.y, r.tileYOffset + r.tileHeight - 3));
        boolean deepLevel = l.getIdentifier().equals(necesse.engine.util.LevelIdentifier.DEEP_CAVE_IDENTIFIER);
        int[] saved = new int[9];
        for (int i = 0; i < 9; i++) {
            saved[i] = l.getTileID(sx + i % 3, sy + i / 3);
            l.setTile(sx + i % 3, sy + i / 3, necesse.engine.registries.TileRegistry.waterID);
        }
        String problem = null;
        int distinguishable = 0;
        try {
            necesse.level.maps.presets.Preset preset = new necesse.level.maps.presets.Preset(3, 3);
            necesse.level.maps.presets.PresetUtils.addShoreTiles(preset, 0, 0, 3, 3);
            preset.applyToLevel(l, sx, sy);
            for (int i = 0; i < 9; i++) {
                int x = sx + i % 3, y = sy + i / 3;
                necesse.level.maps.biomes.Biome rec = recordedBiome(l, x, y);
                necesse.level.maps.biomes.Biome id = identityOf(rec);
                int expected = deepLevel ? rec.getGenerationDeepCaveTileID() : rec.getGenerationCaveTileID();
                int identityTile = deepLevel ? id.getGenerationDeepCaveTileID() : id.getGenerationCaveTileID();
                if (identityTile != expected) distinguishable++;
                if (l.getTileID(x, y) != expected && problem == null) {
                    problem = l.getIdentifier() + " " + x + "," + y + ": margem " + necesse.engine.registries.TileRegistry.getTile(l.getTileID(x, y)).getStringID()
                            + ", esperado " + necesse.engine.registries.TileRegistry.getTile(expected).getStringID() + " (" + rec.getStringID() + ", identidade " + id.getStringID() + ")";
                }
            }
        } finally {
            for (int i = 0; i < 9; i++) l.setTile(sx + i % 3, sy + i / 3, saved[i]);
        }
        log.accept("Biomas: margem em " + sx + "," + sy + " (" + l.getIdentifier() + "): " + (problem == null ? "chao do terreno" : problem)
                + ", " + distinguishable + " de 9 blocos com chao de identidade diferente");
        return problem;
    }

    private static int biomeID(String stringID) {
        try {
            return necesse.engine.registries.BiomeRegistry.getBiomeIDRaw(stringID);
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** Generates the region holding this tile if it was never generated; null (logged) when it already was. */
    private static necesse.level.maps.regionSystem.Region generateTestRegion(Level level, int tx, int ty, Consumer<String> log) {
        int rx = level.regionManager.getRegionCoordByTile(tx);
        int ry = level.regionManager.getRegionCoordByTile(ty);
        if (level.regionManager.isRegionGenerated(rx, ry)) {
            log.accept("Biomas: regiao de teste " + rx + "x" + ry + " de " + level.getIdentifier() + " ja gerada (srs test repetido?), pulada");
            return null;
        }
        level.regionManager.ensureTileIsLoaded(tx, ty);
        return level.regionManager.getRegion(rx, ry, false);
    }

    private static necesse.engine.world.biomeGenerator.BiomeGeneratorStack generatorStack(Level level) throws Exception {
        if (!(level instanceof necesse.level.maps.BiomeGeneratorStackLevel)) return null;
        java.lang.reflect.Field f = necesse.level.maps.BiomeGeneratorStackLevel.class.getDeclaredField("generatorStack");
        f.setAccessible(true);
        return (necesse.engine.world.biomeGenerator.BiomeGeneratorStack) f.get(level);
    }

    /** Every chance of a spawn table, its includes too. */
    @SuppressWarnings("unchecked")
    private static Set<MobChance> mobChances(MobSpawnTable table) throws Exception {
        Set<MobChance> out = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<MobChance, Boolean>());
        if (table == null) return out;
        java.lang.reflect.Field includes = MobSpawnTable.class.getDeclaredField("includes");
        java.lang.reflect.Field chances = MobSpawnTable.class.getDeclaredField("table");
        includes.setAccessible(true);
        chances.setAccessible(true);
        out.addAll((java.util.Collection<MobChance>) chances.get(table));
        for (MobSpawnTable include : (java.util.Collection<MobSpawnTable>) includes.get(table)) out.addAll(mobChances(include));
        return out;
    }

    // ---- Tela: espacos de save ----

    private static void deleteTree(java.io.File f) {
        java.io.File[] kids = f.listFiles();
        if (kids != null) for (java.io.File k : kids) deleteTree(k);
        f.delete();
    }

    private static void testSlots(Map<String, Integer> failures, Consumer<String> log) {
        int before = 0;
        for (int v : failures.values()) before += v;
        java.io.File dir = new java.io.File(necesse.engine.GlobalData.cfgPath(), "srs-slot-test");
        deleteTree(dir);
        dir.mkdirs();
        try {
            SaveSlots slots = new SaveSlots(dir);
            try {
                testSlotRoundtrip(failures, slots);
            } catch (Throwable t) {
                fail(failures, "slot-roundtrip", t);
            }
            try {
                testSlotIsolated(failures, slots);
            } catch (Throwable t) {
                fail(failures, "slot-isolated", t);
            }
            try {
                testSlotBad(failures, slots);
            } catch (Throwable t) {
                fail(failures, "slot-bad", t);
            }
            try {
                testSlotName(failures, slots);
            } catch (Throwable t) {
                fail(failures, "slot-name", t);
            }
            try {
                testSlotTmp(failures, dir);
            } catch (Throwable t) {
                fail(failures, "slot-tmp", t);
            }
            try {
                testSlotBounds(failures, slots, dir);
            } catch (Throwable t) {
                fail(failures, "slot-bounds", t);
            }
        } finally {
            deleteTree(dir);
        }
        int after = 0;
        for (int v : failures.values()) after += v;
        log.accept("Tela: espacos de save: " + (after - before) + " falhas");
    }

    private static void slotCheck(Map<String, Integer> failures, String name, boolean ok, String msg) {
        if (!ok) fail(failures, name, new IllegalStateException(msg));
    }

    private static void testSlotRoundtrip(Map<String, Integer> failures, SaveSlots slots) {
        SRSSettings s = strangeSettings();
        slotCheck(failures, "slot-roundtrip", slots.write(1, s, true), "write falhou");
        SaveSlots.Slot r = slots.read(1);
        slotCheck(failures, "slot-roundtrip", r.state == SaveSlots.State.OK, "estado " + r.state);
        slotCheck(failures, "slot-roundtrip", r.settings != null && r.settings.toScript().equals(s.toScript()), "script diferente");
        slotCheck(failures, "slot-roundtrip", r.name != null && !r.name.isEmpty(), "sem nome");
        slotCheck(failures, "slot-roundtrip", r.date != null && !r.date.isEmpty(), "sem data");
        slotCheck(failures, "slot-roundtrip", slots.file(1).getName().endsWith("-save1.cfg"), "nome do arquivo " + slots.file(1));
        slotCheck(failures, "slot-roundtrip", slots.read(2).state == SaveSlots.State.EMPTY, "espaco 2 nao vazio");
        slots.delete(1);
    }

    private static void testSlotIsolated(Map<String, Integer> failures, SaveSlots slots) {
        String[] scripts = new String[SaveSlots.COUNT + 1];
        for (int n = 1; n <= SaveSlots.COUNT; n++) {
            SRSSettings s = new SRSSettings();
            s.seed = 1000L + n;
            slotCheck(failures, "slot-isolated", slots.write(n, s, false), "write " + n);
            scripts[n] = s.toScript();
        }
        slotCheck(failures, "slot-isolated", slots.delete(4), "delete 4");
        SRSSettings novo = new SRSSettings();
        novo.seed = 777L;
        slotCheck(failures, "slot-isolated", slots.write(6, novo, false), "write 6");
        scripts[6] = novo.toScript();
        for (int n = 1; n <= SaveSlots.COUNT; n++) {
            SaveSlots.Slot r = slots.read(n);
            if (n == 4) {
                slotCheck(failures, "slot-isolated", r.state == SaveSlots.State.EMPTY, "4 deveria estar vazio: " + r.state);
            } else {
                slotCheck(failures, "slot-isolated", r.state == SaveSlots.State.OK && r.settings.toScript().equals(scripts[n]), "espaco " + n + " mudou");
            }
        }
        slotCheck(failures, "slot-isolated", slots.delete(4), "delete de vazio deve dar ok");
        for (int n = 1; n <= SaveSlots.COUNT; n++) slots.delete(n);
    }

    private static void testSlotTmp(Map<String, Integer> failures, java.io.File dir) throws java.io.IOException {
        java.io.File d = new java.io.File(dir, "tmp-test");
        deleteTree(d);
        d.mkdirs();
        SaveSlots probe = new SaveSlots(d);
        java.io.File stale = new java.io.File(d, probe.file(3).getName() + ".tmp");
        java.nio.file.Files.write(stale.toPath(), "lixo".getBytes("UTF-8"));
        SaveSlots slots = new SaveSlots(d);
        slotCheck(failures, "slot-tmp", !stale.exists(), "tmp antigo nao foi removido");
        SRSSettings s = strangeSettings();
        slotCheck(failures, "slot-tmp", slots.write(1, s, true), "write 1");
        String before = slots.read(1).settings.toScript();
        slotCheck(failures, "slot-tmp", !new java.io.File(d, slots.file(1).getName() + ".tmp").exists(), "tmp sobrou apos write ok");
        // a failed write: the target is a non-empty folder, so the move fails
        java.io.File blocked = slots.file(2);
        blocked.mkdirs();
        java.io.File child = new java.io.File(blocked, "x.txt");
        java.nio.file.Files.write(child.toPath(), "x".getBytes("UTF-8"));
        slotCheck(failures, "slot-tmp", !slots.write(2, s, true), "write em destino impossivel deveria falhar");
        slotCheck(failures, "slot-tmp", !new java.io.File(d, blocked.getName() + ".tmp").exists(), "tmp sobrou apos falha");
        slotCheck(failures, "slot-tmp", child.exists(), "conteudo do destino mudou");
        slotCheck(failures, "slot-tmp", slots.read(1).settings.toScript().equals(before), "espaco 1 mudou");
        deleteTree(d);
    }

    private static void testSlotBounds(Map<String, Integer> failures, SaveSlots slots, java.io.File dir) {
        java.io.File d = new java.io.File(dir, "bounds-test");
        deleteTree(d);
        d.mkdirs();
        SaveSlots b = new SaveSlots(d);
        for (int n : new int[]{0, 8, -1}) {
            for (int op = 0; op < 4; op++) {
                boolean threw = false;
                try {
                    if (op == 0) b.file(n);
                    else if (op == 1) b.read(n);
                    else if (op == 2) b.write(n, new SRSSettings(), true);
                    else b.delete(n);
                } catch (IllegalArgumentException e) {
                    threw = true;
                }
                slotCheck(failures, "slot-bounds", threw, "espaco " + n + " operacao " + op + " nao foi recusada");
            }
        }
        String[] left = d.list();
        slotCheck(failures, "slot-bounds", left != null && left.length == 0, "arquivo criado fora do limite");
        deleteTree(d);
    }

    private static void testPresetMatchHelpers(Map<String, Integer> failures) {
        for (Presets.Preset p : Presets.difficulties()) {
            SRSSettings s = new SRSSettings();
            Presets.apply(p, s);
            Presets.Preset got = Presets.matchingDifficulty(s);
            if (got == null || !got.id.equals(p.id)) fail(failures, "pre-match-helpers", new IllegalStateException(p.id + " -> " + (got == null ? "null" : got.id)));
        }
        for (Presets.Preset p : Presets.chaos()) {
            SRSSettings s = strangeSettings();
            Presets.apply(p, s);
            Presets.Preset got = Presets.matchingChaos(s);
            if (got == null || !got.id.equals(p.id)) fail(failures, "pre-match-helpers", new IllegalStateException(p.id + " -> " + (got == null ? "null" : got.id)));
        }
        SRSSettings c = strangeSettings();
        if (Presets.matchingDifficulty(c) != null || Presets.matchingChaos(c) != null) {
            fail(failures, "pre-match-helpers", new IllegalStateException("config personalizada reconhecida"));
        }
    }

    private static void testSlotBad(Map<String, Integer> failures, SaveSlots slots) throws java.io.IOException {
        java.nio.file.Files.write(slots.file(1).toPath(), new byte[0]);
        byte[] junk = new byte[300];
        new java.util.Random(5).nextBytes(junk);
        java.nio.file.Files.write(slots.file(2).toPath(), junk);
        java.nio.file.Files.write(slots.file(3).toPath(), "nome=Teste\ndata=01/01/26 10:00\n".getBytes("UTF-8"));
        String other = "nome=Antiga\ndata=01/01/26 10:00\n{\n\tSETTINGS = {\n\t\tchaveDesconhecida = 5,\n\t\tspoilerLog = false\n\t}\n}\n";
        java.nio.file.Files.write(slots.file(4).toPath(), other.getBytes("UTF-8"));
        for (int n = 1; n <= 3; n++) {
            SaveSlots.Slot r = slots.read(n);
            slotCheck(failures, "slot-bad", r.state == SaveSlots.State.UNREADABLE, "espaco " + n + " deveria ser ilegivel: " + r.state);
        }
        SaveSlots.Slot r = slots.read(4);
        slotCheck(failures, "slot-bad", r.state == SaveSlots.State.OK, "de outra versao: " + r.state);
        if (r.state == SaveSlots.State.OK) {
            SRSSettings def = new SRSSettings();
            slotCheck(failures, "slot-bad", !r.settings.spoilerLog, "chave presente nao carregou");
            r.settings.spoilerLog = def.spoilerLog;
            slotCheck(failures, "slot-bad", r.settings.toScript().equals(def.toScript()), "chaves faltando nao ficaram no padrao");
        }
        for (int n = 1; n <= SaveSlots.COUNT; n++) slots.delete(n);
    }

    private static void testSlotName(Map<String, Integer> failures, SaveSlots slots) {
        SRSSettings s = new SRSSettings();
        Presets.apply(Presets.difficulties().get(5), s);
        slotCheck(failures, "slot-name", slots.write(1, s, true), "write pt");
        slotCheck(failures, "slot-name", "Varia\u00e7\u00e3o + \u00c1rduo".equals(slots.read(1).name), "pt: " + slots.read(1).name);
        slotCheck(failures, "slot-name", slots.write(1, s, false), "write en");
        slotCheck(failures, "slot-name", "Variation + Arduous".equals(slots.read(1).name), "en: " + slots.read(1).name);
        slots.delete(1);
    }

    // ---- Tela: pre-definicoes ----

    private static SRSSettings strangeSettings() {
        SRSSettings s = new SRSSettings();
        s.seed = 123L;
        s.visualMode = "anyresize";
        s.translationMode = "wordsall";
        s.translations = true;
        s.worldGenMode = "allbiomes";
        s.bossPool = "reaper,cryoqueen";
        s.visualFolders = "mobs,items";
        s.excludeMobs = "zombie";
        s.excludeItems = "woodsword";
        s.spoilerLog = false;
        s.townNPCPool = "human";
        s.dropGroups = "rocks";
        s.weaponDamageMax = 1.1F; // no difficulty matches (the default challenge is Balanced)
        return s;
    }

    private static List<java.lang.reflect.Field> settingFields() {
        List<java.lang.reflect.Field> out = new ArrayList<>();
        for (java.lang.reflect.Field f : SRSSettings.class.getFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || java.lang.reflect.Modifier.isFinal(f.getModifiers())) continue;
            out.add(f);
        }
        return out;
    }

    private static Object get(java.lang.reflect.Field f, SRSSettings s) {
        try {
            return f.get(s);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void testPresets(Map<String, Integer> failures, Consumer<String> log) {
        int before = 0;
        for (int v : failures.values()) before += v;
        try {
            testPresetOnlyChallenge(failures);
        } catch (Throwable t) {
            fail(failures, "pre-only-challenge", t);
        }
        try {
            testPresetChaos(failures);
        } catch (Throwable t) {
            fail(failures, "pre-chaos", t);
        }
        try {
            testPresetIndependent(failures);
        } catch (Throwable t) {
            fail(failures, "pre-independent", t);
        }
        try {
            testPresetLimits(failures);
        } catch (Throwable t) {
            fail(failures, "pre-limits", t);
        }
        try {
            testPresetName(failures);
        } catch (Throwable t) {
            fail(failures, "pre-name", t);
        }
        try {
            testPresetMatchHelpers(failures);
        } catch (Throwable t) {
            fail(failures, "pre-match-helpers", t);
        }
        try {
            testPresetScript(failures);
        } catch (Throwable t) {
            fail(failures, "pre-script", t);
        }
        int after = 0;
        for (int v : failures.values()) after += v;
        log.accept("Tela: pre-definicoes: " + Presets.difficulties().size() + " dificuldades, " + Presets.chaos().size() + " caos, "
                + (after - before) + " falhas");
    }

    /** Spec table of the challenge set, per difficulty: damage, health, defense, knockback, weapons, drops, prices as min,max pairs. */
    private static final float[][] DIFFICULTY_TABLE = {
            {0.3F, 0.4F, 0.5F, 0.7F, 0.5F, 0.7F, 1.3F, 1.6F, 1.3F, 2.0F, 1.5F, 3.0F, 0.4F, 0.7F},
            {0.4F, 0.5F, 0.6F, 0.8F, 0.6F, 0.8F, 1.2F, 1.4F, 1.2F, 1.8F, 1.2F, 2.8F, 0.5F, 0.8F},
            {0.5F, 0.6F, 0.7F, 0.9F, 0.7F, 0.9F, 1.0F, 1.3F, 1.0F, 1.8F, 0.8F, 2.5F, 0.6F, 1.0F},
            {0.6F, 0.8F, 0.8F, 1.2F, 0.8F, 1.2F, 0.8F, 1.2F, 0.8F, 1.8F, 0.4F, 2.5F, 0.5F, 1.5F},
            {0.8F, 1.0F, 0.9F, 1.3F, 0.9F, 1.3F, 0.8F, 1.1F, 0.8F, 1.4F, 0.4F, 2.0F, 0.9F, 1.4F},
            {1.0F, 1.3F, 1.0F, 1.5F, 1.0F, 1.5F, 0.7F, 1.0F, 0.7F, 1.3F, 0.4F, 1.6F, 1.0F, 1.6F},
            {1.2F, 1.6F, 1.2F, 1.8F, 1.1F, 1.7F, 0.6F, 0.9F, 0.7F, 1.2F, 0.4F, 1.4F, 1.2F, 1.8F},
            {1.4F, 1.9F, 1.4F, 2.1F, 1.3F, 2.0F, 0.5F, 0.8F, 0.6F, 1.1F, 0.3F, 1.2F, 1.4F, 2.2F},
            {1.6F, 2.3F, 1.7F, 2.5F, 1.5F, 2.3F, 0.4F, 0.7F, 0.6F, 1.0F, 0.3F, 1.0F, 1.6F, 2.6F},
            {2.0F, 3.0F, 2.0F, 3.0F, 1.8F, 2.8F, 0.2F, 0.5F, 0.5F, 0.9F, 0.2F, 0.8F, 2.0F, 3.0F}};
    /** 0 = no extra AI, 1 = noboss, 2 = enemies; then free revival potion and guaranteed Dragon Souls. */
    private static final int[] DIFFICULTY_AI = {0, 0, 0, 0, 1, 2, 2, 2, 2, 2};
    private static final boolean[] DIFFICULTY_REVIVE = {true, true, true, true, true, true, true, false, false, false};
    private static final boolean[] DIFFICULTY_SOULS = {true, true, true, true, true, true, true, false, false, false};

    private static void checkChallenge(SRSSettings s, int d, String label, Map<String, Integer> failures) {
        float[] t = DIFFICULTY_TABLE[d];
        float[][] got = {{s.enemyDamageMin, s.enemyDamageMax, s.bossDamageMin, s.bossDamageMax},
                {s.enemyHealthMin, s.enemyHealthMax, s.bossHealthMin, s.bossHealthMax},
                {s.enemyArmorMin, s.enemyArmorMax, s.bossArmorMin, s.bossArmorMax},
                {s.enemyKnockbackMin, s.enemyKnockbackMax, s.bossKnockbackMin, s.bossKnockbackMax},
                {s.weaponDamageMin, s.weaponDamageMax, s.weaponDamageMin, s.weaponDamageMax},
                {s.dropQuantityMin, s.dropQuantityMax, s.dropQuantityMin, s.dropQuantityMax},
                {s.shopPricesMin, s.shopPricesMax, s.shopPricesMin, s.shopPricesMax}};
        for (int g = 0; g < got.length; g++) {
            for (int k = 0; k < 4; k++) {
                float want = t[g * 2 + (k % 2)];
                if (Math.abs(got[g][k] - want) > 0.0001F) {
                    fail(failures, label, new IllegalStateException("grupo " + g + " valor " + k + ": " + got[g][k] + " em vez de " + want));
                }
            }
        }
        boolean on = s.enemyDamage && s.bossDamage && s.enemyHealth && s.bossHealth && s.enemyArmor && s.bossArmor && s.enemyKnockback
                && s.bossKnockback && s.weaponDamage && s.dropQuantities && s.shopPrices == (d != 3);
        if (!on) fail(failures, label, new IllegalStateException("opcao de desafio desligada"));
        if (!"preswap".equals(s.enemyDamageMode) || !"preswap".equals(s.bossDamageMode) || !"preswap".equals(s.enemyHealthMode)
                || !"preswap".equals(s.bossHealthMode) || !"preswap".equals(s.enemyArmorMode) || !"preswap".equals(s.bossArmorMode)
                || !"preswap".equals(s.enemyKnockbackMode) || !"preswap".equals(s.bossKnockbackMode) || !"multiplier".equals(s.weaponDamageMode)) {
            fail(failures, label, new IllegalStateException("modo errado"));
        }
        String aiMode = DIFFICULTY_AI[d] == 1 ? "noboss" : "enemies";
        if (s.extraAI != (DIFFICULTY_AI[d] != 0) || !aiMode.equals(s.extraAIMode) || !s.extraAIList.equals(srs.ai.ExtraAICatalog.DEFAULT_LIST)) {
            fail(failures, label, new IllegalStateException("IA extra errada"));
        }
        if (s.recipesFreeRevivalPotion != DIFFICULTY_REVIVE[d]) fail(failures, label, new IllegalStateException("pocao gratis errada"));
        if (s.dragonSoulsDrops != DIFFICULTY_SOULS[d]) fail(failures, label, new IllegalStateException("almas garantidas erradas"));
    }

    private static void testPresetOnlyChallenge(Map<String, Integer> failures) {
        List<Presets.Preset> list = Presets.difficulties();
        if (list.size() != 10) fail(failures, "pre-only-challenge", new IllegalStateException(list.size() + " dificuldades"));
        for (int d = 0; d < list.size(); d++) {
            Presets.Preset p = list.get(d);
            SRSSettings before = strangeSettings();
            SRSSettings s = strangeSettings();
            Presets.apply(p, s);
            for (java.lang.reflect.Field f : settingFields()) {
                if (Presets.CHALLENGE_FIELDS.contains(f.getName())) continue;
                if (!get(f, before).equals(get(f, s))) fail(failures, "pre-only-challenge", new IllegalStateException(p.id + " mudou " + f.getName()));
            }
            checkChallenge(s, d, "pre-only-challenge " + p.id, failures);
        }
        for (String name : Presets.CHALLENGE_FIELDS) {
            try {
                SRSSettings.class.getField(name);
            } catch (NoSuchFieldException e) {
                fail(failures, "pre-only-challenge", e);
            }
        }
    }

    private static void testPresetChaos(Map<String, Integer> failures) {
        List<Presets.Preset> list = Presets.chaos();
        if (list.size() != 5) fail(failures, "pre-chaos", new IllegalStateException(list.size() + " caos"));
        SRSSettings def = new SRSSettings();
        for (Presets.Preset p : list) {
            SRSSettings before = strangeSettings();
            SRSSettings s = strangeSettings();
            Presets.apply(p, s);
            if (s.seed != before.seed || !s.excludeMobs.equals(before.excludeMobs) || !s.excludeItems.equals(before.excludeItems)
                    || s.spoilerLog != before.spoilerLog) {
                fail(failures, "pre-chaos", new IllegalStateException(p.id + " mudou seed, exclusoes ou spoiler"));
            }
            // the challenge set stays as the player had it, whatever it was
            for (java.lang.reflect.Field f : settingFields()) {
                if (Presets.CHALLENGE_FIELDS.contains(f.getName()) && !get(f, before).equals(get(f, s))) {
                    fail(failures, "pre-chaos", new IllegalStateException(p.id + " mudou o campo de desafio " + f.getName()));
                }
            }
            // after each difficulty first, the chaos leaves that difficulty alone
            for (int d = 0; d < Presets.difficulties().size(); d++) {
                SRSSettings withDiff = strangeSettings();
                Presets.apply(Presets.difficulties().get(d), withDiff);
                SRSSettings after = strangeSettings();
                Presets.apply(Presets.difficulties().get(d), after);
                Presets.apply(p, after);
                checkChallenge(after, d, "pre-chaos " + p.id + " sobre d" + (d + 1), failures);
                for (java.lang.reflect.Field f : settingFields()) {
                    if (Presets.CHALLENGE_FIELDS.contains(f.getName()) && !get(f, withDiff).equals(get(f, after))) {
                        fail(failures, "pre-chaos", new IllegalStateException(p.id + " mudou " + f.getName() + " sobre d" + (d + 1)));
                    }
                }
            }
            // no chaos row writes a challenge field: two inputs that differ only there stay different and equal to their inputs
            SRSSettings lo = strangeSettings();
            lo.enemyDamageMin = 0.3F;
            lo.extraAI = false;
            lo.dragonSoulsDrops = false;
            SRSSettings hi = strangeSettings();
            hi.enemyDamageMin = 2.5F;
            hi.extraAI = true;
            hi.extraAIMode = "enemies";
            hi.dragonSoulsDrops = true;
            SRSSettings loIn = strangeSettings();
            loIn.enemyDamageMin = 0.3F;
            loIn.extraAI = false;
            loIn.dragonSoulsDrops = false;
            SRSSettings hiIn = strangeSettings();
            hiIn.enemyDamageMin = 2.5F;
            hiIn.extraAI = true;
            hiIn.extraAIMode = "enemies";
            hiIn.dragonSoulsDrops = true;
            Presets.apply(p, lo);
            Presets.apply(p, hi);
            for (java.lang.reflect.Field f : settingFields()) {
                if (!Presets.CHALLENGE_FIELDS.contains(f.getName())) {
                    if (!get(f, lo).equals(get(f, hi))) fail(failures, "pre-chaos", new IllegalStateException(p.id + " depende do desafio em " + f.getName()));
                } else if (!get(f, lo).equals(get(f, loIn)) || !get(f, hi).equals(get(f, hiIn))) {
                    fail(failures, "pre-chaos", new IllegalStateException(p.id + " escreveu o campo de desafio " + f.getName()));
                }
            }
            if (lo.enemyDamageMin == hi.enemyDamageMin || lo.extraAI == hi.extraAI) fail(failures, "pre-chaos", new IllegalStateException(p.id + " igualou os desafios"));
            // nothing is left of the strange configuration outside the challenge set: the same preset on the default gives the same thing
            SRSSettings fromDefault = new SRSSettings();
            fromDefault.seed = before.seed;
            fromDefault.excludeMobs = before.excludeMobs;
            fromDefault.excludeItems = before.excludeItems;
            fromDefault.spoilerLog = before.spoilerLog;
            Presets.apply(p, fromDefault);
            for (java.lang.reflect.Field f : settingFields()) {
                if (Presets.CHALLENGE_FIELDS.contains(f.getName())) continue;
                if (!get(f, fromDefault).equals(get(f, s))) fail(failures, "pre-chaos", new IllegalStateException(p.id + " guardou " + f.getName() + " de antes"));
            }
            if ("c2".equals(p.id)) {
                if (!s.sounds || !s.soundRotation) fail(failures, "pre-chaos", new IllegalStateException("c2 sem a randomizacao de sons ligada"));
                if (!s.visuals || !"mobs".equals(s.visualFolders) || !s.funnyBuggedSwap || !s.visualRotation) {
                    fail(failures, "pre-chaos", new IllegalStateException("c2 deve ter so visuals, visualFolders=mobs, funnyBuggedSwap e visualRotation, tem " + s.visualFolders));
                }
                for (java.lang.reflect.Field f : settingFields()) {
                    String n = f.getName();
                    if (Presets.CHALLENGE_FIELDS.contains(n) || n.equals("seed") || n.equals("excludeMobs") || n.equals("excludeItems") || n.equals("spoilerLog")) continue;
                    if (!get(f, def).equals(get(f, s))) fail(failures, "pre-chaos", new IllegalStateException("c2 difere do padrao em " + n));
                }
            }
            if (("c3".equals(p.id) || "c4".equals(p.id) || "c5".equals(p.id)) && !SRSSettings.ALL_VISUAL_FOLDERS.equals(s.visualFolders)) {
                fail(failures, "pre-chaos", new IllegalStateException(p.id + " perdeu as pastas e grupos de visuais"));
            }
            if ("c1".equals(p.id) && (s.visuals || s.sounds || s.recipes || s.translations || s.projectiles || s.worldGen || s.questRewards
                    || !s.bossPool.isEmpty())) {
                fail(failures, "pre-chaos", new IllegalStateException("c1 deixou algo ligado"));
            }
            if ("c5".equals(p.id)) {
                if (!(s.drops && s.recipes && s.visuals && s.translations && s.sounds && s.projectiles && s.worldGen)
                        || !"allbiomes".equals(s.worldGenMode) || !"wordsall".equals(s.translationMode) || !"anyresize".equals(s.visualMode)) {
                    fail(failures, "pre-chaos", new IllegalStateException("c5 nao esta no maximo"));
                }
            }
        }
    }

    private static void testPresetIndependent(Map<String, Integer> failures) {
        for (int d = 0; d < Presets.difficulties().size(); d++) {
            Presets.Preset diff = Presets.difficulties().get(d);
            for (Presets.Preset chaos : Presets.chaos()) {
                SRSSettings a = strangeSettings();
                Presets.apply(diff, a);
                Presets.apply(chaos, a);
                SRSSettings b = strangeSettings();
                Presets.apply(chaos, b);
                Presets.apply(diff, b);
                for (java.lang.reflect.Field f : settingFields()) {
                    if (!get(f, a).equals(get(f, b))) fail(failures, "pre-independent", new IllegalStateException(diff.id + "/" + chaos.id + " depende da ordem em " + f.getName()));
                }
                for (SRSSettings s : new SRSSettings[]{a, b}) {
                    Presets.Preset md = Presets.matchingDifficulty(s);
                    Presets.Preset mc = Presets.matchingChaos(s);
                    if (md == null || !md.id.equals(diff.id) || mc == null || !mc.id.equals(chaos.id)) {
                        fail(failures, "pre-independent", new IllegalStateException(diff.id + "/" + chaos.id + " reconhecido como "
                                + (mc == null ? "null" : mc.id) + "/" + (md == null ? "null" : md.id)));
                    }
                    for (boolean pt : new boolean[]{true, false}) {
                        String want = chaos.name(pt) + " + " + diff.name(pt);
                        if (!Presets.matchName(s, pt).equals(want)) {
                            fail(failures, "pre-independent", new IllegalStateException(Presets.matchName(s, pt) + " em vez de " + want));
                        }
                    }
                }
            }
        }
    }

    /** The limits of the sliders of SRSConfigForm, by field name (the multiplier sliders go 0.1-5.0). */
    private static float[] sliderLimits(String name) {
        if (name.matches("(enemy|boss|villager|critter|animal)(Damage|Health|Armor|Knockback)(Min|Max)")) return new float[]{0.1F, 5.0F};
        if (name.matches("weaponDamage(Min|Max)|shopPrices(Min|Max)|projectileSpeed(Min|Max)|fishing(Bait|Rod)Power(Min|Max)")) return new float[]{0.1F, 5.0F};
        if (name.matches("dropQuantity(Min|Max)|equipmentCritMult(Min|Max)|equipmentDamageMult(Min|Max)|enchantScrolls(Min|Max)")) return new float[]{0.0F, 5.0F};
        if (name.matches("weaponCrit(Min|Max)")) return new float[]{0.0F, 1.0F};
        if (name.equals("equipmentCritBonusMax")) return new float[]{0.0F, 0.5F};
        if (name.equals("randomItemDropChance")) return new float[]{0.005F, 1.0F};
        if (name.equals("recipesShuffleLevel")) return new float[]{0.01F, 1.0F};
        if (name.equals("worldGenDensity")) return new float[]{0.0F, 0.9F};
        return null;
    }

    private static void testPresetLimits(Map<String, Integer> failures) {
        List<Presets.Preset> all = new ArrayList<>(Presets.difficulties());
        all.addAll(Presets.chaos());
        for (Presets.Preset p : all) {
            SRSSettings s = strangeSettings();
            Presets.apply(p, s);
            for (java.lang.reflect.Field f : settingFields()) {
                if (f.getType() != float.class) continue;
                String n = f.getName();
                float v = (Float) get(f, s);
                float[] lim = sliderLimits(n);
                if (lim == null) {
                    fail(failures, "pre-limits", new IllegalStateException("campo decimal sem limite na tabela do teste: " + n));
                    continue;
                }
                if (Float.isNaN(v) || v < lim[0] - 0.0001F || v > lim[1] + 0.0001F) {
                    fail(failures, "pre-limits", new IllegalStateException(p.id + " " + n + "=" + v + " fora de " + lim[0] + "-" + lim[1]));
                }
                if (n.endsWith("Min")) {
                    try {
                        float max = (Float) SRSSettings.class.getField(n.substring(0, n.length() - 3) + "Max").get(s);
                        if (v > max + 0.0001F) fail(failures, "pre-limits", new IllegalStateException(p.id + " " + n + " maior que o maximo"));
                    } catch (Exception e) {
                        fail(failures, "pre-limits", e);
                    }
                }
            }
        }
    }

    private static void testPresetName(Map<String, Integer> failures) {
        for (Presets.Preset p : Presets.difficulties()) {
            SRSSettings s = new SRSSettings();
            Presets.apply(p, s);
            for (boolean pt : new boolean[]{true, false}) {
                String got = Presets.matchName(s, pt);
                // a difficulty on the default keeps the Variation chaos: both names, whatever the difficulty
                String want = Presets.chaos().get(1).name(pt) + " + " + p.name(pt);
                if (!got.equals(want)) fail(failures, "pre-name", new IllegalStateException(p.id + ": " + got + " em vez de " + want));
            }
        }
        for (Presets.Preset p : Presets.chaos()) {
            SRSSettings s = strangeSettings();
            Presets.apply(p, s);
            for (boolean pt : new boolean[]{true, false}) {
                String want = p.name(pt); // the strange settings carry a challenge that no difficulty matches, and a chaos keeps it
                String got = Presets.matchName(s, pt);
                if (!got.equals(want)) fail(failures, "pre-name", new IllegalStateException(p.id + ": " + got + " em vez de " + want));
            }
        }
        SRSSettings s = new SRSSettings();
        Presets.apply(Presets.chaos().get(2), s);
        Presets.apply(Presets.difficulties().get(7), s);
        if (!Presets.matchName(s, true).equals("Desordem + Implac\u00e1vel")) {
            fail(failures, "pre-name", new IllegalStateException("c3 + d8: " + Presets.matchName(s, true)));
        }
        if (!Presets.matchName(s, false).equals("Disorder + Relentless")) {
            fail(failures, "pre-name", new IllegalStateException("c3 + d8 (en): " + Presets.matchName(s, false)));
        }
        // one min changed by a step: no difficulty matches, the untouched rest is still Variation
        SRSSettings c = new SRSSettings();
        Presets.apply(Presets.difficulties().get(4), c);
        c.enemyDamageMin += 0.1F;
        if (!Presets.matchName(c, true).equals("Varia\u00e7\u00e3o") || !Presets.matchName(c, false).equals("Variation")) {
            fail(failures, "pre-name", new IllegalStateException("min alterado: " + Presets.matchName(c, true)));
        }
        // the seed is ignored by a chaos match, a changed list is not
        SRSSettings k = new SRSSettings();
        Presets.apply(Presets.chaos().get(3), k);
        k.seed = 99L;
        if (!Presets.matchName(k, false).equals("Turbulence + Balanced")) {
            fail(failures, "pre-name", new IllegalStateException("seed muda o nome: " + Presets.matchName(k, false)));
        }
        k.soundCategories = "music";
        if (!Presets.matchName(k, false).equals("Balanced")) fail(failures, "pre-name", new IllegalStateException("lista de sons: " + Presets.matchName(k, false)));
        // pre-default: the mod default is Variation + Balanced, with the Dragon Souls guarantee on
        SRSSettings dflt = new SRSSettings();
        Presets.Preset dd = Presets.matchingDifficulty(dflt);
        Presets.Preset dc = Presets.matchingChaos(dflt);
        if (!Presets.matchName(dflt, true).equals("Varia\u00e7\u00e3o + Equilibrado") || !Presets.matchName(dflt, false).equals("Variation + Balanced")
                || dd == null || !"d4".equals(dd.id) || dc == null || !"c2".equals(dc.id) || !dflt.dragonSoulsDrops) {
            fail(failures, "pre-default", new IllegalStateException("padrao: " + Presets.matchName(dflt, true)));
        }
        // noise below the slider step is still the preset
        SRSSettings n = new SRSSettings();
        Presets.apply(Presets.difficulties().get(5), n);
        n.enemyHealthMax += 0.01F;
        if (!Presets.matchName(n, false).equals("Variation + Arduous")) fail(failures, "pre-name", new IllegalStateException("arredondamento: " + Presets.matchName(n, false)));
    }

    private static void testPresetScript(Map<String, Integer> failures) {
        List<Presets.Preset> all = new ArrayList<>(Presets.difficulties());
        all.addAll(Presets.chaos());
        for (Presets.Preset p : all) {
            SRSSettings a = strangeSettings();
            Presets.apply(p, a);
            SRSSettings b = new SRSSettings();
            if (!b.applyScript(a.toScript())) {
                fail(failures, "pre-script", new IllegalStateException(p.id + ": applyScript falhou"));
                continue;
            }
            for (java.lang.reflect.Field f : settingFields()) {
                Object x = get(f, a);
                Object y = get(f, b);
                boolean same = x instanceof Float ? Math.abs((Float) x - (Float) y) < 0.0001F : x.equals(y);
                if (!same) fail(failures, "pre-script", new IllegalStateException(p.id + " " + f.getName() + ": " + x + " viu " + y));
            }
        }
    }

    static void fail(Map<String, Integer> failures, String what, Throwable e) {
        String key = what + ": " + e;
        failures.merge(key, 1, Integer::sum);
        SRS.warn("selftest " + key);
    }

}
