package srs.ai;

import necesse.engine.modifiers.ModifierValue;
import necesse.engine.registries.BuffRegistry;
import necesse.entity.mobs.buffs.ActiveBuff;
import necesse.entity.mobs.buffs.BuffEventSubscriber;
import necesse.entity.mobs.buffs.BuffModifiers;
import necesse.entity.mobs.buffs.staticBuffs.Buff;
import necesse.gfx.gameTexture.GameTexture;

/**
 * 1.3 - Extra AIs: hidden buffs for effects no vanilla buff has at the right value. Registered in {@code init} on
 * server and client whatever the settings (like {@code ArenaBossGuard}), so both sides know them; not saved, no icon.
 */
public final class ExtraAIBuffs {

    /** Hyperactive: +50% speed. */
    public static Buff HASTE;
    /** Last Gasp: +40% speed. */
    public static Buff LAST_GASP;
    /** Runaway Bull's charge (task 5): +200% speed. */
    public static Buff DASH;
    /** War Cry (task 4): +30% speed. */
    public static Buff WAR_CRY;
    /** Shy Ghost: invisible and untargetable. */
    public static Buff SHY;

    private ExtraAIBuffs() {
    }

    public static void register() {
        HASTE = BuffRegistry.registerBuff("srsaihaste", new HiddenBuff(new ModifierValue<Float>(BuffModifiers.SPEED, 0.5F)));
        LAST_GASP = BuffRegistry.registerBuff("srsailastgasp", new HiddenBuff(new ModifierValue<Float>(BuffModifiers.SPEED, 0.4F)));
        DASH = BuffRegistry.registerBuff("srsaidash", new HiddenBuff(new ModifierValue<Float>(BuffModifiers.SPEED, 2.0F)));
        WAR_CRY = BuffRegistry.registerBuff("srsaiwarcry", new HiddenBuff(new ModifierValue<Float>(BuffModifiers.SPEED, 0.3F)));
        SHY = BuffRegistry.registerBuff("srsaishy", new HiddenBuff(new ModifierValue<Boolean>(BuffModifiers.INVISIBILITY, true),
                new ModifierValue<Boolean>(BuffModifiers.UNTARGETABLE, true)));
    }

    static final class HiddenBuff extends Buff {

        private final ModifierValue<?>[] modifiers;

        HiddenBuff(ModifierValue<?>... modifiers) {
            this.modifiers = modifiers;
            this.isVisible = false;
            this.shouldSave = false;
            this.canCancel = false;
        }

        @Override
        public void init(ActiveBuff buff, BuffEventSubscriber eventSubscriber) {
            for (ModifierValue<?> modifier : modifiers) modifier.apply(buff);
        }

        @Override
        public void loadTextures() {
            this.iconTexture = GameTexture.fromFile("buffs/unknown");
        }
    }
}
