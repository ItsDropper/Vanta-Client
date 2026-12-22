import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** CI-only: verifies every mixin selector against the real game jar. Usage: jar classesDir... */
public class MixinCheck {
    static JarFile game;
    static final Map<String, ClassNode> cache = new HashMap<>();
    static int problems, checked;

    static ClassNode gameClass(String name) throws IOException {
        if (cache.containsKey(name)) return cache.get(name);
        JarEntry e = game.getJarEntry(name + ".class");
        ClassNode n = null;
        if (e != null) try (InputStream in = game.getInputStream(e)) {
            n = new ClassNode();
            new ClassReader(in).accept(n, 0);
        }
        cache.put(name, n);
        return n;
    }

    static Map<String, Object> values(AnnotationNode a) {
        Map<String, Object> m = new HashMap<>();
        if (a.values != null) for (int i = 0; i < a.values.size(); i += 2) m.put((String) a.values.get(i), a.values.get(i + 1));
        return m;
    }

    static List<AnnotationNode> annos(List<AnnotationNode> a, List<AnnotationNode> b) {
        List<AnnotationNode> out = new ArrayList<>();
        if (a != null) out.addAll(a);
        if (b != null) out.addAll(b);
        return out;
    }

    static List<Object> list(Object o) {
        if (o == null) return List.of();
        if (o instanceof List<?> l) return new ArrayList<>(l);
        return List.of(o);
    }

    static void fail(String mixin, String msg) {
        problems++;
        System.out.println("PROBLEM " + mixin.substring(mixin.lastIndexOf('/') + 1) + ": " + msg);
    }

    static List<MethodNode> select(ClassNode t, String selector) {
        String s = selector.startsWith("L") && selector.contains(";") && selector.indexOf(';') < selector.indexOf('(') + 1
                ? selector.substring(selector.indexOf(';') + 1) : selector;
        int p = s.indexOf('(');
        String name = p < 0 ? s : s.substring(0, p);
        String desc = p < 0 ? null : s.substring(p);
        boolean any = name.endsWith("*");
        if (any) name = name.substring(0, name.length() - 1);
        List<MethodNode> out = new ArrayList<>();
        for (MethodNode m : t.methods) {
            if ((any ? m.name.startsWith(name) : m.name.equals(name)) && (desc == null || m.desc.equals(desc))) out.add(m);
        }
        return out;
    }

