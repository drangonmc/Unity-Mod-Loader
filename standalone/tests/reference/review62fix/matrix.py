"""Use explicit vanilla command owners for setup and keep the inherited gameplay assertions."""
import runpy
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE.parents[1]), str(HERE.parent / "contracts62")]
import acceptance

class MatrixServer(acceptance.Server):
    def send(self, command, pattern=None, timeout=60):
        if command.split(" ", 1)[0] in {"tp", "clear", "gamemode", "item"}:
            command = "minecraft:" + command
        return super().send(command, pattern, timeout)

if __name__ == "__main__":
    acceptance.Server = MatrixServer
    runpy.run_path(str(HERE.parent / "contracts62/mixed.py"), run_name="__main__")
