# Companion API (PoC)

Desktop only. Disabled unless `SIMPMUSIC_COMPANION_TOKEN` is set to a secret of at least 32 characters before launch. Default port 9864; override with `SIMPMUSIC_COMPANION_PORT`. Binds only to 127.0.0.1. Restart to change configuration. Do not commit tokens.

```powershell
$env:SIMPMUSIC_COMPANION_TOKEN = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
# Launch SimpMusic from this PowerShell session, then:
$h = @{ Authorization = "Bearer $env:SIMPMUSIC_COMPANION_TOKEN" }
$base = 'http://127.0.0.1:9864/api/v1'
Invoke-RestMethod "$base/health" -Headers $h
Invoke-RestMethod "$base/player" -Headers $h
Invoke-RestMethod "$base/player/toggle" -Headers $h -Method Post
Invoke-RestMethod "$base/track/like/toggle" -Headers $h -Method Post
Invoke-RestMethod "$base/player/volume" -Headers $h -Method Post -ContentType 'application/json' -Body '{"value":0.5}'
```

GET `/health`, `/player`. POST `/player/toggle`, `/player/next`, `/player/previous`, `/player/shuffle`, `/player/repeat`, `/track/like/toggle`, `/player/seek` (value 0–100 percent), `/player/volume` (value 0–1). POST returns 202 (queued, not confirmed); poll player state to observe changes. Like is the existing SimpMusic UI action, not a guarantee of Google synchronization. No WebSocket or queue API yet.

Verify missing or invalid token gives 401, Origin header gives 403, invalid seek/volume gives 400, no track gives 409, and closing the application stops the listener. Verify basic controls, track transitions and Like state against the UI. Windows packaging and runtime tests are required before release.

## Stream Deck P0 compatibility

All ten music actions on the existing YTMD page: Track Info, Like, Shuffle, Repeat, Previous, Play/Pause, Next, Mute, Volume Down, Volume Up. HOME duplicates Track Info and Like; both must reflect the same player state.

POST `/player/mute/toggle` restores the last observed nonzero volume (defaults to 100% after restart if unknown). POST `/player/volume/up` and `/player/volume/down` adjust by 5 percentage points, clamped to 0–100%. GET `/player` includes `muted` (volume is zero). Volume updates use the existing UI event and wait for its dispatch, but state propagation may lag. Verify repeated key presses and mute restoration in Windows. The Stream Deck plugin itself is not yet implemented.
