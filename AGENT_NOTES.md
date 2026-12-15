# Agent notes

Last updated: 2026-12-15

## Goal

Make the touch port's SA-MP client behave like the official AG-SAMP client on
`185.112.33.99:7777` (`Agsa.Arsacia.ir`): no "unsupported version" warning,
account/stat loading, remote players/vehicles, and spawn/teleport after login.

## What the capture proved

- Capture: `/sdcard/Download/PCAPdroid/PCAPdroid_12_Dec_12_55_44.pcap`
  (94,110 bytes, 1145 packets). Parser: `/tmp/opencode/pcap_ag.py`;
  output: `/tmp/opencode/pcap_official2.out`.
- The official client's join RPC 25 is byte-identical to the port/probe:
  protocol 4057, name `axios`, token 0x7cf4c396, key
  `AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA934`, version `0.3.7-R2`.
  So the warning is not caused by the join version or key.
- Official client-check replies (C>S RPC 103):
  `04 80 30 00 00 00` and `04 80 10 00 00 00`.
- Server check to the probe/port was raw
  `14 67 e4 84 80 30 00 00 00 30 00 30 00`; the useful response is
  type `4` with address `0x3080` / `0x1080` and result `0`.
- The port's old reply echoed `48 00 03 ...` (the parse is bit-shifted), so it
  now writes type `4` and `(address << 12) | 0x80`.
- The probe with the corrected check still warns ~10 s after joining because it
  never retries spawn after login. The port now does retry; this is the main
  remaining thing to verify on-device.

## Spawn bug

`port.log` from the previous build: RPC 128 class response arrived, the port
sent RPC 129, and the server replied `allow=0` (login dialog had just opened).
The port set `spawn_requested=true` and never asked again after login, so the
server stayed in class selection while chat worked.

Fixes in `port/network/samp_session.cpp`:

- Ignore invalid RPC 128 class responses (bad skin/position), but keep the last
  known-good class instead of clearing it.
- On RPC 129 `allow=0`, keep the known class and schedule a spawn retry.
- On a dialog response, keep the known class, clear only the pending spawn, and
  schedule a spawn retry.
- Retry RPC 129 from the tick once a known-good class exists and no dialog is
  open; this is what was missing after login.
- Reply to RPC 103 with the official type/address form.

## Login dialog bug (2026-12-12)

The login never completed because `SampDialogView` mapped the dialog buttons
backwards: button1 (the server's Login button) sent response `1`, and the input
text was only copied when `response != 0`. The server therefore received a
button2 response with no password; chat then said "first you need to login"
and spawn stayed `allow=0`. Fix: button1 -> `0`, button2 -> `1`, always copy
the input text/list item, and Back sends the negative button.

The app version is now 1.1.16 and the join version is back to the captured
official `0.3.7-R2`.

## Test state

- Probe builds live in `/tmp/opencode/probe/` (not committed):
  `dialogprobe_map`, `dialogprobe_type4_login`, `dialogprobe_align`,
  `dialogprobe_keepclass`, `dialogprobe_spawnretry`.
- `spawnretry.out`: keep-known-class + RPC 129 tick works, but the probe's
  auto-created account still gets `allow=0` after a dialog, and the warning
  remains at ~10 s. The probe cannot validate the real `axios` login.
- Port changes are not yet built/tested on device.
- 1.1.15 on-device: retry after login fired at 127029.630, server still
  `allow=0`; warning at 127018.256; user then confirmed chat said "first you
  need to login" — the dialog mapping above was the cause.
- The server warns ~5 s after the port's join, before the user's manual login
  (120077.533 vs login at 120084.872). The official client has saved
  credentials and spawns at 3.2 s before its 9.5 s dialog. If the retry still
  misses the warning after the real login, add saved-credential auto-login so
  the class/spawn completes before the warning.

## Next

1. Build/install 1.1.15, join as `axios`, wait ~20 s.
2. Check `port.log` for `RPC 129 spawn response ... allow=1`, `RPC 52 Spawn
   notification sent`, and absence of the warning.
3. If the warning remains, compare the server's RPC 103 check type and the
   spawn state; capture again if needed.

## Useful commands

```sh
python3 /tmp/opencode/pcap_ag.py /sdcard/Download/PCAPdroid/PCAPdroid_12_Dec_12_55_44.pcap
rg -n 'RPC 103|RPC 128|RPC 129|WARNING|spawn' /sdcard/GTASA.z2p/port.log | tail -80
```

## Kick after login (2026-12-12, 1.1.16)

Latest session (129171, join version R2): the dialog 65535 was shown at
129171.973, class/login dialogs replaced it, and it was never answered. The
login dialog response was now correct (`id=2 response=0 text=11`) at
129184.250, but the server sent "You have been kicked." 0.38 s later at
129184.634. In the earlier 127951 session the user did answer dialog 65535
with response 1 and was not kicked. The official capture answers dialog
65535 with response 1 at 1.045 s.

`pollMultiplayerDialog` used to remove the current dialog without sending a
response when a new one arrived, so dialog 65535 was silently dropped. It now
calls `dismiss()` (response 1, the official answer) before replacing it. This
also means an unanswered dialog no longer leaves the server waiting.

App version 1.1.17 (versionCode 40); join remains `0.3.7-R2`.

## Login response is 1, not 0 (2026-12-12, 1.1.18)

Decoded the official pcap's second RPC 62 properly (bit-level, no byte
alignment): its body is `id=2 response=1 listitem=0 text=<11-char password>`.
The first official RPC 62 is `id=65535 response=1`. So the server's successful
login action is response 1; the 1.1.16 swap made the positive button send 0
and the server kicked right after the login response (129953/130012 sessions).

The earlier 1.1.15-era session 105628 sent response 1 with the password; the
server sent RPC 68 spawn info afterward, but that is not proof of login (the
port and official both receive RPC 68; see the 2026-12-12 official decode).
Restored `SampDialogView` to button2 -> 0, positive/button1 -> 1, keeping the
always-copy-text fix. The empty 65535 dialog is now auto-answered with response
1 in `samp_session.cpp` instead of being shown to the player (matches the
official capture and the probe).

App version 1.1.18 (versionCode 41); join remains `0.3.7-R2`.

## Official receive path decoded; warning is not the blocker (2026-12-12)

The server->client direction is not encrypted. Feeding the raw UDP payloads to
`parse_datagram` + `BitReader` decodes it (see `/tmp/opencode/s2c_decode.cpp`).
Findings:

- The official client receives the same three `[WARNING]` lines at 573.536,
  immediately after its `RequestSpawn` / `allow=0`, 0.2 s before the Login
  dialog. The warning is the server's standard response, not a port-specific
  fingerprint. Both clients get it; the official session continues.
- The official login dialog is identical: `id=2 style=3 title=Login
  b1=Login b2=Quit`, body `Welcome back, axios! ... Last Login: 2026-12-10
  13:07:48`.
- The official login response at 579.538 is byte-identical to the port's
  (`id=2 response=1 listitem=0 text=rezaasg1387`). The captured auth challenge
  `21D141D680D627` produces exactly the official response
  `FF790335FBCEE25BA6507B2798204ADB9CCC9AA6` via `samp::compute_auth_response`.
  All observed C>S packets (join, auth, RPC 103, 128, 129, 62) match.
- The captured official login appears not to complete: no success message or
  dialog after 579.538, and the next login dialog (port, later on 2026-12-12)
  still shows `Last Login: 2026-12-10 13:07:48`. A probe login as `axios` with
  the captured password, answered before the warning, also gets "First login
  into the server." on chat.

