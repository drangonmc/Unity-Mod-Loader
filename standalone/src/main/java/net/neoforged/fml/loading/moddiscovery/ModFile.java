package net.neoforged.fml.loading.moddiscovery;
public final class ModFile implements net.neoforged.neoforgespi.locating.IModFile {
    private final ModFileInfo info;
    public ModFile(ModFileInfo info){this.info=info;}
    public java.nio.file.Path getFilePath(){return info.source.getFile().getFilePath();}
    public String getFileName(){return getFilePath().getFileName().toString();}
    public java.nio.file.Path findResource(String... path){return info.source.getFile().findResource(path);}
    public net.neoforged.fml.jarcontents.JarContents getContents() {
        return new net.neoforged.fml.jarcontents.JarContents() {
            public java.nio.file.Path getPrimaryPath() { return getFilePath(); }
            public net.neoforged.fml.jarcontents.JarResource get(String name) {
                var path = findResource(name);
                return java.nio.file.Files.isRegularFile(path) ? () -> java.nio.file.Files.newInputStream(path) : null;
            }
            public java.util.Optional<java.net.URI> findFile(String name) {
                var path = findResource(name);
                return java.nio.file.Files.isRegularFile(path) ? java.util.Optional.of(path.toUri()) : java.util.Optional.empty();
            }
            public void close() {} // The mod container owns the archive filesystem.
        };
    }
    public ModFileInfo getModFileInfo(){return info;}
}
