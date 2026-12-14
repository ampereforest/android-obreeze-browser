import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.jf.dexlib2.DexFileFactory;
import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.iface.MethodImplementation;
import org.jf.dexlib2.iface.debug.DebugItem;
import org.jf.dexlib2.rewriter.DexRewriter;
import org.jf.dexlib2.rewriter.MethodImplementationRewriter;
import org.jf.dexlib2.rewriter.Rewriter;
import org.jf.dexlib2.rewriter.RewriterModule;
import org.jf.dexlib2.rewriter.Rewriters;
import org.jf.dexlib2.writer.io.FileDataStore;
import org.jf.dexlib2.writer.pool.DexPool;

/**
 * Surgical DEX class stripper using dexlib2:
 * Removes classes present in exclude.dex from base.dex and strips synthetic R8 debug items
 * (which otherwise trigger a dexlib2 DebugWriter line-delta explosion from ~10 MB -> 216 MB!)
 * so classes*.dex stay compact (~13 MB total) and zero-copy mmap-able by ART at cold start.
 */
public final class DexReplaceClasses {
    public static void main(String[] args) throws Exception {
        if (args.length != 3) {
            System.err.println("Usage: DexReplaceClasses <base.dex> <exclude.dex> <out.dex>");
            System.exit(2);
        }
        Opcodes opcodes = Opcodes.forApi(29);
        DexBackedDexFile base = DexFileFactory.loadDexFile(new File(args[0]), opcodes);
        DexBackedDexFile excl = DexFileFactory.loadDexFile(new File(args[1]), opcodes);

        Set<String> dropTypes = new HashSet<>();
        for (ClassDef cd : excl.getClasses()) {
            dropTypes.add(cd.getType());
        }

        // Strip DebugItems during rewrite to avoid dexlib2's R8 synthetic line-number bloat
        // (206+ MB of bogus DBG_ADVANCE_LINE opcodes in classes.dex).
        DexRewriter stripDebug = new DexRewriter(new RewriterModule() {
            @Override
            public Rewriter<MethodImplementation> getMethodImplementationRewriter(Rewriters rewriters) {
                return new MethodImplementationRewriter(rewriters) {
                    @Override
                    public MethodImplementation rewrite(MethodImplementation value) {
                        return new RewrittenMethodImplementation(value) {
                            @Override
                            public Iterable<? extends DebugItem> getDebugItems() {
                                return Collections.emptyList();
                            }
                        };
                    }
                };
            }
        });

        DexPool pool = new DexPool(base.getOpcodes());
        int removed = 0;
        int kept = 0;
        for (ClassDef cd : base.getClasses()) {
            if (dropTypes.contains(cd.getType())) {
                removed++;
            } else {
                pool.internClass(stripDebug.getClassDefRewriter().rewrite(cd));
                kept++;
            }
        }

        File outFile = new File(args[2]);
        if (outFile.exists()) outFile.delete();
        pool.writeTo(new FileDataStore(outFile));
        System.out.println("DexStripClasses: kept=" + kept + " moved_to_classes3=" + removed
                + " out_bytes=" + outFile.length() + " -> " + args[2]);
    }
}