So the warning is not what blocks login, and the captured password/session is
not a working reference. Next: capture a known-good official login (chat works)
and compare its join/auth/RPC 62 and any post-login packet, or verify the
current password. If those packets are identical, the port's login protocol is
correct and the failure is account/server-side (stale password, temporary
login/IP block, or rate limit).

## 15:57 official capture also fails login (2026-12-12)

`PCAPdroid_12_Dec_15_57_28.pcap` (official client, known-good attempt):
join RPC 25 is identical (protocol 4057, name `axios`, token `0x7cf4c396`,
key `A*37+934`, version `0.3.7-R2`), RPC 103 response identical, RPC 128
retries identical, RPC 62 `id=2 response=1 text=rezaasg1387` at 468.300,
RPC 129 `allow=0` at 468.813. Server warning at 464.961. After the client
chats (`hi` at 486.412, `reconnect` at 492.323) the server replies "First
login into the server." at 486.492/492.383; the next login dialog would still
show `Last Login: 2026-12-10`.

This capture is not a successful reference: the official client with this
password is rejected too. The port's join/auth/check/class/login packets are
byte-identical to the official's, so the remaining blocker is account-side
(stale/wrong password, temporary login/IP block, or rate limit), not the
protocol. Do not rebuild the login path again without a successful capture
and a password that the official client actually accepts.

## Official auto-login capture (2026-12-12 16:57)

`PCAPdroid_12_Dec_16_57_21.pcap` is the working reference (official client,
auto-login active, no password dialog):

- Join RPC 25 body is 576 bits (not 520): name `Axios`, token `0x7cf4c396`,
  key `1349F09613DAA4FE9B1BC18ADD415656440AAF809CE` (43 chars), version
  `0.3.7-R4`, plus a duplicate token u32 after the version. A host build of
  the port's join produces this body byte-for-byte with those values.
- No RPC 62 login response is sent; no login dialog (`RPC 61 id=2`) and no
  `[WARNING]` chat lines in the server stream. The account is recognized from
  the real GPCI key; the old dummy key/R2 join is why the port was asked for a
  password and warned.
- The server check reply is type 72 (the request type), not the old type 4:
  C>S RPC 103 replies `type=72 address=0x3824f064` then
  `address=0x382504b2`, results 0.
- After the join the official client sends RPC 128 (32-bit class selection)
  and RPC 52 (empty) twice. The server sends RPC 68 spawn info, the full
  RPC 128 class response (outcome 1, skin 170, pos 1451.40 -1065.67 213.38)
  and RPC 129 `allow=2`. The port's existing 16-bit class request still gets
  the full class response and can spawn via RPC 129 -> allow != 0 -> RPC 52.

Port 1.1.19 changes: real GPCI key, `0.3.7-R4`, duplicate token in the join,
RPC 103 reply echoes the request type and uses the official check address.
Keep the official and port sessions from overlapping; the account may be
session-locked.

Next: build/test 1.1.19 on-device; confirm no warning, no login dialog,
account/stats load, class response outcome 1 and RPC 129 allow=2, then spawn.
1.1.19 built by workflow run 48981503893; APK `/sdcard/GTA-SA-Port-1.1.19-touch.apk`, sha256 `9b2ec57c1deff800ca004f08398dbab1ad46eafaea7d56e42c94a633ab5c4023`.

## 1.1.19 test log (2026-12-12 17:21) and 1.1.20 fixes

- Auto-login did work: the server sent `Note> Account has been automatically
  logged in.` But the port joined as `axios` (lowercase) while the official
  join name is `Axios`. The server then said `First login into the server.`
  and used the new-player skin/position fallback (skin 170, 1451...). The
  account is selected by the exact join name; use the exact nickname `Axios`
  in the port as the main client does.
- RPC 103 checks: the first check (at join) gets `0x3824f064`; later checks
  get the official's second value `0x382504b2`. 1.1.19 repeated
  `0x3824f064` and the server sent the unsupported-version warning after the
  third check. 1.1.20 replies first `0x3824f064`, later `0x382504b2`.
- The class request is now 32-bit like the official. The old 16-bit request
  made the server send an extra 32-bit class list that the parser misread as
  an invalid class. RPC 128 bodies <=32 bits are ignored now.
- The official spawn flow sends RPC 52 (empty), not RPC 129; the server's
  RPC 129 to the port was empty, so the port never sent RPC 52 and the server
  never allowed the spawn. 1.1.20 sends RPC 52 after the class response and
  keeps the RPC 129 allow=2 path for the second RPC 52.
1.1.20 built by workflow run 48983759783; APK `/sdcard/GTA-SA-Port-1.1.20-touch.apk`, sha256 `039e1da216bd3ea5ea964d986b43daee45ea378fcefc20d8def843906216294b`.

## 1.1.20 test log (2026-12-12 17:50)

The 1.1.20 session still joined as `name=axios`, so the server auto-logged
into the new `axios` account again (`Note> Account...` followed by
`First login into the server.`) and used the new-player skin 170/default
spawn. The join name in the log must become `Axios`. The RPC 103 replies now
switch from `0x3824f064` to `0x382504b2` and the unsupported-version warning
is gone; the 32-bit class request and RPC 52 spawn path are active. The
remaining mismatch is only the port nickname.

## 1.1.21: send RPC 52 only after the auto-login note

The latest 1.1.20 `Axios` session finally used the capital name, but the
spawn notification still went out at 140117.166, 66 ms before the server's
`Note> Account has been automatically logged in.` at 140117.232. The server
ignored that pre-login RPC 52: there was no RPC 129 `allow=2`, no welcome or
account-unlock messages, no server-side spawn, and the website still showed
the account offline. The official 16:57 capture sends RPC 52 at 094.781,
186 ms after the auto-login note at 094.595 (193 ms after the class response
at 094.588); the server then sends RPC 129 `allow=2` at 095.349, and the
official sends its second RPC 52 at 095.393.

1.1.21 waits for the auto-login note (fallback: 1 s after the class response),
requires 200 ms after the class response and after the note, then sends
RPC 52. If the server still has not allowed the spawn, it retries RPC 52 once
after 1.5 s. The incoming RPC 129 `allow != 0` path still sends the second
RPC 52 and marks the player spawned, which starts position sync. This should
move the account from "auto-login note only" to a real server spawn.
1.1.21 built by workflow run 48987233169; APK `/sdcard/GTA-SA-Port-1.1.21-touch.apk`, sha256 `c6f292890fd17ce947ff5d7a81a37b2b88d5f991dd5fafa0c6aabcdfc670b449`.

## 1.1.22: match the official client checks before class/spawn

The 1.1.21 log still got only `Note> Account has been automatically logged in.`
and no welcome, account-unlock messages, RPC 129 `allow=2`, or server spawn.
The two `First login into the server.` lines at 141618.942 and 141649.289 are
the gamemode's replies to chat (`hi` at 141618.878, `/join` at 141649.236), so
the account is still not logged into the gamemode even though the anti-cheat
auto-login note arrived. The 1.1.21 RPC 52 went out at 141605.609, 330 ms
after the class response (212 ms after the note), and a pre-allow retry went
out at 141607.124. The official 16:57 capture sends RPC 52 only 193 ms after
the class response and never retries before `allow=2`.

A full re-decode of the official 16:57 C>S stream exposed four remaining
differences, all now fixed for 1.1.22:

- RPC 103 replies. CORRECTED in 1.1.23: the "type 0x04" bodies below were a
  bit-offset parse error (`/tmp/opencode/c2s_full.py` skipped the 4 bits
  between the compressed length and the body). The real official bodies are
  `48 64 f0 24 38 00` and `48 b2 04 25 38 00`, i.e. type 72, uptime
  `0x3824f064`/`0x382504b2` little-endian, result 0. 1.1.22 sent the
  misparsed type-4 bodies, the server ignored the check and brought back the
  unsupported-version warning. 1.1.23 restores the type-72 replies.
