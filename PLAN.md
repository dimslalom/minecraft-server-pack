# Minecraft server project plan

**Goal:** friends install only Minecraft, type one address and play. The mods feel like one system, and Valorant gets the laptop's power when nobody is on the server.

## Decisions

| Topic | Decision | Why |
|---|---|---|
| Edition | Java, Minecraft 26.4.1, locked | Newest version, and the launcher's default |
| Mod loader | Fabric 0.20.1, Java 25 (private copy in `runtime/`) | Light, with many server-only mods |
| Accounts | Offline mode (`online-mode=false`) | Requested |
| Login safety | EasyAuth passwords + name whitelist | In offline mode anyone can type any name, including the owner's |
| EasyAuth sessions | Off | Players arriving through playit can look like they share one IP address, so "remember my IP" could log one person in as another |
| Start and stop | Own launcher, `launcher/Gatekeeper.java` | lazymc's last release was March 2024 and it has no Valorant rule |
| Public address | playit.gg, free plan first | No router changes. Pay for a region only if ping is bad |
| Backups | Zip after the server stops, at most every 6 hours, newest 10 kept | The files are not changing at that moment |

## Daily use

- Start: double-click `start.bat` and keep the window open. Type commands in that window.
- Add a friend: type `gk start`, wait for RUNNING, then `easywhitelist add TheirName`, with exact capitals. Do not use `whitelist add`; it saves the name in lowercase and locks them out.
- Remove a friend: `easywhitelist remove TheirName`. Make yourself admin: `easyop YourName`.
- Launcher commands: `gk status`, `gk start`, `gk stop`.
- The public address is in `PRIVATE.md`, which is never uploaded. The real server runs on internal port 25570; never point a tunnel at it, because that skips the launcher.
- Restore a backup: close the launcher, move `server/world` somewhere safe, then unzip the backup into `server/`.

## Content mods added 30 December 2026

Incendium, Nullscape, Farmer's Delight, Friends & Foes, PolyDecorations, PolyFactory, Server Backpacks, Just Mob Heads, Image2Map, Gone Fishing, Enchantments Encore.

- Textures arrive as one resource pack (about 12 MB) from the server's own address. Players must accept it.
- playit blocks web downloads on Minecraft tunnels, so the pack goes out through Tailscale Funnel, texture folder only. Tailscale must stay running. Tested 30 December: 12 of 12 public downloads finished in about 4 s.
- An earlier note blamed Funnel for slow downloads. The real cause was our launcher: its relay froze for any player slower than the server. Fixed, with a test in `tests/launcher_tests.py`.
- Friends & Foes artwork is CC BY-NC-ND, and our pack holds modified copies, so that pack may not be published with it.
- Roguelike Dungeons was rejected: it refuses players who do not have Fabric installed.
- Undo: restore `backups/before-fun-mods-*.zip`, which includes the old world, settings and mods.
- Test every new mod with an unmodded join before adding it, whatever its listing says.

## Phone, voice and look (30 December 2026)

- The phone (`phone/`) has messages, calls, teleport, homes, graves, claims, map, settings and admin.
- Calls are voice only. Without Simple Voice Chat the Calls app is switched off and explains how to get it. Browser voice was offered and declined.
- The voice mod connects by itself: address from `voice.address`, request allowed before login (`settings/EasyAuth/extended.conf`). Nobody can talk or listen until logged in.
- Friends reach voice through a playit **UDP** tunnel to 127.0.0.1:24454, created 30 December 2026. Its address is `voice.address` in `private.properties`, which is never uploaded.
- The phone opens by itself on joining, to register or log in. EasyAuth still checks the password and counts the tries (3). `LoginPacketMixin` lets taps through before login for that page only. Players get 3 minutes, and closing the page brings it back.
- **Open for now (user's choice, 30 December 2026):** no whitelist, and no password except for admins. Live on the real server since then. Changes: `white-list=false` and `enforce-whitelist=false` in `server.properties`, `whitelist.check=false` in `private.properties`, and in EasyAuth's `extended.conf` `skip-all-auth-checks=true` and `skip-all-auth-checks-not-for-registered-players=false`. Keep `skip-all-auth-checks-not-for-operators=true`: without it anyone could join under the owner's name and be admin.
- Name, description and icon come from `gatekeeper.properties` and `server-icon.png`, also while asleep.
- HuskHomes crashed the shutdown, before saving, if a player was online. The phone mod logs players out first.
- Live on the real server since 30 December 2026. To update it: stop the launcher, copy `phone/phone.jar` to `server/mods`, start the launcher.
- Undo: stop the launcher, then restore `backups/before-phone-20261230-035048.zip` (world, settings and mods from just before).

## Launcher rules

1. Server off: a whitelisted player joining starts it. Strangers and status checks do not.
2. Empty for 10 minutes: save and stop.
3. Valorant opens, nobody online: stop after 1 minute, and stay off until Valorant closes.
4. Valorant opens, friends online: keep running at low priority on the efficiency cores. Stop 1 minute after the last one leaves.

## Stages

### 1. Base server
- Done when: a normal Minecraft client from outside this network can wake the server, register, log in and play; the Valorant rule works; and a backup has been restored once as a test.
- Owner's steps: accept the EULA, create the playit account, choose the whitelist names.

### 2. Core mod
- Real windows instead of typed commands, using Minecraft's built-in dialogs, so players install nothing.
- Login window: opens on joining, with a password box. EasyAuth still checks the password. The box shows what is typed, so warn people who stream.
- **Phone:** the menu looks like a phone and opens with a key or `/phone`. Apps: Homes, Teleport, Graves, Claims, Messages, Calls, Map, Wiki (text in `phone/wiki.txt`) and Settings, which holds Admin for the owner.
- Messages: private chats with history, also for friends who are offline.
- Calls: ringing with Answer and Decline, then a private text chat or a teleport offer. See voice calls below for real voice.
- Voice calls (optional): Simple Voice Chat gives proximity voice, plus groups that work at any distance. Its add-on interface lets another mod create a group and put players in it, so Call can start a 1-to-1 or group call.
  - Only friends who want voice install Fabric and that mod. Everyone else can still play, and gets text calls.
  - Voice uses its own UDP port (24454), so playit needs a second tunnel. Test that the free plan carries it, and that voice survives the server sleeping and waking.
  - The 26.4.1 build is a beta (2.6.28).
- First test: how much phone artwork a dialog can show. Fall back to a chest-style screen with custom artwork if it is too little.
- One config file.
- First task: check what each mod lets other mods control (HuskHomes, GOML, Universal Graves, EasyAuth, Ledger). Promise only what that supports.

### 3. Integration
- Veinminer and FallingTree respect claims, graves appear in the menu, and messages share one style.
- Add Universal Shops and PolyDecorations here, with one combined resource pack.

### 4. Progression
- One currency, levels and quests. Exploration rewards that unlock homes and claim size.
- PolyFactory joins here if performance allows. Needs balancing by real players.

### 5. Release tools
- Automatic start-up and feature tests, one-step update, one-step rollback.

## Known risks

| Risk | Handling |
|---|---|
| HuskHomes for 26.4.1 is an alpha build | Test homes and teleports first; replace it if unstable |
| A Minecraft update changes what friends' launchers open | Friends choose 26.4.1 in the launcher until every mod is ready |
| Free playit routing may be slow for some countries | Measure ping per friend before paying |
| Terralith and Structory shape the world | They stay installed for the life of the world |
| Somebody registers a friend's name first | Whitelist a name only when that friend is ready to join |
