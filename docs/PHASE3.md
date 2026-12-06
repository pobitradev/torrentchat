# Phase 3 — The Torrent Lane (Internet transport) and AlterSend

Status: design locked 2026-12-06; Slice 1 (transport seam) implemented
with this document. Slices 2+ are specified here but not yet built.

Phase 2 froze the interface and the presence model
(`docs/PRESENCE_SHARING.md`). Phase 3 makes the systems work: a second
internet lane — the **torrent lane** — that lets two friends find each
other and exchange ordinary BitChat packets over the internet with no
server, no relay account, and no central directory. Presence gains a
publication path that honours the Phase 2 policy gate exactly. File
transfer over the lane (**AlterSend**) is outlined in §7 and lands in a
later slice.

Torrent is **not** a third presence mode. Presence stays Mesh /
Internet; the torrent lane is a sub-route of Internet, surfaced per
message as the route label "Internet · Torrent"
(`ui/MessageRoute.kt`, `MessageRoute.INTERNET_TORRENT`).

---

## 1. How messages move today (the seam Phase 3 plugs into)

- Every transport implements `mesh/MeshTransport.kt`:
  `broadcastPacket(RoutedPacket)`, `sendPacketToPeer(peerID, packet)`,
  optional exact-link send, transfer cancel, address/debug queries.
  Each transport owns a `MeshCore`, constructed with that transport
  (BLE in `BluetoothMeshService`, Wi-Fi Aware in
  `WifiAwareMeshService.WifiAwareTransport`); cores bridge broadcasts
  through `service/TransportBridgeService`.
- Inbound, a transport decodes wire bytes to a `BitchatPacket` and
  calls `MeshCore.processIncoming(packet, peerID, relayAddress,
  ingressLinkID)`. Everything above that line — peer management,
  gossip sync, packet processing — is transport-agnostic.
- Encryption is likewise transport-agnostic. Private traffic is
  `MessageType.NOISE_HANDSHAKE` / `NOISE_ENCRYPTED` packets carrying a
  Noise XX handshake (`Noise_XX_25519_ChaChaPoly_SHA256`,
  `noise/NoiseSession.kt`) and then session ciphertext. The handshake
  already runs unchanged over BLE and Wi-Fi Aware. **The torrent lane
  therefore needs no new cryptography of any kind**: it is a third
  carrier for the same packets, and the existing peer-ID binding
  (`docs/NOISE_PEER_ID_BINDING.md`: peerID = first 8 bytes of
  SHA-256(Noise static public key), hex) applies verbatim.
- The current internet lane is Nostr (`nostr/NostrTransport.kt`):
  gift-wrapped private messages via public relays, optionally routed
  over Tor by the Arti SOCKS provider (`net/ArtiTorManager.kt`). It
  stays. The torrent lane is the serverless complement: it works when
  relays are blocked or unwanted, at the cost of the limits in §5.

## 2. Engine choice

One engine, picked after evaluating the concrete options:

### Chosen: libtorrent via jlibtorrent (FrostWire)

- **What:** `com.frostwire:jlibtorrent` (Java/SWIG binding) plus the
  per-ABI native artifacts `jlibtorrent-android-arm`,
  `-android-arm64`, `-android-x86`, `-android-x86_64`. Current 2.x
  line wraps libtorrent 2.x.
- **License:** the binding is MIT; libtorrent itself is BSD-3-Clause.
  Both are compatible with this project's GPL distribution.