- RPC 83. The server's join-time RPC 83 (33 bits) is the textdraw-selection
  toggle; the official replies with RPC 83 `0f ff` (clickedid 4095). The port
  had it unhandled. 1.1.22 replies `0x0fff`.
- RPC 61 id=65535. The official does not answer the empty client-check
  dialog; the port auto-answered it with RPC 62. 1.1.22 ignores the empty
  dialog and only answers real dialogs.
- Class/spawn timing. The official sends RPC 128 once, after the second RPC
  103 check, then RPC 52 193 ms after the class response. 1.1.22 no longer
  sends RPC 128 on InitGame; it sends it in the RPC 103 handler after check
  two (8 s fallback), and sends the first RPC 52 at class + 190 ms once the
  auto-login note is present (1 s fallback). The pre-allow RPC 52 retry is
  gone. RPC 129 `allow=0` now clears the class state and re-requests the
  class instead of spamming spawn.

App version 1.1.22 (versionCode 45), `PORT_VERSION "1.1.22-touch"`. The
RPC 103 response values are captured constants from the official 0.3.7-R4
client; if the server still ignores them, the next check is whether they are
session-specific (then capture another official session and compare).

Build: commit `b7d489a0f`, CI run `48990519201`, APK
`GTA-SA-Port-1.1.22-touch.apk` sha256
`26b781a035a70e640d22b84ed5a5086c4ddb8c91782cc522a153dbef1ac26026`,
copied to `/sdcard/GTA-SA-Port-1.1.22-touch.apk`.

## 1.1.23: restore the type-72 client-check replies

1.1.22 on-device (session 143658) confirmed the regression: the server got
the type-4 RPC 103 bodies, ignored them, never sent a second check, and the
unsupported-version warning returned at 143669.202 together with the
auto-login note. The class request fell back at 8 s (143666.189), the class
response came at 143666.300, and the premature 1 s fallback sent RPC 52 at
143667.339 before the note at 143669.307; still no `allow=2`, welcome,
account skin, or server time.

Re-decoding the official 16:57 C>S with the correct bit offset shows the
RPC 103 body starts at bit 28, not bit 24: `48 64 f0 24 38 00` and
`48 b2 04 25 38 00`. That is exactly the old port reply (type 72, uptime
`0x3824f064`/`0x382504b2`, result 0). 1.1.23:

- restores the type-72 replies and increments `check_replies` only after a
  valid check request;
- keeps RPC 128 gated on the second check (8 s fallback), so class is no
  longer requested before the server finishes the checks;
- keeps the RPC 83 `0x0fff` reply and the ignored empty RPC 61 dialog;
- sends the first RPC 52 only after the auto-login note and the class
  response + 190 ms; no pre-note fallback, matching the official order.

App version 1.1.23 (versionCode 46), `PORT_VERSION "1.1.23-touch"`.

Build: commit `c96c6eed7`, CI run `48992995909`, APK
`GTA-SA-Port-1.1.23-touch.apk` sha256
`55af6050cb8b51d0076259c9ee34e75da0d6e003f9cb3b00dc0d0009ba92a316`,
copied to `/sdcard/GTA-SA-Port-1.1.23-touch.apk`.

1.1.23 on-device (session 144963) finally got both RPC 103 checks with the
correct type-72 replies, the second check at 144968.897, and the class
response at 144969.003. The server then sent RPC 68 spawn info, class skin
170 at 1451.58 -1065.88 213.38, and the auto-login note at 144971.975.
RPC 52 went out in the same tick as the note (144971.975), 16 ms before the
game logged "spawn marked applied" at 144971.991. The note came 2.97 s after
the class response, not the official 7 ms, and the server sent RPC 15
`controllable 0` at 144972.038. That is why the world is visible but static:
the server disables controls until the gamemode login completes, while chat
still works. No welcome, locked message, or `allow=2` followed.

The user's report of a freeze is that server-side controllable=0, not a
client hang: the game loop kept 60 fps. The log also has a real SIGSEGV only
when the app is being torn down: `SkinGeometryDestructor` ->
`_rwFreeListFreeReal`, with `_rpSkinGlobals.freeList == NULL`, after
"Shutdown pool started/done" (frame 2266). New game processes start after it
at 145005.930 and 145029.120; a reconnect at 145006 was denied `bad name`,
so rapid reconnects can race the old session's name release.

## 1.1.24: send RPC 52 after the local spawn, guard skin teardown

1.1.24 keeps everything from 1.1.23 and changes the last login timing
difference:

- the first RPC 52 is no longer sent in the same tick as the auto-login
  note; it waits for `spawn_applied_` and for 186 ms after the note, so the
  local game has actually applied RPC 68/class spawn before the server gets
  the spawn request. Official sent RPC 52 193 ms after class and 186 ms
  after its note; the port previously sent it 16 ms before its own spawn
  apply.
- the world-state log now prints the RPC 15 controllable flag, so the next
  log shows whether a static world is the server disabling controls.
- `RpSkinDestroy` has a GTA_PORT-only guard for the teardown crash when the
  skin plugin's free list is already gone. Non-port matching builds are
  unchanged.

App version 1.1.24 (versionCode 47), `PORT_VERSION "1.1.24-touch"`.
Host unit test: `UNIT_OK`.

Build: commit `74f39d13d`, CI run `48996640294`, APK
`GTA-SA-Port-1.1.24-touch.apk` sha256
`9f0075af2a3e9d881bfdeb48f698f6c89f3939082f081057b9ec44e9383fddae`,
copied to `/sdcard/GTA-SA-Port-1.1.24-touch.apk`.

## 1.1.25: ignore the decoy client check; snap the spawn camera

The 1.1.24 session still got the unsupported-version warning at
`170287.162`, 159 ms after the second RPC 103 check and 80 ms before the
class response. The official 16:57 S>C stream sends three checks:
`089.280` addr `3`, `093.270` addr `1`, `093.950` addr `3`. Its C>S stream
has only two replies, both matching the addr-3 checks; it does not answer
the addr-1 check. The server sends the third addr-3 check only after the
decoy is ignored.

Host probes isolated the cause:

- `probe125a`: dynamic tick values (`0x3824f064`, then
  `0x3824ffdb` after 3959 ms) but still replying to addr 1; warning arrived
  229 ms after the second check/class request.
- `probe125b`: same dynamic tick, ignored `type=72 address=1`; the server
  sent a third addr-3 check at `171628.365`, the port replied
  `0x382501fd` after 4505 ms, class response arrived at `171628.587`, and
  no warning appeared for the rest of the session.

1.1.25 therefore ignores the type-72 addr-1 decoy, replies to addr-3 checks
with `0x3824f064 + elapsed_ms` (the official values are monotonic), and keeps
RPC 128 gated on two valid checks. It also:

- snaps the camera behind the player after the initial fallback spawn and
  after `PortSampApplySpawn`, using `SetCameraDirectlyBehindForFollowPed_CamOnAString`
  then `RestoreWithJumpCut`;
- snaps again for world-position teleports over 25 m, so a server correction
  cannot leave the camera at the old scene;
- logs ped position, camera position, model, game state, player state, and
  control flags after a class spawn.

App version 1.1.25 (versionCode 48), `PORT_VERSION "1.1.25-touch"`.
Host unit test: `UNIT_OK`; host session probe `probe125b` had no warning.

Build: commit `146d230d4`, CI run `49039105145`, APK
`GTA-SA-Port-1.1.25-touch.apk` sha256
`7046d110ca70ac840141bd6a33b5a88366c17a4de74764237baa586485034a4f`,
copied to `/sdcard/GTA-SA-Port-1.1.25-touch.apk`.

