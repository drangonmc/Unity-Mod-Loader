package witness.kt

import net.neoforged.fml.ModLoadingContext
import net.neoforged.fml.common.Mod

@Mod("kotlinwitness")
object KotlinTarget {
    init {
        val info = ModLoadingContext.get().activeContainer.modInfo
        check(info.modId == "kotlinwitness")
        check(info.loader.name() == "kotlinforforge")
        check(KotlinTarget::class.java.module.name == info.owningFile.file.id)
        ModLoadingContext.get().activeContainer.eventBus!!.addListener(net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent::class.java) { _ ->
            println("KOTLIN SETUP received")
        }
        println("KOTLIN OBJECT constructed with " + info.loader.javaClass.name + " in " + KotlinTarget::class.java.module.name)
    }
}
