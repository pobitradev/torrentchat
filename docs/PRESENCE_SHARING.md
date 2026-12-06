# Presence Sharing

BitsMsg presence has exactly two modes — **Mesh** and **Internet** —
plus offline. When both modes reach a peer, Internet wins. Online is
always a green dot; the mode is shown by an icon badge, never by dot
colour; offline is grey.

What varies is not the modes but how much of that fact a given person
may learn about you. The owner's presence-sharing setting has exactly
three steps:

| Setting | Friends see | Everyone else sees |
| --- | --- | --- |
| **Full** (default) | Online/offline **and** the mode | Online/offline only |
| **Only Online** | Online/offline only | Online/offline only |
| **Hidden** | Nothing — you read as offline | Nothing — you read as offline |

Rules that follow from the table:

- **Strangers get an anonymous light.** A non-friend — including people
  whose requests are still waiting and people never met — never learns
  the mode. No route map for strangers.
- **Hiding is reciprocal.** The same table decides what you may see of
  a peer: if you will not show your mode, the app does not show you
  theirs; if you hide completely, you see nobody's presence either.
  One table, both directions, so the two can never drift apart.
- **Freshness.** A presence snapshot older than two minutes
  (`PresenceSharing.FRESH_WINDOW_MS`) degrades to offline before any
  detail decision — a stale "online via Internet" is never shared and
  never shown.
- **Mode detail travels encrypted.** When mode detail is shared with a
  friend at all, it is shared only over the encrypted friend channel
  (the Noise session to that friend's key), never in a broadcast a
  stranger can read. Presence in this build is derived locally from
  connection state — nothing is broadcast today — and any future
  publication must resolve its detail through the same policy gate.

Implementation: `contacts/PresenceSharing.kt` is the single policy
gate (`detailFor`, `isFresh`). Display surfaces resolve through
`ui/PeerPresence.kt` (`presenceViewFor`), which masks mode detail for
non-friends and for the owner's own Only Online / Hidden choices. The
setting itself lives on the Profile screen (`PresenceVisibilityCard`,
persisted in the `bitseed_profile` preferences).
