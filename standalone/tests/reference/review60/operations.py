"""Player-visible checks using only the installed author plugins and their public configuration."""
from pathlib import Path
import time
from gameplay import eventually


def configure(plugins):
    settings = {
        ("CommandBlocker","config.yml"): "blocked-commands: [tell]\nblocked-command-message: 'U60 blocked'\n",
        ("EasyChatFilter","words.yml"): "words:\n  - {word: orangecactus, level: TVMA}\n",
        ("MuteChat","config.yml"): "hide:\n  chat: true\n  join-messages: false\n  leave-messages: false\n  death-messages: false\n  advancement-messages: false\nremind-on-join: false\n"
    }
    for (plugin, filename), value in settings.items():
        folder = plugins / plugin
        folder.mkdir(exist_ok=True)
        (folder / filename).write_text(value,"utf8")


def verify(windows):
    sender, recipient = windows
    def chat(text):
        sender.act("qaChat",text=text)
    def lines(client):
        return [s for s in Path(client.log.name).read_text("utf8",errors="replace").splitlines() if "[CHAT]" in s]
    def seen(client,text):
        eventually(lambda:lines(client),lambda log:any(text in s for s in log),18)
    chat("u60public orangecactus")
    seen(recipient,"u60public ###")
    recipient.act("qaCommand",cmd="mutechat on")
    time.sleep(.75)
    chat("u60privatemute")
    seen(sender,"u60privatemute")
    recipient.act("qaCommand",cmd="mutechat off")
    time.sleep(.75)
    sender.act("qaCommand",cmd="tell VolumeB u60privatecmd")
    seen(sender,"U60 blocked")
    chat("u60afteractions")
    seen(recipient,"u60afteractions")
    observed=lines(recipient)
    assert not any("u60privatemute" in s or "u60privatecmd" in s for s in observed)
    return {"filtered":"u60public ###","mutedReceived":False,"blockedPrivateReceived":False,"deliveryBarrier":"u60afteractions"}