## 1.1.26: send player sync before spawn is allowed

The 1.1.25 session still got the auto-login note and RPC 12/15 `controllable 0`
but no welcome, no account-lock/unlock chat, and no RPC 129 `allow=2`. The
port sent RPC 52 at 3217 ms after class (201 ms after the note), then stopped:
it only started position sync after RPC 129, which never arrived.

The official 16:57 C>S raw datagram at `094.781` contains RPC 52 and an
on-foot sync (`0xCF`, position `1451.40 -1065.67 213.38`) in the same UDP
datagram, 208 ms before the welcome and 568 ms before RPC 129 `allow=2`.
The official client keeps sending sync while it waits for the spawn
response. The port's `Session::run` required `spawned` (set only by RPC 129)
before sending sync, creating a deadlock: the server wanted sync to finish
the gamemode spawn/login, while the port waited for the server to allow the
spawn.

1.1.26 starts position sync as soon as the spawn request has been sent and
the local spawn has been applied, even while `spawned` is still false. It
sends the first sync immediately, then every 100 ms; the normal post-allow
path is unchanged.

App version 1.1.26 (versionCode 49), `PORT_VERSION "1.1.26-touch"`.
Host unit test: `UNIT_OK`.

Build: commit `d8ce5cfa1`, CI run `49041787635`, APK
`GTA-SA-Port-1.1.26-touch.apk` sha256
`54c1c5d6de6f915b3bb94d416d9f5a6408649c6e2a570acb346a4dc19731f9bd`,
copied to `/sdcard/GTA-SA-Port-1.1.26-touch.apk`.

## 1.1.27: match official sync cadence; route slash commands via RPC 50

1.1.26 unblocked welcome/allow, but the server then sent:
`It appears that you're using RakSAMP.` / `You will be automatically put to
sleep and you cannot get out from asleep mode.` ~12.7 s after the pre-allow
sync started. It also sent the mandatory-launcher dialog (`RPC 61 id=1`).
The official 16:57 capture had one pre-allow sync (RPC 52 + `0xCF` in the same
datagram) and the port was sending one every 100 ms while stationary. The
installer `/sdcard/Download/AGSAL Installer.exe` is NSIS -> 7z `TheGame.ag`
with `Launcher.exe`, `samp.dll`, and the game; its strings show no RakSAMP
token or server launcher handshake. The Android package `ir.arsacia.sa` also
has no token passed to the SA-MP server (`ASLHelper` only does APK updates and
emulator checks). The sync-rate difference is the remaining likely trigger.

1.1.27 therefore:

- sends exactly one pre-allow sync after the spawn request; it no longer
  repeats while waiting for `allow`;
- after allow, sends the first sync immediately, then only when position,
  velocity, rotation, health, or armour changes (100 ms minimum interval),
  matching the official client's change-driven cadence;
- resets the one-shot pre-allow flag if the spawn request is cancelled or a
  dialog forces a new class request;
- routes chat beginning with `/` through RPC 50, body = 32-bit string length
  + command bytes, as the official client does; normal chat stays RPC 101.

App version 1.1.27 (versionCode 50), `PORT_VERSION "1.1.27-touch"`.
Host unit test: `UNIT_OK`.

Build: commit `213d1281f`, CI run `49046916644`, APK
`GTA-SA-Port-1.1.27-touch.apk` sha256
`9d05a3fce819cb0c881d93df7f4ca8b0f005ccae39077d6c4ac375ee962487ad`,
copied to `/sdcard/GTA-SA-Port-1.1.27-touch.apk`.

Device test: install 1.1.27, join as `Axios`, and check `port.log` for
`single pre-allow player sync sent`, followed by welcome/`allow=2` without
`It appears that you're using RakSAMP.` Then try `/sleep` and confirm the
server receives the command (RPC 50) rather than chat (RPC 101).

## 1.1.28: group spawn RPC with stats and sync; send two pre-allow syncs

The 1.1.27 device test did not reach welcome or RPC 129 `allow=2`. The port
sent RPC 52 and one sync as separate datagrams; the server instead replied
`First login into the server.` to both chat and `/` (RPC 50), and the player
stayed at the class spawn (`skin=170`, `1451.74 -1065.55 213.38`) for the
whole 26 s log. The earlier packet loss was 1.1.27's one-shot pre-allow sync,
not the RPC 50 routing.

Re-reading the official 16:57 capture corrected the earlier assumption: the
official client sends **two** pre-allow on-foot syncs before RPC 129. The
first is grouped with RPC 52, an `ID_STATS_UPDATE` (205, unreliable, 9-byte
payload: id plus zero money/drunk) and an aim sync. The second follows 65 ms
later; welcome/allow arrive 143 ms after that. The port was missing the stats
packet and sent only one sync after RPC 52.

1.1.28 therefore:

- adds `OutgoingPacket`/`build_datagram` so several RakNet packets share one
  datagram with a single global ack bit;
- sends RPC 52 + `ID_STATS_UPDATE` 205 + on-foot sync in the spawn-request
  datagram, matching the official packet grouping;
- sends a second pre-allow sync 100 ms after the first, capped at two while
  waiting for RPC 129; post-allow sync remains immediate then state-driven;
- extends the host unit test to parse a combined reliable + unreliable +
  unreliable-sequenced datagram.

App version 1.1.28 (versionCode 51), `PORT_VERSION "1.1.28-touch"`.
Host unit test: `UNIT_OK`.

Build: commit `d291d658b`, CI run `49049822202`, APK
`GTA-SA-Port-1.1.28-touch.apk` sha256
`c0d3dff94ff5f3f681657225e948c7ab0efe0c57853a3efbbd1c4757b95d635d`,
copied to `/sdcard/GTA-SA-Port-1.1.28-touch.apk`.

Device test: install 1.1.28, join as `Axios`, and check `port.log` for
`RPC 52 spawn notification sent with stats and sync`, then
`pre-allow player sync 1/2` and `2/2`, followed by welcome/`allow=2` without
`First login into the server.` or `It appears that you're using RakSAMP.`
Then try `/sleep`.

## 1.1.29: w-first sync quaternion and continuous pre-allow sync

1.1.28 still never received welcome or RPC 129 `allow=2`. The log shows the
server's auto-login note arriving 3025 ms after the class response
(`179216.303` class, `179219.328` note), then RPC 52 + stats + one sync at
`179219.529` and a second sync at `179219.629`; the server only sent
`First login into the server.` The 3 s note delay is server-side and makes the
official 193 ms class-to-RPC-52 cadence impossible for the port.

Re-dumping the official 16:57 on-foot packet settled the wire format: the
69-byte packet is `0xCF` + the raw 68-byte `ONFOOT_SYNC_DATA` with **no player
ID**. At class heading 0 the four quaternion words on the wire are
`00 00 80 3f 00 00 00 00 00 00 00 00 00 00 00 80`, i.e. **w first**, then
x, y, z. The port stored `[x,y,z,w]` and wrote it in that order, so heading 0
went out as `[0,0,0,1]` and the server read w=0. The official aim packet
(`0xCB`, 32 bytes) is still not sent; 1.1.26 reached allow without it.

1.1.29 therefore:

- writes the on-foot quaternion as w, x, y, z while keeping the internal
  `[x,y,z,w]` representation used by remote-player parsing;
- remembers the class/RPC 68 spawn (`class_spawn`) and can build a synthetic
  valid spawn state before the game has applied it locally;
- sends RPC 52 reliable-ordered on channel 0 (including the post-allow RPC 52)
  instead of reliable-unordered;
- keeps sending a pre-allow sync every 100 ms, capped at 300 (30 s), instead of
  stopping at two, because this server's account login takes seconds longer
  than the official capture's;
