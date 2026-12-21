package net.neoforged.fml.jarcontents;
import java.io.*;
import java.nio.file.Path;
import java.util.Optional;
import java.net.URI;
public interface JarContents extends Closeable {
    Path getPrimaryPath();
    JarResource get(String name);
    Optional<URI> findFile(String name);
    default boolean containsFile(String name) { return get(name) != null; }
    default byte[] readFile(String name)throws IOException{
        try(var input=openFile(name)){return input==null?null:input.readAllBytes();}
    }
    default InputStream openFile(String name) throws IOException {
        var resource = get(name);
        if (resource == null) throw new FileNotFoundException(name);
        return resource.open();
    }
}
