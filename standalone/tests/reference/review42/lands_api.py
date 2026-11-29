"""Check the optional Lands bridge against the public developer artifact without starting a paid plugin."""
import hashlib,json,re,subprocess,sys
from pathlib import Path
jar,out=map(Path,sys.argv[1:])
base="me.angeschossen.lands.api."
expected={
    "LandsIntegration": ["of(org.bukkit.plugin.Plugin)", "getWorld(org.bukkit.World)"],
    "land.LandWorld": [
        "hasRoleFlag(org.bukkit.entity.Player, org.bukkit.Location, "+base+"flags.type.RoleFlag, org.bukkit.Material, boolean)",
        "hasRoleFlag(java.util.UUID, org.bukkit.Location, "+base+"flags.type.RoleFlag)"],
    "flags.type.Flags": [base+"flags.type.RoleFlag "+k+";" for k in ("BLOCK_BREAK","BLOCK_PLACE","INTERACT_CONTAINER")]
}
for name,keys in expected.items():
    members=subprocess.check_output(["javap","-p","-classpath",str(jar),base+name],encoding="utf8")
    for key in keys:
        if key not in members:raise ValueError(f"Missing Lands API binding {name}.{key}")
out.write_text(json.dumps(dict(tag="7.25.4",artifact="com.github.angeschossen:LandsAPI:7.25.4",sha256=hashlib.sha256(jar.read_bytes()).hexdigest(),verifiedMembers=expected,livePluginTest=False),indent=2)+"\n","utf8")
