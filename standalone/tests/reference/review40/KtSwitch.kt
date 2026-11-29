package qa.unity40
import org.bukkit.Material
object KtSwitch {
    @JvmStatic fun code(material: Material): Int = when(material) {
        Material.LEGACY_STONE -> 1
        Material.STONE -> 2
        else -> 3
    }
}
