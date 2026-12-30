package dev.gkissel.forgeweave.fabric.platform;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ClassInfo;
import org.spongepowered.asm.service.MixinService;

/**
 * Puts the methods Forgeweave adds to the game's classes into those classes themselves. The class tweaker
 * only makes them inherit an interface with default methods, and when another mod does the same with a method
 * of the same name and shape, the game crashes on the first call because it cannot choose between the two. A
 * method in the class itself settles that. Each one passes the call on to the interface. A name of our own needs none.
 */
public final class AddedMethods implements IMixinConfigPlugin {
    private static final String OURS = "dev/gkissel/forgeweave/fabric/";

    @Override
    public void postApply(String targetClassName, ClassNode target, String mixinClassName, IMixinInfo mixinInfo) {
        for (String name : List.copyOf(target.interfaces)) {
            if (name.startsWith(OURS)) {
                for (MethodNode method : read(name).methods) {
                    if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC)) == 0
                            && !method.name.startsWith("forgeweave$")
                            && target.methods.stream().noneMatch(own -> own.name.equals(method.name) && own.desc.equals(method.desc))
                            && !inherits(target, method)) {
                        target.methods.add(passOn(name, method));
                    }
                }
            }
        }
    }

    /** Whether a superclass has the method, which wins over an interface's and has to go on doing so. */
    private static boolean inherits(ClassNode target, MethodNode method) {
        ClassInfo parent = ClassInfo.forName(target.superName);
        return parent != null && parent.findMethodInHierarchy(method.name, method.desc, ClassInfo.SearchType.ALL_CLASSES,
                ClassInfo.Traversal.NONE) != null;
    }

    private static ClassNode read(String name) {
        try {
            return MixinService.getService().getBytecodeProvider().getClassNode(name.replace('/', '.'), false);
        } catch (IOException | ClassNotFoundException missing) {
            throw new IllegalStateException("Cannot read " + name, missing);
        }
    }

    private static MethodNode passOn(String owner, MethodNode method) {
        MethodNode own = new MethodNode(Opcodes.ACC_PUBLIC, method.name, method.desc, method.signature,
                method.exceptions.toArray(String[]::new));
        own.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int slot = 1;
        for (Type argument : Type.getArgumentTypes(method.desc)) {
            own.instructions.add(new VarInsnNode(argument.getOpcode(Opcodes.ILOAD), slot));
            slot += argument.getSize();
        }
        own.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, owner, method.name, method.desc, true));
        Type result = Type.getReturnType(method.desc);
        own.instructions.add(new InsnNode(result.getOpcode(Opcodes.IRETURN)));
        own.maxLocals = slot;
        own.maxStack = Math.max(slot, result.getSize());
        return own;
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return new ArrayList<>();
    }

    @Override
    public void preApply(String targetClassName, ClassNode target, String mixinClassName, IMixinInfo mixinInfo) {}
}