- leaves the RPC 52 body padding difference (official packet bit length 32 vs
  port 24) alone; RakNet accepts the shorter packet.

App version 1.1.29 (versionCode 52), `PORT_VERSION "1.1.29-touch"`.
Host unit test: `UNIT_OK`.

Build: commit `0948f1601`, CI run `49053721194`, APK
`GTA-SA-Port-1.1.29-touch.apk` sha256
`1e812355e4b7416b7cc51ff6c7ac9a23cedbe5494f6954dc028e0d5376fe84d7`,
copied to `/sdcard/GTA-SA-Port-1.1.29-touch.apk`.

Device test: install 1.1.29, join as `Axios`, and check `port.log` for
`RPC 52 spawn notification sent with stats and sync`, then
`pre-allow player sync 2`, `3`, `25`, ... continuing every 100 ms, followed by
welcome/`allow=2` without `First login into the server.` or
`It appears that you're using RakSAMP.` Then try `/sleep`.

## 1.1.30: slow pre-allow sync to 2 Hz after a 3 s wait

1.1.29 finally reached welcome, RPC 129 `allow=2`, account skin 93, main spawn,
commands, and remote vehicles/players, but the server still sent
`It appears that you're using RakSAMP.` and slept the player. The detection
arrived at `181980.257`, exactly 12.715 s after the first pre-allow sync at
`181967.542` and right after the **128th** 100 ms sync. The server also sent
`Welcome {C60000}Axios{FFFFFF}!` at `181980.469` and `allow=2` at `181981.317`;
the user answered dialog id=1 at `181981.932`, but the sleep was already
applied. `1.1.26` had the same ~12.7 s RakSAMP detection on 100 ms syncs;
`1.1.27` (one sync) and `1.1.28` (two syncs) were never detected, so the
trigger is the stream of repeated pre-spawn syncs, not the welcome/dialog.

`MN-RakSAMP` confirms the real-client shape: it never sends on-foot sync
before spawn; it sends only RequestClass, then RequestSpawn (129) + Spawn (52)
on the login chat, and starts sync after `ScrTogglePlayerSpectating` clears.
It reads the server rates from RPC 139 `InitGame`; the official capture's
values are onfoot/incar/firing = 40 and multiplier = 2 (the official client
adds the player count to the base rate and suppresses identical data for
500 ms).

1.1.30 therefore:

- starts pre-allow sync only 3 s after the auto-login note (previously it
  started immediately and repeated every 100 ms);
- sends it every 500 ms, capped at 60, so a 14 s login wait uses ~22 syncs,
  far below the observed 128-sync trigger;
- keeps the first RPC 52 + stats + sync datagram, the reliable-ordered RPC 52,
  and the w-first quaternion from 1.1.29;
- leaves post-allow sync unchanged (immediate, then change-driven at 100 ms).

App version 1.1.30 (versionCode 53), `PORT_VERSION "1.1.30-touch"`.
Host unit test: `UNIT_OK`.

Device test: install 1.1.30, join as `Axios`, and check `port.log` for
`RPC 52 spawn notification sent with stats and sync`, then
`pre-allow player sync` at 500 ms intervals starting ~3 s after the note,
`RPC 129 spawn response ... allow=2`, and `Welcome` **without**
`It appears that you're using RakSAMP.` Then move, try `/sleep`, and confirm
the player is not asleep.

Build: commit `531e9e056`, notes commit `ee0ed7f7e`, CI run `49057364276`,
APK `GTA-SA-Port-1.1.30-touch.apk` sha256
`8cfb2f51dc2c86670abe1978b79489a360b25a3f00fbd83ea5e186f8f14d3348`,
copied to `/sdcard/GTA-SA-Port-1.1.30-touch.apk`.


## 1.1.31: RequestSpawn 129, no pre-allow sync, remote-entity settle

1.1.30 was still detected. The 1.1.30 log corrects the 1.1.29 "128th sync"
reading: detection is a fixed timer from RPC 15 controllable=1. In 1.1.30
controllable=1 arrived at `184465.607`, detection at `184475.266`
(+9.659 s), allow=2 at `184476.307` (+10.700 s). 1.1.29 had the same offsets
(+9.665 s / +10.725 s). The pre-allow sync count only coincided with the
timer in 1.1.29. The port never sent RPC 129 RequestSpawn; official
`pcap_official2.out` has C>S RPC 129 at `1797067573.306` (len=8, rpcs=1,
`rpc id=129 bits=0`), so the earlier "official has no RPC 129" reading was
wrong (the `cs.bin` parser missed it).

1.1.31 therefore:

- sends RPC 129 RequestSpawn after the class response and auto-login note,
  retries every 2 s up to 30 requests, and waits for the server's RPC 129
  allow before sending RPC 52;
- on allow, sends RPC 52 reliable-ordered plus the stats update, then starts
  post-allow sync only after the spawn is applied;
- sends no pre-allow on-foot sync at all (the 1.1.30 pre-allow block is kept
  but dormant because `spawn_requested` is false until allow);
- still resets the spawn request on dialog response and allows a retry.

The same device log exposed a separate client hang at main spawn, not just
server sleep. Watchdog at `184489.420`: main thread made no progress for
10.8 s; game state 9, frame 1143, game time 22295 ms; main thread R, 70% CPU,
no native symbols. The frame before the stall created 22 remote vehicles and
12 remote objects at `184478.840-846`, then removed two remote peds at
`184478.847`. Class spawn had only one remote vehicle and did not hang.
1.1.31 also:

- delays remote vehicle/object/ped mutations for 1.5 s after a spawn teleport
  or a world-position jump larger than 25 m;
- caps new remote entities per frame at 4 vehicles, 8 objects, and 2 peds;
- rejects non-finite remote vehicle/ped/object position, rotation, or
  velocity data before it reaches the engine.

App version 1.1.31 (versionCode 54), `PORT_VERSION "1.1.31-touch"`.
Host unit test: `UNIT_OK`.

Device test: install 1.1.31, join as `Axios`, and check `port.log` for
`RPC 129 RequestSpawn sent 1/30`, `RPC 129 spawn response ... allow=2`,
`RPC 52 Spawn notification sent after RequestSpawn allow`, welcome without
`It appears that you're using RakSAMP.`, and no `hang watchdog` report after
main spawn. Then move, try `/sleep`, and confirm remote vehicles/objects/peds
appear after the settle delay.

Build: commit `dd3704a96`, notes commit `5280abe26`, CI run `49060743361`,
APK `GTA-SA-Port-1.1.31-touch.apk` sha256
`34c7244018980847996cdbd3ba09a0bc1aaaeac2ba5b22d2840d9d3ff865edb1`,
copied to `/sdcard/GTA-SA-Port-1.1.31-touch.apk`.


## 1.1.32: send early RequestSpawn plus Spawn, not RequestSpawn alone

1.1.31 reached the server but never logged in. The log shows the auto-login
note at `186769.296`, then chat at `186824.743` returned
`First login into the server.` Every RPC 129 RequestSpawn was answered with
an 8-bit body (`read=0 allow=0` with the old 32-bit reader), and no
`Welcome`, account skin, or main spawn arrived. Sending RequestSpawn alone
does not make this server treat the account as logged in.

The working 1.1.30 flow never sent RequestSpawn 129 at all: it sent
RPC 52 plus stats and one sync `201 ms` after the auto-login note, and the
server later sent `allow=2`. MN-RakSAMP likewise calls
`RPC_RequestSpawn` and `RPC_Spawn` back-to-back on login. 1.1.32 therefore:

- sends RPC 129 RequestSpawn, RPC 52 Spawn, and the stats update together
  once class, auto-login note, and local spawn state have settled; falls
  back to five seconds after the class response when no auto-login note
  arrives (open.mp test server);