    static boolean atMatches(MethodNode m, String kind, String target) {
        if (target == null) return true;
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode mi && (kind.startsWith("INVOKE") || kind.equals("NEW"))) {
                String full = "L" + mi.owner + ";" + mi.name + mi.desc;
                if (full.equals(target) || (!target.contains("(") && (mi.name.equals(target) || full.startsWith(target + "(")))) return true;
                if (kind.equals("NEW") && mi.name.equals("<init>")
                        && (target.equals(mi.owner) || target.equals("L" + mi.owner + ";"))) return true;
            }
            if (i instanceof FieldInsnNode fi && kind.equals("FIELD")) {
                String full = "L" + fi.owner + ";" + fi.name + ":" + fi.desc;
                if (full.equals(target) || full.startsWith(target + ":") || fi.name.equals(target)) return true;
            }
            if (i instanceof TypeInsnNode ti && kind.equals("NEW") && ti.getOpcode() == Opcodes.NEW
                    && (target.equals(ti.desc) || target.equals("L" + ti.desc + ";"))) return true;
        }
        return false;
    }

    static boolean hasMember(ClassNode t, String name, String desc, boolean field) throws IOException {
        for (ClassNode c = t; c != null; c = c.superName == null ? null : gameClass(c.superName)) {
            if (field) {
                for (FieldNode f : c.fields) if (f.name.equals(name) && (desc == null || f.desc.equals(desc))) return true;
            } else {
                for (MethodNode m : c.methods) if (m.name.equals(name) && (desc == null || m.desc.equals(desc))) return true;
            }
        }
        return false;
    }

    static void check(ClassNode mixin) throws IOException {
        Map<String, Object> target = null;
        for (AnnotationNode a : annos(mixin.visibleAnnotations, mixin.invisibleAnnotations))
            if (a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")) target = values(a);
        if (target == null) return;
        List<String> names = new ArrayList<>();
        for (Object o : list(target.get("value"))) names.add(((Type) o).getInternalName());
        for (Object o : list(target.get("targets"))) names.add(((String) o).replace('.', '/'));
        for (String name : names) {
            ClassNode t = gameClass(name);
            if (t == null) {
                if (name.startsWith("net/minecraft/") || name.startsWith("com/mojang/")) fail(mixin.name, "target class gone: " + name);
                continue;
            }
            checked++;
            for (FieldNode f : mixin.fields)
                for (AnnotationNode a : annos(f.visibleAnnotations, f.invisibleAnnotations))
                    if (a.desc.endsWith("/Shadow;") && !hasMember(t, f.name, f.desc, true))
                        fail(mixin.name, "@Shadow field missing " + f.name + " " + f.desc + " in " + name);
            for (MethodNode h : mixin.methods) {
                for (AnnotationNode a : annos(h.visibleAnnotations, h.invisibleAnnotations)) {
                    Map<String, Object> v = values(a);
                    String kind = a.desc.substring(a.desc.lastIndexOf('/') + 1, a.desc.length() - 1);
                    if (kind.equals("Shadow")) {
                        if (!hasMember(t, h.name, h.desc, false)) fail(mixin.name, "@Shadow method missing " + h.name + h.desc);
                    } else if (kind.equals("Accessor") || kind.equals("Invoker")) {
                        String n = (String) v.get("value");
                        if (n == null || n.isEmpty()) {
                            String raw = h.name.replaceFirst("^.*?\\$", "").replaceFirst("^(get|set|is|invoke|call|create|new)", "");
                            n = Character.toLowerCase(raw.charAt(0)) + raw.substring(1);
                        }
                        if (kind.equals("Accessor")) {
                            Type[] args = Type.getArgumentTypes(h.desc);
                            String d = args.length == 1 ? args[0].getDescriptor() : Type.getReturnType(h.desc).getDescriptor();
                            if (!hasMember(t, n, d, true)) fail(mixin.name, "@Accessor field missing " + n + " " + d);
                        } else if (!n.equals("<init>") && select(t, n).isEmpty() && !hasMember(t, n.split("\\(")[0], null, false)) {
                            fail(mixin.name, "@Invoker method missing " + n);
                        }
                    } else if (v.containsKey("method")) {
                        for (Object sel : list(v.get("method"))) {
                            List<MethodNode> found = select(t, (String) sel);
                            if (found.isEmpty()) {
                                fail(mixin.name, "@" + kind + " method not found: " + sel + " in " + name);
                                continue;
                            }
                            for (Object atObj : list(v.get("at"))) {
                                Map<String, Object> at = values((AnnotationNode) atObj);
                                String where = (String) at.get("value"), tg = (String) at.get("target");
                                if (tg != null && found.stream().noneMatch(m -> atMatches(m, where, tg)))
                                    fail(mixin.name, "@" + kind + " " + sel + ": no " + where + " " + tg);
                            }
                            if (kind.equals("Inject")) {
                                Type[] args = Type.getArgumentTypes(h.desc);
                                int ci = -1;
                                for (int i = 0; i < args.length; i++)
                                    if (args[i].getClassName().contains(".callback.CallbackInfo")) { ci = i; break; }
                                if (ci > 0) {
                                    boolean ok = found.stream().anyMatch(m -> {
                                        Type[] want = Type.getArgumentTypes(m.desc);
                                        return want.length >= args.length - (args.length - args.length) && want.length == countBefore(args)
                                                && Arrays.equals(want, Arrays.copyOf(args, countBefore(args)));
                                    });
                                    if (!ok) fail(mixin.name, "@Inject " + sel + ": handler args " + h.desc + " vs target " + found.get(0).desc);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    static int countBefore(Type[] args) {
        for (int i = 0; i < args.length; i++) if (args[i].getClassName().contains(".callback.CallbackInfo")) return i;
        return args.length;
    }

    public static void main(String[] argv) throws IOException {
        game = new JarFile(argv[0]);
        for (int i = 1; i < argv.length; i++) {
            Path root = Path.of(argv[i]);
            if (!Files.isDirectory(root)) continue;
            try (var walk = Files.walk(root)) {
                for (Path p : walk.filter(f -> f.toString().endsWith(".class")).sorted().toList()) {
                    ClassNode n = new ClassNode();
                    new ClassReader(Files.readAllBytes(p)).accept(n, 0);
                    check(n);
                }
            }
        }
        System.out.println("checked " + checked + " mixin targets, " + problems + " problems");
    }
}
