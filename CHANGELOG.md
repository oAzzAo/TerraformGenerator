# Changelog

## 22.1.0 - Folia compatibility (1.21.x)

- Add Folia scheduler bridge (`FoliaCompat`) with reflection to avoid Paper compile deps.
- Route queued block updates through region/global schedulers on Folia.
- Send command feedback on the player’s region thread to respect Folia threading.
- Mark plugin as `folia-supported: true` and update `api-version: 1.20`.
- Confirmed version mapping includes 1.21.8 → `v1_21_R5`.

