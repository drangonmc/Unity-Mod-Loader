package qa.unity52;
import de.maxhenkel.voicechat.api.*;
@ForgeVoicechatPlugin
public class VoicePlugin implements VoicechatPlugin {
    public String getPluginId(){return "unity52scan";}
    public void initialize(VoicechatApi api){System.out.println("U52 VOICE author initialized "+getPluginId());}
}
