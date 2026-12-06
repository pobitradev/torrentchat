# Identity Pinning (Fingerprint TOFU)

A @handle is a claim, not an identity. Any key can sign any handle, so
the same handle can legitimately appear under two different
fingerprints — the same person on a reinstalled app — or under one
legitimate fingerprint and one impostor's. The fingerprint (SHA-256 of
the peer's Noise static public key, the fingerprint the rest of the
app already displays) is the real identity; the handle is only how a
person is found. Pinning is how the app remembers which key a handle
was, so a change is seen as a change.

## The model: trust on first use

- **Pin at friendship.** When a friendship forms through the friend
  gate — a request accepted in either direction, including mutual
  acceptance — the fingerprint presented at that moment is pinned to
  the handle. If no fingerprint was presented, the first fingerprint
  observed for the friend afterwards becomes the pin.
- **Compare every sighting.** Whenever a surface sees a known handle
  together with a fingerprint (the private chat, the conversation and
  people lists, an incoming request), the sighting goes through the
  gate's observation point (`FriendGate.observeFingerprint`). A match
  is unremarkable. A difference is recorded as a *pending change*.
- **Never re-pin silently.** A pending change never overwrites the
  pin. While it stands, the handle's trust reads `CHANGED` and every
  surface that shows the conversation warns: the request row, the
  conversation row, the people list, and the chat itself — where the
  privacy pill carries its warning state, a banner names the problem,
  and the trust dialog explains both fingerprints (pinned vs seen
  now) in plain words.
- **Only the user re-pins.** The dialog's explicit "Same person — use
  the new fingerprint" is the one action that moves a pin
  (`FriendGate.acceptChangedFingerprint`). Dismissing the dialog
  changes nothing: the warning persists until the re-pin, or until
  the pinned key is seen again — which clears the pending change on
  its own, since the key in front of the user is the pinned one.
- **Pins outlive relations.** Removing a friend, declining a request,
  or blocking does not erase a pin. A handle that returns wearing a
  different key is recognised as changed, not greeted as a stranger.
  Only the panic wipe forgets pins — they live in the same friend
  store it deletes.
- **Fail closed.** A malformed fingerprint is never pinned, held, or
  stored. An unknown handle records nothing when observed: merely
  being near a stranger creates no records. A blocked handle reports
  no trust state at all.

## The limit, stated plainly

First contact is unverifiable by design. Before any pin exists there
is nothing to compare against, and no server or directory vouches for
a key — that is the price of having no server. What the app can do at
first contact is show the fingerprint (on the request row and the
profile) so the two people can compare it over a channel they already
trust — a call, in person, another app. Once compared and accepted,
the pin makes every later change visible. TOFU does not prove the
first key was the right person; it proves every later key is the same
one, and says so loudly when it is not.

## Implementation

- `contacts/FingerprintPinning.kt` — the `FingerprintTrust` states
  (`UNKNOWN` / `UNPINNED` / `MATCH` / `CHANGED`) and the single
  normalization/validation point for fingerprints.
- `contacts/FriendGate.kt` — pinning rides the gate's records:
  transition methods accept an optional fingerprint, and
  `observeFingerprint` / `fingerprintTrust` /
  `acceptChangedFingerprint` are the whole API. Messaging permission
  is unchanged: it is still exactly friendship-and-not-blocked. A
  pending change marks trust visibly; it does not silently open or
  close the gate.
- `contacts/FriendRelation.kt` — the record carries
  `pinnedFingerprint`, `pendingFingerprint`, and
  `lastSeenFingerprint` beside the relation state.
- `contacts/FileFriendStore.kt` — format v2 persists the three
  fields; v1 files load pin-free and upgrade on the next write.
- UI — `ui/RequestsScreen.kt` (fingerprint and warning lines on
  request rows), `ui/MeshPeerListSheet.kt` (warning strip on
  conversation rows, warning mark in the people list, pill warning
  state + banner + verdict dialog in the private chat), and
  `ui/BitSeedComponents.kt` (`NoServerPill` warning state,
  `TrustDetailsDialog` fingerprint-warning form,
  `FingerprintChangedBanner`).
