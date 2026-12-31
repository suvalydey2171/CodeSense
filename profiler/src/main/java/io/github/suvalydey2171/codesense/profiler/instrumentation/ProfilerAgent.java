package io.github.suvalydey2171.codesense.profiler.instrumentation;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.HashSet;
import java.util.Set;

/** ASM agent that counts taken backward branches and method invocations in one target class. */
public final class ProfilerAgent {
    private ProfilerAgent() { }

    public static void premain(String targetClass, Instrumentation instrumentation) {
        String expectedName = targetClass.replace('.', '/');
        instrumentation.addTransformer(new ClassFileTransformer() {
            @Override
            public byte[] transform(Module module, ClassLoader loader, String className,
                                    Class<?> classBeingRedefined, ProtectionDomain domain,
                                    byte[] originalBytes) {
                if (!expectedName.equals(className)) return null;
                ClassReader reader = new ClassReader(originalBytes);
                ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
                ClassVisitor visitor = new ClassVisitor(Opcodes.ASM9, writer) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String descriptor,
                                                     String signature, String[] exceptions) {
                        MethodVisitor base = super.visitMethod(access, name, descriptor, signature, exceptions);
                        if (base == null) return null;
                        return new MethodVisitor(Opcodes.ASM9, base) {
                            private final Set<Label> visitedLabels = new HashSet<>();

                            @Override
                            public void visitLabel(Label label) {
                                visitedLabels.add(label);
                                super.visitLabel(label);
                            }

                            @Override
                            public void visitMethodInsn(int opcode, String owner, String methodName,
                                                        String methodDescriptor, boolean isInterface) {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, COUNTER, "methodCall", "()V", false);
                                // Duplicate the receiver beneath one category-1 argument.
                                if (owner.startsWith("java/util/") && (opcode == Opcodes.INVOKEVIRTUAL || opcode == Opcodes.INVOKEINTERFACE)
                                        && (methodName.equals("contains") || methodName.equals("get") || methodName.equals("containsKey"))
                                        && (methodDescriptor.startsWith("(Ljava/lang/Object;)") || methodDescriptor.startsWith("(I)"))) {
                                    super.visitInsn(Opcodes.DUP2);
                                    super.visitInsn(Opcodes.POP);
                                    recordReceiver(methodName);
                                } else if (opcode == Opcodes.INVOKESTATIC && methodName.equals("sort")
                                        && (owner.equals("java/util/Arrays") || owner.equals("java/util/Collections"))
                                        && org.objectweb.asm.Type.getArgumentTypes(methodDescriptor).length == 1) {
                                    super.visitInsn(Opcodes.DUP);
                                    recordReceiver("sort");
                                }
                                super.visitMethodInsn(opcode, owner, methodName, methodDescriptor, isInterface);
                            }

                            private void recordReceiver(String operation) {
                                super.visitLdcInsn(operation);
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, COUNTER, "observe",
                                        "(Ljava/lang/Object;Ljava/lang/String;)V", false);
                            }

                            @Override
                            public void visitJumpInsn(int opcode, Label label) {
                                if (!visitedLabels.contains(label)) {
                                    super.visitJumpInsn(opcode, label);
                                    return;
                                }
                                if (opcode == Opcodes.GOTO) {
                                    countBackEdge();
                                    super.visitJumpInsn(opcode, label);
                                    return;
                                }
                                int inverse = inverse(opcode);
                                if (inverse == -1) {
                                    super.visitJumpInsn(opcode, label);
                                    return;
                                }
                                Label skip = new Label();
                                super.visitJumpInsn(inverse, skip);
                                countBackEdge();
                                super.visitJumpInsn(Opcodes.GOTO, label);
                                super.visitLabel(skip);
                            }

                            private void countBackEdge() {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, COUNTER, "loopBackEdge", "()V", false);
                            }
                        };
                    }
                };
                reader.accept(visitor, 0);
                return writer.toByteArray();
            }
        });
    }

    private static final String COUNTER = "io/github/suvalydey2171/codesense/profiler/instrumentation/EventCounter";

    private static int inverse(int opcode) {
        return switch (opcode) {
            case Opcodes.IFEQ -> Opcodes.IFNE;
            case Opcodes.IFNE -> Opcodes.IFEQ;
            case Opcodes.IFLT -> Opcodes.IFGE;
            case Opcodes.IFGE -> Opcodes.IFLT;
            case Opcodes.IFGT -> Opcodes.IFLE;
            case Opcodes.IFLE -> Opcodes.IFGT;
            case Opcodes.IF_ICMPEQ -> Opcodes.IF_ICMPNE;
            case Opcodes.IF_ICMPNE -> Opcodes.IF_ICMPEQ;
            case Opcodes.IF_ICMPLT -> Opcodes.IF_ICMPGE;
            case Opcodes.IF_ICMPGE -> Opcodes.IF_ICMPLT;
            case Opcodes.IF_ICMPGT -> Opcodes.IF_ICMPLE;
            case Opcodes.IF_ICMPLE -> Opcodes.IF_ICMPGT;
            case Opcodes.IF_ACMPEQ -> Opcodes.IF_ACMPNE;
            case Opcodes.IF_ACMPNE -> Opcodes.IF_ACMPEQ;
            case Opcodes.IFNULL -> Opcodes.IFNONNULL;
            case Opcodes.IFNONNULL -> Opcodes.IFNULL;
            default -> -1;
        };
    }
}
