# Vanta presence service

Vanta Client shows its icon in front of a player's name (name tag and tab list) when that
player also runs Vanta Client. A vanilla server cannot tell clients about each other, so the
client talks to a small HTTPS service. Nothing is sent unless a service address is set under
Themes, and the icon on other players only appears while a service answers.

## Requests

`POST {endpoint}/v1/presence` with `{"uuid":"<player uuid>"}` every 60 seconds while the
player is on a multiplayer server and "Share my icon" is on. The service keeps the UUID for
about two minutes.

`POST {endpoint}/v1/lookup` with `{"uuids":["...", "..."]}` (up to 40). The service answers with
any JSON that contains the UUIDs that are currently present, for example
`{"users":["..."]}`. The client treats every UUID in the body as a Vanta user for two minutes
and does not ask again about a UUID for one minute.

## What the service still has to do

- Prove the caller owns the UUID. The client does not do this yet. The usual way is Mojang's
  session check: the service hands out a one-time id, the client calls `joinServer` with it,
  and the service confirms with `hasJoined` before storing the UUID. Without it anyone can
  claim any UUID, which only costs a cosmetic icon but should be fixed before a public launch.
- Rate limit per IP and cap lookup size.
- Store nothing beyond the UUID and its expiry.
