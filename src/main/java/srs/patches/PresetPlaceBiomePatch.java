package srs.patches;

import java.lang.instrument.Instrumentation;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import necesse.engine.world.worldPresets.LevelPresetsRegion;
import necesse.level.maps.Level;
import net.bytebuddy.agent.ByteBuddyAgent;
import net.bytebuddy.agent.builder.AgentBuilder;
import net.bytebuddy.asm.MemberSubstitution;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.matcher.ElementMatchers;
import srs.core.SRS;
import srs.random.BiomeSwap;

/**
 * Feature 19, allbiomes: cave chest rooms and ruins come from the identity. Their place functions are anonymous
 * classes of ChestRoomWorldPreset and CaveRuinsWorldPreset ({@code WorldPresetPlaceFunction.place}), which first call
 * ensureRegionsAreGenerated, then {@code level.getBiome(centre)} and {@code biome.getNew*Preset}, then apply the room.
 * A mod patch annotation can only name a class literal, which an anonymous class has none of, so this is installed by
 * hand (install(), from postInit, only in allbiomes) with the agent the game already installed for mod patches: a
 * Byte Buddy MemberSubstitution rewrites, in the {@code place} method of every {@code ChestRoomWorldPreset$*} and
 * {@code CaveRuinsWorldPreset$*} that implements WorldPresetPlaceFunction (by prefix, so a renumbering after an update
 * still matches), the call {@code Level.getBiome(int, int)} into {@link BiomeSwap#presetBiome}. Nothing else changes:
 * no context is opened, so the nested generation of ensureRegionsAreGenerated, the room's applyToLevel and every
 * other preset (shore tiles under liquid, PresetUtils.addShoreTiles) read the terrain.
 */
public final class PresetPlaceBiomePatch {

    private static final String[] PREFIXES = {
            "necesse.engine.world.worldPresets.ChestRoomWorldPreset$",
            "necesse.engine.world.worldPresets.CaveRuinsWorldPreset$"};

    /** Classes rewritten (self test and log). */
    private static final AtomicInteger TRANSFORMED = new AtomicInteger();

    private static boolean installed;

    private PresetPlaceBiomePatch() {
    }

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        try {
            Instrumentation instrumentation;
            try {
                instrumentation = ByteBuddyAgent.getInstrumentation();
            } catch (IllegalStateException notInstalled) {
                instrumentation = ByteBuddyAgent.install();
            }
            MemberSubstitution substitution = MemberSubstitution.relaxed()
                    .method(ElementMatchers.named("getBiome").and(ElementMatchers.takesArguments(int.class, int.class))
                            .and(ElementMatchers.isDeclaredBy(Level.class)))
                    .replaceWith(BiomeSwap.class.getMethod("presetBiome", Level.class, int.class, int.class));
            new AgentBuilder.Default()
                    .disableClassFormatChanges()
                    .with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                    .with(new AgentBuilder.RedefinitionStrategy.Listener.Adapter() {
                        @Override
                        public Iterable<? extends List<Class<?>>> onError(int index, List<Class<?>> batch, Throwable throwable, List<Class<?>> types) {
                            SRS.warn("mundo: salas de bau/ruinas nao ligadas a identidade: " + throwable);
                            return java.util.Collections.emptyList();
                        }
                    })
                    .with(new AgentBuilder.Listener.Adapter() {
                        @Override
                        public void onTransformation(TypeDescription typeDescription, ClassLoader classLoader, net.bytebuddy.utility.JavaModule module,
                                                     boolean loaded, net.bytebuddy.dynamic.DynamicType dynamicType) {
                            TRANSFORMED.incrementAndGet();
                        }

                        @Override
                        public void onError(String typeName, ClassLoader classLoader, net.bytebuddy.utility.JavaModule module, boolean loaded, Throwable throwable) {
                            SRS.warn("mundo: salas de bau/ruinas nao ligadas a identidade em " + typeName + ": " + throwable);
                        }
                    })
                    .type(ElementMatchers.<TypeDescription>nameStartsWith(PREFIXES[0]).or(ElementMatchers.<TypeDescription>nameStartsWith(PREFIXES[1]))
                            .and(ElementMatchers.isSubTypeOf(LevelPresetsRegion.WorldPresetPlaceFunction.class)))
                    .transform((builder, type, classLoader, module) -> builder.visit(substitution.on(ElementMatchers.named("place")
                            .and(ElementMatchers.takesArguments(3)))))
                    .installOn(instrumentation);
            // the place classes load lazily, when the first cave preset is planned; load them now so the rewrite is
            // in place (and counted) from the start
            for (String prefix : PREFIXES) {
                for (int i = 1; i <= 16; i++) {
                    try {
                        Class.forName(prefix + i);
                    } catch (ClassNotFoundException end) {
                        break;
                    }
                }
            }
            if (TRANSFORMED.get() == 0) {
                SRS.warn("mundo: nenhuma classe de sala de bau/ruina foi reescrita; o jogo mudou? As salas seguem o terreno");
            }
            SRS.log("mundo: salas de bau e ruinas das cavernas ligadas a identidade (" + TRANSFORMED.get() + " classes)");
        } catch (Throwable t) {
            SRS.warn("mundo: salas de bau/ruinas nao ligadas a identidade: " + t);
        }
    }

    /** Place function classes rewritten so far (self test). */
    public static int transformed() {
        return TRANSFORMED.get();
    }

}
