# BitChat Feature Parity

BitsMsg keeps its own UI skin, but the systems underneath are upstream
BitChat's own. This document inventories upstream BitChat Android's
user-facing features, states how each one stands in this build, and points
at the evidence. It was produced by diffing this tree against a pristine
upstream checkout (file lists, then file-by-file content diffs, then
call-site checks for every view-model action the upstream UI invokes).

Headline result: no upstream file has been deleted, and the engine packages
(`mesh/`, `noise/`, `nostr/`, `protocol/`, `services/`, `sync/`, `geohash/`,
`features/`, `net/`, `identity/`) are byte-identical to upstream except for
the three BLE discovery fixes and the applicationId-derived constants
listed below. Every upstream view-model action invoked by the upstream UI
is still invoked by this build's UI. Two presentation branches that had
been stubbed out — Cashu payment chips and the slash-command suggestion
box — are restored by the parity pass that produced this document.

## Parity table

| Feature | Upstream behaviour | State in this build | Evidence |
|---|---|---|---|
| Public mesh broadcast chat | One public timeline; anyone in radio range reads and posts | Works — the timeline is the Nearby room, entered from Chats home | `ui/ChatScreen.kt` (timeline + `ChatInputSection`), `ChatViewModel.sendMessage` unchanged |
| Peer discovery (Nearby) | BLE advertise + scan; peer count and list update live | Works — fixed 2026-12-06 (see notes) | `mesh/BluetoothGattClientManager.kt`, `mesh/BluetoothGattServerManager.kt`, `mesh/BlePermissionRequirements.kt`, `mesh/MeshReadiness.kt` |
| Multi-hop relay, TTL, dedup, fragmentation | Packets relay up to 7 hops over BLE | Works — engine untouched | `mesh/`, `protocol/` byte-identical to upstream |
| Private 1:1 chats (Noise XX) | End-to-end encrypted DMs with forward secrecy | Works | `noise/`, `ui/PrivateChatManager.kt` identical; sheet rendered in `ui/ChatScreen.kt` (`ChatDialogs`), opened from Chats home, people list, user sheet |
| Private media (image / voice / file in DMs) | Encrypted media with per-file consent for legacy peers | Works | `features/`, `ui/MediaSendingManager.kt` identical; consent dialog in `ui/ChatScreen.kt` |
| Favourites | Star a peer; mutual favourites fall back to Nostr DMs off-mesh | Works | `favorites/`, `ui/DataManager.kt` identical; toggle in `ui/MeshPeerListSheet.kt` (`toggleFavorite`), Favourites filter on Chats home, routing in `services/MessageRouter.kt` (identical) |
| Blocking | Block a peer from the user sheet or `/block`; `/unblock` reverses | Works | `ui/ChatUserSheet.kt` block row; `ui/CommandProcessor.kt` identical |
| Topic channels | `/join #name` joins or creates; password channels prompt (Argon2id + AES-256-GCM) | Works | `ui/ChannelManager.kt`, `ui/CommandProcessor.kt` identical; `ChannelPasswordPrompt` in `ui/ChatScreen.kt`; joined channels listed on Chats home and in the network sheet with switch/leave |
| IRC-style commands | `/join`, `/msg`, `/who`, `/block`, `/unblock`, `/clear`, `/me`, `/pass`, `/pay`, `/save`, `/transfer`, `/slap`, `/hug`, with a suggestion box while typing `/` | Works — suggestion box restored in the parity pass | `ui/CommandProcessor.kt` identical; `ChatViewModel.sendMessage` routes through it; `ui/InputComponents.kt` (`CommandSuggestionsBox`), `ui/ChatScreen.kt` (`ChatInputSection`) |
| Cashu payments | `/pay` sends tokens; a received token renders as a payment chip (amount · mint, memo) with redeem-in-wallet / redeem-on-web / copy actions | Works — chip rendering restored in the parity pass | `ui/CashuTokenDecoder.kt` identical; `ui/MessageComponents.kt` (`CashuMessageContent`, `CashuPaymentChip`, `redeemCashu`) |
| Geohash location channels | Geographic chat rooms over Nostr relays, precision levels, bookmarks, globe picker | Works | `geohash/`, `nostr/` identical; `ui/LocationChannelsSheet.kt`, `ui/GeohashPickerActivity.kt`, opened from Profile and conversation headers |
| Geohash people + DMs | Participant list per location channel; tap a person to DM over Nostr | Works | `ui/GeohashPeopleList.kt`; `ChatViewModel.startGeohashDMByNickname/ByShortId` unchanged; user-sheet DM row |
| Location notes | Short notes pinned to a building-level geohash, posted/read over Nostr | Works | `nostr/LocationNotesManager.kt` identical; `ui/LocationNotesSheet.kt` + presenter; notes strip in the mesh timeline |
| Live voice (push-to-talk) | Live voice bursts on the public mesh and in DMs | Works | `features/voice/` identical; `LiveVoiceManager` foreground/visible-conversation hooks in `ui/ChatScreen.kt` match upstream |
| Voice notes | Press-and-hold recording, slide-to-cancel, waveform playback | Works | `features/voice/VoiceRecorder.kt` identical; composer microphone in `ui/InputComponents.kt` → `ChatViewModel.sendVoiceNote` |
| Image / file messages | Camera, gallery and file sending; full-screen image viewer; file viewer | Works | `features/file/`, `features/media/`, `ui/media/` presentational diffs only; composer attach cluster → `sendImageNote`/`sendFileNote` |
| Wi-Fi Aware transport | Higher-bandwidth local mesh where hardware supports it | Works — engine untouched | `wifi-aware/`, `service/UnifiedMeshService` identical; started via `startServices()` |
| Nostr transport + smart routing | Internet reach via relays; outbox queue with retry; mesh/Nostr choice per conversation | Works — engine untouched | `nostr/`, `services/MessageRouter.kt` identical; router init in `ChatViewModel` unchanged |
| Tor support | Arti routes internet traffic; header shows Tor state | Works | `net/ArtiTorManager` identical, started in `BitchatApplication.kt` (identical); toggle in `ui/AboutSheet.kt` (Advanced); `TorAwareHeaderIcon` in `ui/ChatHeader.kt` |
| Identity verification | QR verification sheet + fingerprint verification flow | Works | `ui/VerificationSheet.kt`, `ui/SecurityVerificationSheet.kt` wired from headers, network sheet, Chats home, Profile |
| Nickname | Set at onboarding; editable later | Works | `onboarding/NicknameSetupScreen.kt` (ours), `NicknameEditor` in `ui/ProfileScreen.kt` and `ui/ChatHeader.kt` → `ChatViewModel.setNickname` |
| Settings | Proof-of-work + difficulty, spam filter, Tor mode, language, app info, in-app APK update | Works — technical rows live under the About sheet's Advanced tab | `ui/AboutSheet.kt` (`PoWPreferenceManager`, `SpamFilterPreferences`, `TorPreferenceManager`, `LanguagePreferenceManager`, `ApkDownloadViewModel`) |
| Emergency wipe | Triple-tap the logo wipes all data | Works — asks for confirmation first, then the upstream wipe (plus the friend-gate stage) | `ui/ChatScreen.kt`, `ui/ChatsHomeScreen.kt` → `ChatViewModel.panicClearAllData` |
| Share BitChat (offline APK sharing) | Device hosts a Wi-Fi hotspot and serves the APK by QR/URL | Works — re-skinned only | `hotspot/HotspotActivity.kt`; launched from `ui/AboutSheet.kt` |
| Notifications | Message notifications open the right conversation | Works | `ui/NotificationManager.kt` identical; intent handling in `MainActivity.kt` unchanged |
| Foreground service | Keeps the mesh alive under Android background limits | Works | `service/MeshForegroundService` identical; started from `MainActivity` and the Nearby room |
| Wear OS companion | Watch client with shared mesh/protocol sources | Works | `wear/` file set identical; shared sources generated from `app/` (`syncSharedAppSources`) |

