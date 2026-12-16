# Companion API

## Windows: client authorization (authVersion 2)

Enable Companion API in Settings, then enable Companion Authorization. In the Stream Deck Property Inspector click Authorize. Compare the six-digit confirmation code with the pending request in SimpMusic, then approve or deny it. A request expires after 60 seconds; the enrollment window closes after five minutes or the first successful approval. Existing grants survive application restarts. Revoke individual grants in Settings.

The listener is restricted to 127.0.0.1; requests with an Origin header are rejected. The Windows discovery file at `%LOCALAPPDATA%\m4rshal\SimpMusic\companion.json` contains only enabled, port and authVersion. The server stores SHA-256 hashes and companion metadata in authorized-companions.json. The Rust client stores its own credential in streamdeck-credential-v2.txt in the same local user directory. This relies on inherited Windows directory permissions; it is not encrypted with DPAPI or a security boundary against other same-user processes. Client identity metadata is self-reported; verify the confirmation code before approving.

## API

POST /api/v1/auth/request: JSON appId, appName, appVersion. Returns 202 with a pending credential and code only while enrollment is enabled. The credential is unusable until the corresponding request is approved in Settings. All player endpoints require Bearer authentication. Player endpoints and volume semantics are unchanged.

Windows authVersion 2 does not accept the old shared token or a developer token from the environment. Non-Windows legacy developer mode remains available with SIMPMUSIC_COMPANION_TOKEN and SIMPMUSIC_COMPANION_PORT. The former Windows build can be used by restarting it and its matching plugin; it will rewrite its legacy discovery configuration, so enrollment must be tested using matched versions.

## QA

Verify approval, denial, expiration, unauthorized requests, Origin rejection, restart persistence, individual revocation, re-enrollment and all ten player controls. The new authorization implementation has not yet been tested on Windows.
