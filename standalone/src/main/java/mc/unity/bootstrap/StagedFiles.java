package mc.unity.bootstrap;
import java.io.IOException;
import java.nio.file.*;

/** Publish an already complete sibling file, including on file systems without atomic moves. */
public final class StagedFiles {
    private StagedFiles() {}
    public static void replace(Path staged, Path target) throws IOException {
        try {
            Files.move(staged,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(staged,target,StandardCopyOption.REPLACE_EXISTING);
        }
    }
    public static void install(Path staged, Path target) throws IOException {
        try { Files.move(staged,target,StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException unsupported) { Files.move(staged,target); }
        catch (AccessDeniedException busy) {
            if(Files.isRegularFile(target) && Files.mismatch(staged,target)==-1)return;
            throw busy;
        }
    }
}