## Fixed before this pass (2026-12-06, discovery round)

Peer discovery was dead on real devices; three links were reconnected the
upstream way:

1. BLE scanner/advertiser handles were captured at construction and stayed
   null for the process lifetime if Bluetooth was off at that moment —
   they are now resolved at use time.
2. The permission gate demanded location permissions the platform does not
   require on Android 12+ (BLE scan is declared `neverForLocation`) — the
   gate now follows `BlePermissionRequirements`, the single source of truth
   shared with onboarding and the Nearby fix-it flow.
3. The mesh only started after the full onboarding gauntlet while the shell
   already rendered — the Nearby room now starts the transport itself when
   the environment is ready, and names the blocker (permission / Bluetooth
   off / location off) instead of claiming nobody is nearby.

The install conflict with upstream BitChat was a signature-level custom
permission both apps defined; the app now uses its own applicationId
(`com.pobitradev.bitsmsg`) and derives the permission from it.

## Restored in this pass

- **Cashu payment chips** — the decoder and the `/pay` command were intact,
  but the message renderer treated tokens as plain text. The upstream
  branch (`CashuMessageContent` + `CashuPaymentChip` + `redeemCashu`) is
  restored in `ui/MessageComponents.kt`.
- **Slash-command suggestion box** — `CommandSuggestionsBox` had been
  reduced to a no-op and `ChatInputSection` never rendered it, so commands
  only worked typed in full, undiscoverably. The box body and its
  rendering are restored (`ui/InputComponents.kt`, `ui/ChatScreen.kt`).

Both restorations are pinned by Robolectric wiring tests
(`CashuPaymentChipRobolectricTest`, `CommandSuggestionsBoxRobolectricTest`).

## Deliberate exceptions (skin, not systems)

- **Chat UI mode (Bubbles / Matrix)** — upstream offers a terminal-style
  Matrix rendering of the message list. BitsMsg keeps a single design
  language, so the message list always renders in bubble form
  (`bubbles = true` in `ui/MessageComponents.kt`) and the mode chips are
  not offered. `ChatUiModeManager` is retained but unused by the list.
  No system behaviour depends on it; restoring it is a design decision,
  not a wiring fix.
- **Slap/hug shortcut rows** — `/slap` and `/hug` are still processed by
  `CommandProcessor`; the one-tap rows in the user sheet were dropped in
  the sheet redesign. Type the command instead.
- **Command suggestions** were previously listed here as a deliberate
  hiding; the parity order reversed that, and they are restored above.

## Not applicable / nothing found

No upstream user-facing system was found that cannot work in this build.
Everything upstream ships is either running on the untouched engine or
was reconnected above. BitsMsg's own additions (torrent lane seam,
fingerprint pinning, presence sharing model) are outside this inventory
and were not extended or removed by the parity pass.
