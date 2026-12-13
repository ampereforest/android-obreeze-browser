import java.io.File;
import java.util.HashSet;
import java.util.Set;
import org.jf.dexlib2.DexFileFactory;
import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.writer.io.FileDataStore;
import org.jf.dexlib2.writer.pool.DexPool;

/**
 * Surgical DEX class stripper using dexlib2:
 * Removes classes present in exclude.dex from base.dex and writes out.dex in ~1s
 * so patched classes can live cleanly in classes3.dex without ever exceeding the 65535 method_id limit.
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

        DexPool pool = new DexPool(base.getOpcodes());
        int removed = 0;
        int kept = 0;
        for (ClassDef cd : base.getClasses()) {
            if (dropTypes.contains(cd.getType())) {
                removed++;
            } else {
                pool.internClass(cd);
                kept++;
            }
        }

        File outFile = new File(args[2]);
        if (outFile.exists()) outFile.delete();
        pool.writeTo(new FileDataStore(outFile));
        System.out.println("DexStripClasses: kept=" + kept + " moved_to_classes3=" + removed + " -> " + args[2]);
    }
}
