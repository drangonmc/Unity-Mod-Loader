package net.minecraftforge.fml;
import java.util.function.*;
public interface IExtensionPoint<T extends Record> {
    record DisplayTest(Supplier<String> suppliedVersion,BiPredicate<String,Boolean> remoteVersionTest) implements IExtensionPoint<DisplayTest>{
        public static final String IGNORESERVERONLY="SERVER_ONLY";
        public static final Supplier<DisplayTest> IGNORE_SERVER_VERSION=()->new DisplayTest(IGNORESERVERONLY,(version,server)->true);
        public static final Supplier<DisplayTest> IGNORE_ALL_VERSION=()->new DisplayTest("",(version,server)->true);
        public DisplayTest(String version,BiPredicate<String,Boolean> check){this(()->version,check);}
    }
}
