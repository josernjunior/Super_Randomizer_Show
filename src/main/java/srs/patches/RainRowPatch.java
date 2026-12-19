package srs.patches;

import necesse.engine.gameLoop.tickManager.TickManager;
import necesse.engine.modLoader.annotations.ModCustomPatch;
import necesse.engine.modLoader.annotations.ModCustomPatchMethod;
import necesse.gfx.camera.GameCamera;
import necesse.gfx.drawOptions.texture.SharedTextureDrawOptions;
import necesse.gfx.drawables.LevelDrawUtils;
import net.bytebuddy.asm.Advice;
import net.bytebuddy.asm.AsmVisitorWrapper;
import net.bytebuddy.description.field.FieldDescription;
import net.bytebuddy.description.field.FieldList;
import net.bytebuddy.description.method.MethodList;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.matcher.ElementMatchers;
import net.bytebuddy.pool.TypePool;
import srs.random.BiomeSwap;

/**
 * Feature 19, allbiomes: the rain drawn on each block (client) comes from the block's identity. addRainDrawProcesses
 * queues one lambda per row of 16 blocks on LevelDrawUtils' thread pool; the row lambda (BiomeSwap.RAIN_ROW_LAMBDA,
 * captured area, row index, row size, time, camera, rain alpha and draw options, then the TickManager) reads
 * level.getBiome, canRain, getRainTexture and getRainColor per block, so the identity context is opened inside it, on
 * the pool thread that runs it.
 * <p>
 * A {@code @ModMethodPatch} can't reach it: Byte Buddy leaves synthetic methods (lambda bodies) out of the methods it
 * hands to an AsmVisitorWrapper, so the advice matched nothing and the game still logged "transformed". This custom
 * patch hands the advice every declared method of LevelDrawUtils instead; the matcher still picks the one lambda.
 */
@ModCustomPatch(target = LevelDrawUtils.class)
public class RainRowPatch {

    @ModCustomPatchMethod
    public static AsmVisitorWrapper patch(Advice advice) {
        final AsmVisitorWrapper inner = advice.on(ElementMatchers.named(BiomeSwap.RAIN_ROW_LAMBDA).and(ElementMatchers.takesArguments(
                LevelDrawUtils.DrawArea.class, int.class, int.class, long.class, GameCamera.class, float.class,
                SharedTextureDrawOptions.class, TickManager.class)));
        return new AsmVisitorWrapper() {
            @Override
            public int mergeWriter(int flags) {
                return inner.mergeWriter(flags);
            }

            @Override
            public int mergeReader(int flags) {
                return inner.mergeReader(flags);
            }

            @Override
            public ClassVisitor wrap(TypeDescription instrumentedType, ClassVisitor classVisitor, Implementation.Context implementationContext,
                                     TypePool typePool, FieldList<FieldDescription.InDefinedShape> fields, MethodList<?> methods,
                                     int writerFlags, int readerFlags) {
                return inner.wrap(instrumentedType, classVisitor, implementationContext, typePool, fields,
                        instrumentedType.getDeclaredMethods(), writerFlags, readerFlags);
            }
        };
    }

    @Advice.OnMethodEnter
    static boolean onEnter() {
        return BiomeSwap.enterIdentityContext();
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class)
    static void onExit(@Advice.Enter boolean opened) {
        if (opened) BiomeSwap.exitIdentityContext();
    }

}