- sends no pre-allow sync with that datagram; post-allow sync still starts
  only after the spawn is applied;
- still sends RPC 52 plus stats on the server's allow, matching the 1.1.30
  working path;
- parses both RPC 129 denial bodies (8-bit `0`) and allow bodies (32-bit
  `2`), so denials no longer log as `read=0`;
- does not retry RequestSpawn every two seconds.

App version 1.1.32 (versionCode 55), `PORT_VERSION "1.1.32-touch"`.
Host unit test: `UNIT_OK`.

Device test: install 1.1.32, join as `Axios`, and check `port.log` for
`RPC 129 RequestSpawn + RPC 52 spawn notification sent early`, then
`RPC 129 spawn response ... allow=2`, `Welcome`, account skin, and the
server main spawn. Also confirm whether
`It appears that you're using RakSAMP.` returns and whether the main-spawn
hang watchdog still fires.

Build: commits `f9846ee6c` (early RequestSpawn + Spawn) and `eddee8067`
(no-auto-login-note fallback), protocol test run `49062816044` success,
APK run `49062931672`, APK `GTA-SA-Port-1.1.32-touch.apk` sha256
`6c65b83dbf995beb9d4f0a187882ce0f8ce18b84075aff38eb7048d159e8943a`,
copied to `/sdcard/GTA-SA-Port-1.1.32-touch.apk`.


## 1.1.33: real server gets Spawn without early RequestSpawn

1.1.32 sent RPC 129 RequestSpawn together with RPC 52 after the auto-login
note. The server answered immediately:

```
188298.504 RPC 129 RequestSpawn + RPC 52 spawn notification sent early
188298.541 RPC 129 spawn response read=1 allow=0 spawned=0
188298.542 RPC 15 controllable 0
188298.552 world state: ... skin=170 ... controllable=0
```

The game loop kept running (state 9, frame counter and clock advanced), but
the server had set controllable=0, so the character could not move and the
camera/joystick appeared frozen. The account still did not log in: no
`Welcome`, no RPC 68 after allow, no `allow=2`.

1.1.30's working path sent RPC 52 only (plus stats and sync) and never sent
RequestSpawn; the server later sent `allow=2`. RequestSpawn is what triggers
the immediate denial and controllable=0 here. 1.1.33 therefore:

- when the auto-login note is present, sends only RPC 52 plus stats early,
  with no RPC 129 RequestSpawn and no pre-allow sync;
- keeps RPC 129 + RPC 52 for the no-note open.mp test-server fallback;
- still sends RPC 52 plus stats on the server's allow, matching 1.1.30.

App version 1.1.33 (versionCode 56), `PORT_VERSION "1.1.33-touch"`.
Host unit test: `UNIT_OK`.

Device test: install 1.1.33, join as `Axios`, and check `port.log` for
`RPC 52 spawn notification sent early` without an immediate
`RPC 129 ... allow=0`, then `RPC 129 spawn response ... allow=2`,
`Welcome`, account skin, and main spawn. Confirm the character is
controllable and report whether the RakSAMP detection message returns.

Build: commit `6cf3cbf03`, protocol test run `49063836020` success, APK run
`49063936030`, APK `GTA-SA-Port-1.1.33-touch.apk` sha256
`12d92d7e3b37578c9159ad02e198ec49226bde6e88653223d7c86886ee1b7a7f`,
copied to `/sdcard/GTA-SA-Port-1.1.33-touch.apk`.


## 1.1.34: restore initial and pre-allow sync after early Spawn

1.1.33 sent only RPC 52 plus stats (no sync) after the auto-login note.
The server still did not log in. It answered at `189119.581` with
RPC 12 `SetPlayerPos` to the class spawn, RPC 15 `controllable 0`, and then
no `allow=2` or `Welcome`. The loop kept running but controls stayed off,
so the screen appeared frozen.

The missing piece versus the working 1.1.30 path is sync. 1.1.30 sent RPC 52
with stats **and a sync**, then continued pre-allow syncs every 500 ms
starting 3 s after the note; the server answered `allow=2` and `Welcome`.
1.1.33 sent no sync at all, so the server parked the player at
`controllable=0` and never advanced. 1.1.34 therefore:

- restores the initial sync in the early RPC 52 + stats datagram;
- enables the existing 1.1.30 pre-allow sync block by marking the spawn
  notification as requested;
- sends pre-allow syncs at 500 ms intervals from 3 s after the auto-login
  note until the server allows, capped at 60;
- keeps post-allow sync gated on the spawn being applied.

App version 1.1.34 (versionCode 57), `PORT_VERSION "1.1.34-touch"`.
Host unit test: `UNIT_OK`.

Device test: install 1.1.34, join as `Axios`, and check `port.log` for
`RPC 52 spawn notification sent early with stats and sync`, then
`pre-allow player sync`, `RPC 129 spawn response ... allow=2`, `Welcome`,
account skin, and main spawn. Confirm whether the RakSAMP detection message
returns and whether the main-spawn hang watchdog fires.

Build: commit `7d19d3797`, protocol test run `49064997807` success, APK run
`49065145235`, APK `GTA-SA-Port-1.1.34-touch.apk` sha256
`753ec706126dcc61405580ab20afcbd16d99e7e2a34bd13435749a948f318e79`,
copied to `/sdcard/GTA-SA-Port-1.1.34-touch.apk`.

## Remote sync and hang diagnosis (2026-12-13, 1.1.35)

Latest 1.1.34 session stopped logging on the main thread at `191551.179`:
`remote vehicles: active=30 incoming=30 created=0`, `remote players: 7 synced
of 509 joined`. RPC 165 removed vehicle `id=183` at `191551.159`; packets kept
arriving until `191561`, and `GameActivity.onPause` reached the app at
`191557.258`. The hang report
`hang-20261213-081332.txt` shows no watchdog progress for 10.8 s (game state 9,
frame 4941, game time 151117 ms), with the SDLThread busy.

Changes in 1.1.35:

- Remote-vehicle removal now calls `CCarCtrl::RemoveFromInterestingVehicleList`,
  `CWorld::Remove`, and `CWorld::RemoveReferencesToDeletedObject` before
  `delete`; remote-ped removal now calls
  `CWorld::RemoveReferencesToDeletedObject` before `CPopulation::RemovePed`.
- JNI marks the current multiplayer frame stage (`remote vehicles`,
  `remote objects`, `spawn/world`, `local snapshot`, `remote peds`,
  `player state`, `frame done`); hang reports append `multiplayer stage ...`.
  `hang_watchdog.cpp` also tries `_Unwind_Backtrace` when `backtrace()` returns
  no frames.
- Packet 209 now stores the synced right/forward basis; the vehicle transform
  uses it (normalised and orthogonalised) and falls back to the quaternion.
  Packet 200/210 quaternion updates clear the basis.
- Packet 211 only refreshes vehicle `last_seen`; it no longer drives the vehicle
  position. Its SA-MP layout is unchanged.
- RPC 26/154 set remote-player occupancy; in-vehicle remote peds are hidden so
  the vehicle is visible without a standing ped.
- Packet 207 animation flags are stored; a generated 1844-entry 0.3.7 animation
  table (`port/linux/platform/samp_animation_names.h`) is used for custom
  SA-MP animation IDs, with velocity-based idle/walk/run fallback. Custom
  animations use the sync's `cFrameDelta` as the blend delta like the official
  client, and replay when the association has finished.

App version 1.1.35 (versionCode 58), `PORT_VERSION "1.1.35-touch"`.
Host unit test: `UNIT_OK`.

Build: commit `0c927a7b2`, protocol test run `49072204702` success, APK run
`49072888273`, APK `GTA-SA-Port-1.1.35-touch.apk` sha256
`d4832d5b4b9039b5c5660ed8882e7ff6685e62fbd60237746b47eb1982bacef8`,
copied to `/sdcard/GTA-SA-Port-1.1.35-touch.apk`.

