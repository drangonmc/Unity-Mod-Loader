package net.minecraftforge.registries;
import java.util.Objects;
import net.minecraft.resources.*;
public class RegistryBuilder<T> {
    private Identifier name;
    public RegistryBuilder<T> setName(Identifier name){this.name=Objects.requireNonNull(name);return this;}
    public Identifier getName(){return name;}
    IForgeRegistry<T> build(){
        var registry=mc.unity.core.ExtraRegistries.<T>create(ResourceKey.createRegistryKey(Objects.requireNonNull(name,"Registry name")));
        return new ForgeRegistries.View<>(registry);
    }
}
