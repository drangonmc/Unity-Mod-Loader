package qa.review63;
@net.neoforged.fml.common.Mod("graphicsprobe")
public final class GraphicsService implements net.neoforged.neoforgespi.earlywindow.GraphicsBootstrapper {
    public String name(){return "Review graphics";}
    public void bootstrap(String[] args){System.out.println("U63_GRAPHICS_SPI args="+args.length);}
}
