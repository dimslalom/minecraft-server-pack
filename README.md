# Minecraft server pack

A small Fabric server for friends. Players install only Minecraft Java 26.4.1: no mods, no launcher setup.

- **Sleeps when empty.** `launcher/Gatekeeper.java` starts the server when a player joins and stops it after 10 minutes with nobody on.
- **Gives way to games.** While Valorant runs, an empty server stays off. If friends are online it keeps going at low priority.
- **Has a phone.** Shift+F opens it: messages, voice calls, teleport, homes, graves, claims, a map, a wiki of every feature (edit its text in `phone/wiki.txt`) and settings. It opens by itself when you join, to make a password or log in (`/register` and `/login` still work). It works in unmodded Minecraft, except calls, which need Simple Voice Chat on the player's computer.
- **Looks after itself.** It restarts after a crash or freeze, keeps the laptop awake, makes checked backups, and saves the world if the launcher closes.
- **Same mods every time.** `mods.lock.json` pins each mod to an exact file and checksum.

## Set it up on Windows

1. Run `powershell -ExecutionPolicy Bypass -File setup.ps1`. It downloads Java, Fabric and the mods from their official pages and checks every file.
2. Read the [Minecraft EULA](https://aka.ms/MinecraftEULA). If you agree, put `eula=true` in `server/eula.txt`.
3. Double-click `start.bat`, then type `gk start`.
4. When it says RUNNING, type `easywhitelist add YourName` and `easyop YourName`, with exact capitals.

The server listens only on this computer. To let friends in, point a tunnel such as playit.gg at port 25565, never at 25570.

## How friends join

1. Install Minecraft Java Edition and start version 26.4.1.
2. Multiplayer, Add Server, type the address the host gave you.
3. Join. If the server was asleep it says so: join again after about 30 seconds.
4. Accept the texture pack, then open the phone with Shift+F.

A new copy starts with a whitelist and passwords on. For voice calls, also install Fabric, Fabric API and Simple Voice Chat.

## Name, picture and description

Change `server.name` and `server.tagline` in `gatekeeper.properties`, and `server-icon.png` (64x64). Then restart the launcher.

## Voice

Voice uses UDP port 24454. Point a UDP tunnel at it and put the tunnel's address in a file named `private.properties`, as `voice.address=name.at.ply.gg:12345`. That file is never uploaded, and its values win over `gatekeeper.properties`. Players with Simple Voice Chat then connect by themselves.

## Files

| Path | What it is |
|---|---|
| `launcher/`, `gatekeeper.properties`, `start.bat` | The sleep and wake launcher |
| `mods.lock.json` | Every mod, version and checksum |
| `settings/` | Starting settings, copied by `setup.ps1` |
| `phone/` | The phone mod: source, `build.py` and tests |
| `server-icon.png` | Picture in the server list |
| `tests/` | Launcher tests, and a trial that joins as an unmodded player |
| `PLAN.md` | Decisions and what comes next |

The world, player data, passwords, addresses and backups are never part of this repository. Mods belong to their authors and keep their own licences.
