# BitsMsg TEST signing key — debug builds only

`bitsmsg-test-keystore.b64` is the base64 encoding of a dedicated **test**
keystore (PKCS#12, alias `AndroidDebugKey`, store/key password `android` —
the standard debug-key contract). `app/build.gradle.kts` decodes it at
configuration time to `bitsmsg-test-keystore.p12` (git-ignored) and points
the `debug` signing config at it.

Why: CI runners mint a fresh debug key on every run, so each CI debug APK
carried a different signature and Android refused to install a new test
build over the previous one. With a committed test key, every debug build
carries the same certificate and test builds update in place.

Certificate SHA-256 fingerprint:
`4F:28:DC:07:DD:13:1E:24:74:F7:0E:94:51:69:01:8B:9B:4B:74:69:FA:2B:2B:4A:62:32:97:3C:9E:51:6E:98`

**This key is for sideloaded TEST builds only.** It is public by design —
anyone can extract it from any debug APK. It must never sign a release or
Play build; the Play upload key is a separate, private key that is never
committed anywhere.