- **Why this one:**
  - It is the only maintained Android-packaged binding of the
    reference Mainline DHT implementation. The DHT is not a side
    feature — BEP 5 peer rendezvous (`dhtAnnounce` / `dhtGetPeers`)
    and BEP 44 signed mutable items (`dhtPutItem` / `dhtGetItem`) are
    first-class `SessionManager` calls, and both are load-bearing in
    §3/§4.
  - Battle-tested at consumer scale (FrostWire's own Android app) on
    exactly our ABIs.
  - UPnP / NAT-PMP port mapping and uTP come with the session, which
    is the difference between a design and a NAT workaround (§5).
- **Costs, stated plainly:**
  - The 2.x artifacts are published to FrostWire's own Maven
    repository, **not** Maven Central. Adopting it means adding that
    repository to `settings.gradle.kts` (content-filtered to
    `com.frostwire`) — a supply-chain decision for the maintainer,
    taken in Slice 2, not silently.
  - This build uses dependency locking (`settings-gradle.lockfile`)
    and dependency verification (`gradle/verification-metadata.xml`).
    Adding the engine requires regenerating both with a real Gradle
    run. Slice 1 therefore adds **no** dependency: it builds the seam
    against a pure-Kotlin engine interface, and the production binding
    lands in Slice 2 together with the lockfile/verification update.
  - Native size is several MB per ABI, and 16 KB page-size compliance
    of the pinned build's `.so` files must be verified before any
    release build ships the lane (the same check the Arti AAR passed).

### Evaluated and not chosen

- **the8472/mldht** — a complete pure-Java Mainline DHT with BEP 44,
  GPLv2+. Rejected as the primary: it is a desktop/daemon codebase
  with no maintained Android packaging and no Maven artifact, so
  adopting it means vendoring and maintaining a fork. It remains the
  fallback if the FrostWire repository is unacceptable.
- **Arti onion services** — Arti is already in the tree, but only as a
  SOCKS *client* for routing Nostr traffic; the pinned build exposes
  no onion-service hosting API to the app, and Tor latency/battery
  make it a poor primary data plane. Tor stays as the Nostr lane's
  underlay.
- **A hand-rolled Kademlia DHT** — rejected outright. A DHT is
  security-critical routing code; the project's rule is proven
  components, no home-grown substitutes.

## 3. Rendezvous: how two friends find each other

Identity facts both friends already hold after FriendGate acceptance:
each other's Noise static public key (bound to the peerID) and each
other's Ed25519 signing public key (packet signatures). Nothing new is
exchanged to enable the lane.

- **Rendezvous hash (BEP 5 target, 20 bytes):**
  `SHA-1("bitsmsg-rendezvous-v1" || min(signA, signB) || max(signA, signB))`
  over the two friends' Ed25519 signing public keys, byte-ordered so
  both sides derive the identical hash (`torrent/TorrentKeys.kt`,
  golden vectors in `TorrentKeysTest`). Only the two friends can
  compute it: a stranger who somehow learned one public key still
  lacks the other, so the swarm cannot be enumerated for "is user X
  online" by third parties.
- **Announce/lookup:** while the lane is running, the app announces
  itself under the rendezvous hash of every accepted friend
  (`dhtAnnounce`) and looks friends up under the same hashes
  (`dhtGetPeers`). An announce is the *only* presence fact the swarm
  itself ever learns, and it is visible only to someone who can
  already compute that pairwise hash — i.e. the friend.
- **Data plane:** a lookup returns candidate endpoints (IP/port). The
  lane opens a TCP stream to the first reachable one (libtorrent's
  session attempts UPnP/NAT-PMP mapping for our listen port) and
  exchanges length-prefixed frames, each frame being one
  `BitchatPacket.toBinaryData()`. From MeshCore's perspective nothing
  is special: handshake packets flow, a Noise XX session is
  established exactly as on BLE, and `NOISE_ENCRYPTED` packets follow.
  The lane never sees plaintext and never terminates encryption.

## 4. Offline delivery: the BEP 44 mailbox

A direct stream needs both friends online. For one small packet to an
offline friend, the lane uses BEP 44 mutable items as a mailbox:

- **Target:** `SHA-1(senderSignPub || "bitsmsg-mail-v1:" || recipientPeerID)`
  (BEP 44 target derivation, `TorrentKeys`). The item is signed by the
  sender's Ed25519 key, so storage nodes and the recipient can verify
  authorship; the sequence number is the sender's per-friend counter.
- **Value (≤ 1000 bytes, the BEP 44 limit):** one complete
  `NOISE_ENCRYPTED` packet, binary. The mailbox therefore only ever
  holds ciphertext produced by an already-established Noise session —
  typically a delivery/read receipt or a short message. Anything
  larger, and anything needing a *new* handshake, waits for a stream
  or falls back to the Nostr lane.
- **Honesty box:** DHT items are best-effort. Storage nodes expire
  them (order of hours), the sender republishes while online, and
  there is **no delivery guarantee and no delivery receipt from the
  DHT itself** — the receipt, when it comes, is the friend's ordinary
  in-protocol one. The mailbox is an optimisation, never the only
  path.

## 5. What the lane cannot do (limits, not footnotes)

- **NAT:** two friends both behind symmetric NAT / CGNAT with no
  successful port mapping may never connect directly. The mailbox
  (§4) and the Nostr lane are the fallbacks; the lane fails closed
  (`sendPacketToPeer` returns `false`) rather than pretending.
- **Battery/radio:** participating in the DHT costs keepalive traffic.
  The lane runs only inside the existing foreground service, follows
  the same dormant behaviour the Arti manager already implements for
  background state, and is off until the user enables Internet-mode
  reachability. It is not an always-on background daemon.
- **Bootstrap:** the DHT bootstraps from the public Mainline bootstrap
  nodes. On networks that block UDP or those nodes, the lane simply
  never becomes ready; mesh and Nostr are unaffected.
- **Latency:** DHT lookups take seconds, not milliseconds. The lane
  is for reachability, not for interactive-feeling first contact;
  once a stream is up, per-message latency is ordinary TCP.
- **Metadata:** DHT storage/lookup nodes learn that *some* node asked
  about a hash. Because rendezvous hashes are pairwise (§3), they do
  not learn whose hash it is — but the design does not claim the DHT
  is an anonymity network. Users who need that use Nostr-over-Tor.

## 6. Presence publication over the lane

Phase 2's rule stands verbatim: **mode detail travels only inside the
encrypted friend channel** (`PresenceSharing.detailFor` is the gate).
The lane publishes presence in two tiers, both pairwise:

1. **Swarm tier (no detail).** For each accepted friend, the owner
   publishes a BEP 44 presence item — target
   `SHA-1(ownerSignPub || "bitsmsg-presence-v1:" || friendPeerID)`,
   signed by the owner — whose value is only
   `{version, timestamp}`: proof of liveness, no mode, no endpoint
   beyond what the announce already reveals. Publication is decided
   per friend by `torrent/TorrentPresenceGate`, which delegates to
   `PresenceSharing.detailFor`:
   - detail `FULL` or `ONLINE_ONLY` → the item may be published
     (it carries no more than online/offline, which both settings
     grant friends);
   - detail `NONE` (owner Hidden) → **nothing is published**, and the
     owner also stops announcing under that friend's rendezvous hash;
   - non-friends have no pairwise target at all — there is nothing a
     stranger can look up. Strangers continue to get exactly what
     Phase 2 gives them: nothing from this lane.
   Readers apply `PresenceSharing.isFresh` to the timestamp; a stale
   item degrades to offline before any display decision, exactly as
   the policy doc requires.
2. **Detail tier (in-band).** The mode itself (Mesh / Internet, and
   which sub-route) is sent only as a `TorrentPresenceRecord`
   (10-byte encoding, golden vector in `TorrentPresenceTest`) inside
   an established Noise session over whatever lane is up. The gate
   emits a record only when `detailFor` returns `FULL` **and** the
   snapshot is fresh; under `ONLINE_ONLY` the friend learns
   online/offline from tier 1 and never receives a record.

Reciprocity is inherited, not re-implemented: the same
`detailFor` table decides what this device publishes and what it may
display of a peer, so the two directions cannot drift apart.

## 7. AlterSend (file transfer) — outline, later slice

AlterSend reuses the existing file-transfer envelope
(`docs/file_transfer.md`: `FILE_TRANSFER` payloads inside
`NOISE_ENCRYPTED` packets, v2 envelope, bounded fragmentation) and
changes only the carrier:

- Small files that fit the established private-media fragment bound
  (256 final fragments) go over the lane's stream as ordinary packets;
  `MeshTransport.cancelTransfer` maps to stream teardown, matching
  the Wi-Fi Aware transport's behaviour.
- Large files use a per-transfer private torrent: the sender creates
  a torrent whose infohash is shared with the friend **inside** the
  Noise session (never in the DHT, never announced publicly), the
  receiver joins by infohash, and libtorrent's piece transfer — the
  thing it is actually for — moves the bytes with per-piece hashes.
  Completion is confirmed in-band; the torrent is destroyed by both
  sides. Piece hashes authenticate the file structure, and the
  in-band infohash exchange over the Noise session authenticates the
  source; the file content itself is additionally carried as today
  (private-media encryption policy unchanged).
- The mailbox (§4) is never used for file data.

## 8. Slice plan

- **Slice 1 (this commit set):** the seam. `torrent/TorrentEngine`
  (engine interface), `torrent/TorrentKeys` (derivations + golden
  vectors), `torrent/TorrentLaneTransport` (a `MeshTransport` with id
  `TORRENT`, unicast-only, fail-closed), `torrent/TorrentPresenceGate`
  + presence record codec (policy wiring, golden vector), and
  `torrent/UnavailableTorrentEngine` — the production engine until
  Slice 2, which refuses to start so the lane can never fake
  reachability. JVM tests prove the seam end-to-end over an in-memory
  loopback engine: two lanes complete a real Noise XX handshake and
  exchange an encrypted text message. No service wiring, no UI
  changes, no new dependencies.
- **Slice 2:** jlibtorrent adoption — settings repository addition
  (maintainer-approved), lockfile + verification-metadata
  regeneration, `JLibTorrentEngine` implementing `TorrentEngine`,
  foreground-service lifecycle next to the Wi-Fi Aware service, and a
  dedicated `MeshCore` for the lane. Mesh Lab validation on physical
  devices per the repo's transport-change rules.
- **Slice 3:** mailbox + presence publication against the live DHT;
  route-evidence wiring so `MessageRoute` resolves
  `INTERNET_TORRENT` from lane evidence instead of the test override,
  and swarm reachability folds into `ConversationSummary.peerPresence()`
  at the seam `ui/PeerPresence.kt` already reserves.
- **Slice 4:** AlterSend (§7).