Device test: install 1.1.35, join as `Axios`, and inspect the new
`multiplayer stage` line if the hang watchdog fires, remote-player animations,
unoccupied vehicle orientation, occupant visibility, and whether the
post-login detection/hang remain.

## Invalid streaming requests and hang fix (2026-12-13, 1.1.36)

The 1.1.35 skin/spawn test froze immediately after a server spawn with remote
players. `hang-20261213-092405.txt` reports `multiplayer stage remote vehicles`
and the main thread in `PortSampUpdateRemoteVehicles` ->
`CStreaming::LoadAllRequestedModels(true)` -> `FlushChannels` ->
`ProcessLoadingChannel` -> `RetryLoadFile` -> `CdStreamGetStatus`, with the CD
reader thread waiting on an empty queue. The same stack appeared earlier at
`remote peds`; both follow a server skin that is not in the streaming images:
`skin model 292 not loaded for id=541, using 7` (`293`, `294`, `299`, and
special skin `2` also occur). `EnsurePedModelLoaded` called `RequestModel` on
those IDs anyway. A model without CD data gets selected by
`GetNextFileOnCd` with position 0, and the resulting read/retry stuck the main
thread.

Changes in 1.1.36:

- `EnsurePedModelLoaded`, `EnsureVehicleModelLoaded`, and remote-object
  candidates now require `CStreaming::IsObjectInCdImage(model)` and, when the
  TXD is not loaded, CD data for the model's TXD before requesting anything.
  Missing server skins fall back to model 7 without entering the streaming
  request list; missing vehicle/object models are skipped.
- `RetryLoadFile` bounds a failing channel at 32 attempts. On the limit it logs
  `cdstream: channel ... skipping`, clears that channel's loading entries and
  `ms_channelError`, so a bad read cannot freeze the main thread.
  `cdstream_linux.cpp` logs the failed `pread` fd/offset/size/errno.

App version 1.1.36 (versionCode 59), `PORT_VERSION "1.1.36-touch"`.
Host unit test unaffected; Android CI compiles the port.

Build: commit `0f090c2a7`, APK run `49078393506`, APK
`GTA-SA-Port-1.1.36-touch.apk` sha256
`43463f45610e6da90d1378335362589d01355c06a2a68d4bdb58102db13ff28b`,
copied to `/sdcard/GTA-SA-Port-1.1.36-touch.apk`.

Device test: install 1.1.36, join as `Axios`, change the account skin/spawn,
and confirm the freeze no longer occurs and remote entities still appear. If a
hang remains, collect `hang-*.txt` and the `cdstream:` log lines; they name the
failing read and channel.

## Vehicle locks and local vehicle sync (2026-12-13, 1.1.37)

Locked session vehicles could still be entered, and once the local player
entered one the engine could run but the car would not move. RPC 24
(VehicleParamsEx) and RPC 161 (ScrVehicleParams) were never handled, so the
server's door lock never reached the car; `bIsLocked` only keeps `CCarCtrl`
from deleting the vehicle and does not stop entry. The remote-vehicle loop also
re-applied the stale server transform every frame to the vehicle the local
player occupied, pinning it. Entering sent no RPC 26 and no vehicle sync.

Changes in 1.1.37:

- RPC 24 and 161 set `m_eDoorLockState` to `CARLOCK_LOCKED`/`CARLOCK_UNLOCKED`
  (official `SetDoorState`: 1 locks, 0 unlocks, 2 leaves it); `CanPedOpenLocks`
  rejects entry on `CARLOCK_LOCKED`. The same RPC 24 sets engine and lights.
  State is applied only when it changes.
- The remote-vehicle loop skips transform and removal for the vehicle the
  local player drives, so its own physics moves the car; a passenger still
  follows the driver's sync. On creation and on each update
  `ApplyRemoteVehicleParams` sets engine, lights and doors.
- The local seat is read from `pDriver`/`pPassengers`; entering sends RPC 26
  (vehicle id + passenger flag) and exiting RPC 154, as the official client
  does.
- A driver sends the raw 63-byte INCAR_SYNC_DATA (packet 200, channel 0) and a
  passenger the raw 24-byte PASSENGER_SYNC_DATA (packet 211, channel 1), on the
  100 ms change cadence plus a 500 ms refresh while seated; on-foot 207 is
  unchanged. The client-to-server packets are raw structs; only the
  server-to-client relays are compressed.
- The local vehicle snapshot feeds the session map (position, rotation,
  health) so leaving the car does not make it snap back to its pre-entry spot;
  the +0.25 draw offset is removed on the way in and re-added by the transform
  path on the way out.

App version 1.1.37 (versionCode 60), `PORT_VERSION "1.1.37-touch"`.
Host unit test passes (`UNIT_OK`); Android CI compiles the port.

Build: commit `3617212e7`, APK run `49118385638`, APK
`GTA-SA-Port-1.1.37-touch.apk` sha256
`d096f978b5d77d0d6847241fb5a1cacb2bc8ecc9236bc5c0ed7521c1c15edd1c`.

Device test: install 1.1.37, join as `Axios`, and find a vehicle the server
locks: it should refuse entry, and lock/unlock should follow the script. Enter
a session vehicle and drive; the car should move and other clients should see
it move, and leaving it should not teleport it back.

## 1.1.38: SA-MP wire quaternion conjugation and in-vehicle remote peds (2026-12-14)

Videos from the touch client showed a remote bike standing on its rear wheel,
a remote car rolling/flipping, and remote players standing beside their moving
vehicles. 1.1.29 had only fixed the w-first word order of the client-to-server
on-foot quaternion; it never covered the sign convention, and the driver path
still wrote x, y, z, w.

The official `CQuaternion` implementation settles the rest: SA-MP's
`SetFromMatrix`/`GetMatrix` are the conjugate (transpose) of GTA's
`CQuaternion::Set`/`Get`/`SetRotate`, and the raw client-to-server structs
carry SA-MP's `CQuaternion` fields in memory order w, x, y, z. Numeric check
(`/tmp/opencode/quat_test.py`): `samp_set_from_matrix(M) == conj(game_set(M))`;
feeding the wire quaternion to GTA's `Get` gives the transposed matrix (max
difference 1.0), and negating x, y, z first reproduces M exactly.

Changes in 1.1.38:

- Outgoing ONFOOT 207 and INCAR 200 write w, -x, -y, -z; incoming 200/207
  negate x, y, z before storing.
- Packet 210 is raw `TRAILER_SYNC_DATA` (w, x, y, z floats), not a norm
  quaternion; its parse is fixed and conjugated.
- 200/211 mark the remote player in-vehicle with vehicle id and seat; the
  platform seats them with the warp-in task (driver or passenger), hides them
  while the vehicle is not streamed, and detaches with the warp-out task on
  exit. On-foot tasks are flushed only when one is active.
- RPC 154 exit keeps `has_sync` true and seeds the ped position from the
  vehicle, so the ped no longer flickers at its old spot.
- Remote ped health/armour initialize from the sync instead of always 100/0.
- The local vehicle snapshot sends the raw position; the +0.25 draw offset is
  added only by the transform path.

App version 1.1.38 (versionCode 61), `PORT_VERSION "1.1.38-touch"`.
Host unit test passes (`UNIT_OK`).

Build: commit `1bcc4b7b2`, protocol test run `49214321376` success, APK run
`49214344428`, APK `GTA-SA-Port-1.1.38-touch.apk` sha256
`e5efbece592e95dae9c49e588a70417542267bac41f9d90d6de2a1e105258b4b`.

