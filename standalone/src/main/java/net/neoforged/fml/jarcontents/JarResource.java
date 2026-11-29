package net.neoforged.fml.jarcontents;
import java.io.*;
import java.nio.charset.*;
public interface JarResource {
    InputStream open() throws IOException;
    default BufferedReader bufferedReader() throws IOException { return bufferedReader(StandardCharsets.UTF_8); }
    default BufferedReader bufferedReader(Charset encoding) throws IOException { return new BufferedReader(new InputStreamReader(open(), encoding)); }
    default byte[] readAllBytes() throws IOException { try (var stream = open()) { return stream.readAllBytes(); } }
    default JarResource retain() { return this; }
}
