package com.bslx.XueXiMod.worldinteraction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** 只读土垄注册字节码，确认实体延迟构建且只挂接一次。 */
public final class EarthRidgeRegistrationCheck {
    private static final String RIDGE_TYPE = "com/bslx/XueXiMod/terrain/EarthRidgeTypes";
    private static final String MOD_TYPE = "com/bslx/XueXiMod/XueXiMod";
    private static final String BUILDER = "net/minecraft/world/entity/EntityType$Builder";
    private static final String ENTITY_TYPE = "net/minecraft/world/entity/EntityType";
    private static final String DEFERRED = "net/minecraftforge/registries/DeferredRegister";
    private static final String REGISTRY_OBJECT = "net/minecraftforge/registries/RegistryObject";
    private static final String SUPPLIER_OWNER = "java/util/function/Supplier";
    private static final String BUS = "(Lnet/minecraftforge/eventbus/api/IEventBus;)V";

    private EarthRidgeRegistrationCheck() {
    }

    public static void main(String[] arguments) throws IOException {
        Path classesRoot = arguments.length == 0 || arguments[0].isBlank()
                ? Path.of("build", "classes", "java", "main") : Path.of(arguments[0]);
        ClassNode ridgeType = readClass(classesRoot, RIDGE_TYPE);
        MethodNode classInit = findMethod(ridgeType, "<clinit>", "()V");
        if (classInit == null) {
            throw new AssertionError("缺少静态初始化，无法确认实体构建是否延迟");
        }
        checkClassInit(ridgeType, classInit);
        MethodNode register = findMethod(ridgeType, "register", BUS);
        if (register == null || countCalls(register, DEFERRED, "register", BUS) != 1) {
            throw new AssertionError("EarthRidgeTypes.register 没有把 DeferredRegister 挂到总线");
        }
        int contentHooks = 0;
        int otherHooks = 0;
        for (MethodNode method : readClass(classesRoot, MOD_TYPE).methods) {
            int found = countCalls(method, RIDGE_TYPE, "register", BUS);
            if ("registerContent".equals(method.name) && BUS.equals(method.desc)) {
                contentHooks = found;
            } else {
                otherHooks += found;
            }
        }
        if (contentHooks != 1) {
            throw new AssertionError(contentHooks == 0
                    ? "缺失注册挂接：XueXiMod.registerContent 没有调用 EarthRidgeTypes.register"
                    : "EarthRidgeTypes.register 在 registerContent 中被重复挂接");
        }
        if (otherHooks != 0) {
            throw new AssertionError("EarthRidgeTypes.register 在 XueXiMod 的其他方法中被重复挂接");
        }
        System.out.println("EarthRidgeRegistrationCheck passed");
    }

    private static void checkClassInit(ClassNode ridgeType, MethodNode classInit) {
        boolean registered = false;
        boolean built = false;
        for (AbstractInsnNode instruction : classInit.instructions) {
            if (instruction instanceof MethodInsnNode call) {
                if (BUILDER.equals(call.owner) && "build".equals(call.name)) {
                    throw new AssertionError("静态初始化直接调用 EntityType.Builder.build");
                }
                if (ENTITY_TYPE.equals(call.owner) && "<init>".equals(call.name)) {
                    throw new AssertionError("静态初始化直接构造 EntityType");
                }
                if ("get".equals(call.name)
                        && (REGISTRY_OBJECT.equals(call.owner) || SUPPLIER_OWNER.equals(call.owner))) {
                    throw new AssertionError("静态初始化提前 get");
                }
                if (DEFERRED.equals(call.owner) && "register".equals(call.name)
                        && call.desc.startsWith("(Ljava/lang/String;Ljava/util/function/Supplier;)")) {
                    registered = true;
                }
                continue;
            }
            if (!(instruction instanceof InvokeDynamicInsnNode dynamic)
                    || !dynamic.desc.contains("Ljava/util/function/Supplier;")
                    || dynamic.bsmArgs == null || dynamic.bsmArgs.length < 2
                    || !(dynamic.bsmArgs[1] instanceof Handle handle)
                    || !RIDGE_TYPE.equals(handle.getOwner())) {
                continue;
            }
            MethodNode supplier = findMethod(ridgeType, handle.getName(), handle.getDesc());
            built = built || countCalls(supplier, BUILDER, "build", null) > 0
                    || countCalls(supplier, ENTITY_TYPE, "<init>", null) > 0;
        }
        if (!registered) {
            throw new AssertionError("缺少 DeferredRegister.register 登记");
        }
        if (!built) {
            throw new AssertionError("实体构建未放进延迟注册 Supplier");
        }
    }

    private static int countCalls(MethodNode method, String owner, String name, String descriptor) {
        if (method == null || method.instructions == null) {
            return 0;
        }
        int found = 0;
        for (AbstractInsnNode instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode call && owner.equals(call.owner) && name.equals(call.name)
                    && (descriptor == null || descriptor.equals(call.desc))) {
                found++;
            }
        }
        return found;
    }

    private static MethodNode findMethod(ClassNode type, String name, String descriptor) {
        for (MethodNode method : type.methods) {
            if (name.equals(method.name) && descriptor.equals(method.desc)) {
                return method;
            }
        }
        return null;
    }

    private static ClassNode readClass(Path classesRoot, String internalName) throws IOException {
        Path classFile = classesRoot.resolve(internalName + ".class");
        if (!Files.isRegularFile(classFile)) {
            throw new AssertionError("未找到已编译类: " + classFile);
        }
        ClassNode type = new ClassNode();
        new ClassReader(Files.readAllBytes(classFile)).accept(type, ClassReader.SKIP_FRAMES);
        return type;
    }
}