Device test: install 1.1.38 as `Axios`, join with an official-launcher player
present: remote drivers and passengers should sit in their vehicles instead of
standing next to them, vehicle orientation should match (no rolling cars, no
bike on its rear wheel), and the official player should see the touch user's
bike/car at the same orientation. Enter and exit a vehicle and watch for a ped
flicker.

## 1.1.39: server engine state and throttle gate (2026-12-14)

A server vehicle set to engine off still drove after the local player entered,
and the server's anti-cheat banned the account. Two client gaps caused it:
`CTaskSimpleCarSetPedInAsDriver::ProcessPed` calls `SetEngineOn(true)`
(TaskCarAccessories.cpp:1670), and our RPC 24 state was only written when it
changed, so the server's 0 was never re-asserted. The car then drove because
`CAutomobile` computes `Forwardness` from the pad without checking
`bEngineOn` (Automobile.cpp:6034); the engine flag only quiets the engine.

The official client handles both: `vehiclepool.cpp` calls
`ApplyEngineState(GetEngineState())`/`ApplyLightState` every frame, and
`pad.cpp`'s `CPad::GetAccelerate`/`GetBrake` hooks return 0 while the local
player's vehicle has `bEngineOn == 0` (the jetpack is exempt from the
accelerate hook).

Changes in 1.1.39:

- `ApplyRemoteVehicleParams` re-asserts the server engine and light state every
  frame instead of only on change; 0xFF still means the server never set it.
- `CPad::GetAccelerate` and `CPad::GetBrake` have an Android-only guard that
  zeroes the local driver's throttle and brake while the occupied vehicle's
  engine is off (the jetpack keeps its thrust and descent keys). Matching
  builds compile the guard out.

App version 1.1.39 (versionCode 62), `PORT_VERSION "1.1.39-touch"`.
Host unit test passes (`UNIT_OK`).

Build: commit `3a8c0998a`, APK run `49233160459`, APK
`GTA-SA-Port-1.1.39-touch.apk` sha256
`c87e098b501c2e1e2cf1a77a532de785006fa5a0466c87fd4847ecf19a8d58ec`.

Device test: install 1.1.39 as `Axios` and find a vehicle the server keeps
engine-off. Enter it: the engine sound should stay off, and accelerate/brake
should do nothing (the car may still coast). Have the server turn the engine
on: it should drive normally, with no movement sync sent while it was off.

## 1.1.40: server put/remove player vehicle commands (2026-12-14)

A locked motorcycle could be ridden even though the official client would not
let the player stay on it. The game's bike entry branch skips
`CarHasDoorToOpen`/`CanPedOpenLocks` (TaskCar.cpp:1128), so SA-MP enforces
locked bikes on the server by ejecting the player. The port ignored RPC 71
`ScrRemovePlayerFromVehicle`, stayed seated and kept sending vehicle sync
after the server had put the player on foot; RPC 70
`ScrPutPlayerInVehicle` (VEHICLEID u16 + seat u8) was ignored too, so script
warps never moved the client.

Changes in 1.1.40:

- Session: RPC 70/71 queue a `LocalVehicleCommand`. Outgoing RPC 26/154 and
  vehicle sync are suppressed until the game state actually changes, so a
  server-initiated move is not echoed back as a client enter/exit. RPC 70
  keeps the raw seat; 0 means driver, otherwise the seat minus one is the
  passenger index (official `put_actor_in_car2`).
- Platform: exit adds `CTaskComplexLeaveAnyCar(0, true, false)` through
  `AddTaskPrimaryMaybeInGroup` like the official `TASK_LEAVE_ANY_CAR`; a 6 s
  fallback warps the ped out with `CTaskSimpleCarSetPedOut` if the sensible
  leave cannot finish. Enter reproduces `put_actor_in_car`: warp the current
  vehicle out, `FlushImmediately`, then
  `CTaskSimpleCarSetPedInAsDriver`/`AsPassenger` with
  `SetIsWarpingPedIntoCar`, retrying for up to 10 s until the remote vehicle
  and model exist.
- JNI: consumes the command before the remote vehicle update, points
  streaming focus at the target vehicle, applies it after the update, and
  retries a pending command every frame.

App version 1.1.40 (versionCode 63), `PORT_VERSION "1.1.40-touch"`.
Host unit test passes (`UNIT_OK`); clang syntax checks pass for the platform
and JNI.

Build: commit `b9aecbe50`, protocol test run `49249319772` success, APK run
`49249349965`, APK `GTA-SA-Port-1.1.40-touch.apk` sha256
`9beac143ea2fc89ba10f6c5d677dfbdedeb40fa688b92da862be0db6d1cd9081`.

Device test: install 1.1.40 as `Axios` and enter a bike the server keeps
locked: the server's eject should now run, the ped should get off and no
vehicle sync should continue from inside the bike. Also check an admin
`PutPlayerInVehicle`/`RemovePlayerFromVehicle` (or a race/job that teleports
the player into a car) puts the local ped in the right seat and can remove it.

## 1.1.41: release the pre-spawn freeze on the allow (2026-12-15)

The 1.1.40 log (`/sdcard/GTASA.z2p/port.log`, 1,626,736 bytes, session
`azulah` on `Agsa.Arsacia.ir:7777`) showed the player at the class spawn
`1451.83 -1065.83 213.38`, unable to move, while chat still worked. The server
sent `RPC 68` spawn info, `RPC 12`, and `RPC 129 allow=2`; the port sent its
second `RPC 52`, applied the spawn, and was frozen with
`controls=0xfe`. The server never sent `controllable 1` afterwards.

The freeze starts before the allow: `world state fields=0x301` (position +
controllable + money) applies `controllable=0` at 99792.552, and the spawn
apply at 99793.483 still logs `controls=0xfe`. The official
`CLocalPlayer::Spawn()` (`net/localplayer.cpp:595`) calls
`TogglePlayerControllable(true)` and `SetPosn(m_SpawnInfo.vecPos)` on the
`allow=2` reply, then sends its second `RPC 52`; that local unfreeze is what
overrides the earlier server freeze. The port had no equivalent.

Changes in 1.1.41:

- Session: on `RPC 129 allow != 0` with a known spawn info, re-queue that
  spawn (force, bypassing the duplicate-spawn check) and set
  `finish_spawn_pending_`, so the game thread re-applies the official spawn
  position and releases the controls even when the class spawn was already
  applied before the allow.
- JNI: after the pending spawn and world updates, `take_finish_spawn()` calls
  the new `PortSampFinishSpawn()`; releasing after the world updates keeps a
  same-frame `controllable=0` from overwriting the spawn unfreeze.
- Platform: `PortSampFinishSpawn()` clears
  `CPad::GetPad(0)->DisablePlayerControls` and logs the previous mask,
  matching the game-thread effect of `TogglePlayerControllable(true)`.
- The early `RPC 52` + stats + sync and the second `RPC 52` on the allow are
  unchanged; the official sends both.

App version 1.1.41 (versionCode 64), `PORT_VERSION "1.1.41-touch"`.
Host unit test passes (`UNIT_OK`); clang syntax checks pass for the platform
and JNI.

Build: commit `7b34fae5d`, protocol test run `49492390402` success, APK run
`49492393992`, APK `GTA-SA-Port-1.1.41-touch.apk` sha256
`da0f85d6ea2e4c40190bbf692c287c8d20c1f68605f5f018864265899ca6799b`,
copied to `/sdcard/GTA-SA-Port-1.1.41-touch.apk`.

Device test: install 1.1.41 as `azulah` and join; after `RPC 129 allow=2`
the log should show `spawn finish queued` followed by
`finish spawn: controls 0xfe -> 0x0`, and the character should be
controllable at the class spawn without a server `controllable 1`.
