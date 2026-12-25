# Architecture

High-level overview of `torenta` — a media discovery and BitTorrent download manager. This
document complements [`AI_RULES.md`](../AI_RULES.md), which holds the authoritative security and
architecture **rules**; this file describes the runtime **structure and data flow**.

## Components

```
┌─────────────────────────┐        HTTP (/api/**, dev proxy)        ┌───────────────────────────┐
│  Angular 6 SPA          │  ─────────────────────────────────▶     │  Spring Boot 4.1 REST API │
│  frontend/ (:4200)      │                                         │  Java 25 (:8080)          │
│  Material, RxJS,        │  ◀─────────────────────────────────     │                           │
│  shared/dto mirrors     │            JSON DTOs                    │                           │
└─────────────────────────┘                                         └─────────────┬─────────────┘
                                                                                  │
                     ┌─────────────────┬──────────────────┬──────────────────┬─────────┴──────────┐
                     ▼                 ▼                  ▼                  ▼                    ▼
              TMDB REST API       AI provider      PirateBay scrape     bt/** engine      local filesystem
              (factual media)   (intent/ranking)       (jsoup)         (vendored)         (media library)
```

## Backend feature slices

Root package `ch.andreskonrad.torenta`. Each feature is a vertical slice
(`controller` → `service` → `dto`); see `AI_RULES.md §3`.

| Feature      | Responsibility                                                        | Notable classes                                  |
|--------------|-----------------------------------------------------------------------|--------------------------------------------------|
| `tmdb`       | Search/fetch movie & series metadata from TMDB; throttles + caches    | `TmdbService`, `RequestThrottler`                |
| `concierge`  | Extract intent, retrieve TMDB candidates, and rank/explain them       | `AiConciergeService`, `AiProvider`               |
| `torrent`    | Find torrents with ordered Pirate Bay HTML frontend failover          | `TorrentService`, `PirateBayHtmlAPI`             |
| `bittorrent` | Start/track/persist downloads via the vendored `bt` engine            | `BitTorrentService`, `Download`, `DownloadRecordStore` |
| `library`    | Model & manage the local media library (series/seasons/episodes)     | `LibraryService`, `Series`/`Season`/`Episode`    |
| `directory`  | Browse local directories/files                                        | `DirectoryService`                               |
| `preference` | Persist user preferences                                             | `PreferenceService`, `UserPreference`            |
| `recommendation` | Recommend missing library episodes and TMDB weekly trending media | `RecommendationService`                     |

Cross-cutting config lives at the package root: `TorentaApplication` (entry point) and
`CustomCacheConfig` + `CacheCustomizer` (Spring Cache). Springdoc auto-configures OpenAPI.

The concierge is a stateless two-stage flow. Spring AI first maps user text to typed,
evidence-backed `SearchIntent` criteria. An allowlisted registry validates and maps all current
movie/TV Discover filter families; cached TMDB lookups resolve names, while unresolved names remain
ranking criteria. Application code retrieves and selectively enriches a bounded factual candidate
set, then Spring AI ranks only those candidate IDs. Ollama and OpenAI are selected at startup behind
`AiProvider`. No torrent or download service is exposed to the model. See
[`AI_CONCIERGE.md`](AI_CONCIERGE.md) for the full sequence and configuration.

## Vendored library

`src/main/java/bt/**` is a **third-party BitTorrent library** (see the references in
`README.md`). It is wired via Guice and consumed by the `bittorrent` feature. **Do not refactor,
reformat, or clean it up** — only touch it for a deliberate, user-approved integration fix
(`AI_RULES.md §3.2`).

## Typical request flow (download a series episode)

1. **Discover** — SPA calls `TmdbController` → `TmdbService` fetches metadata from TMDB
   (throttled by `RequestThrottler`, cached via `@Cacheable`).
2. **Find torrent** — SPA calls `TorrentController` → `TorrentService` → `PirateBayHtmlAPI`.
   The provider tries the saved public HTTPS frontend followed by distinct built-in fallbacks,
   validates the result-page structure, persists the first working frontend through
   `PreferenceService`, and parses its HTML with jsoup into `TorrentEntry` DTOs.
3. **Download** — SPA calls `BittorrentController` → `BitTorrentService` starts a `Download`
   driven by the vendored `bt/**` engine; progress is exposed as `DownloadState`. Every download is
   durably recorded by `DownloadRecordStore` as `<download-root>/.torenta/downloads/<stable-id>/download.json`
   (a `DownloadRecord`, atomically written) plus a `payload/` staging directory that the engine
   downloads into — the on-disk record, not the in-memory map, is the source of truth. The stable
   id is a SHA-256 digest of the magnet link (`DownloadIdGenerator`). On successful completion,
   `BitTorrentService` copies the staged payload into the validated final destination (overwriting
   existing files), persists the finished manifest, and only then deletes the staging directory,
   so a crash mid-copy is safe to retry. On application startup, `DownloadRecordStore.recoverAll`
   reconciles every record: `STARTED` becomes `PAUSED` (its engine session is gone), and `FINISHED`
   records are re-verified against their manifest, becoming a restartable `FAILED` if any final file
   is missing. Failures and downloads whose processing chain terminates before completion are
   reported as `DownloadState.FAILED` with an `errorMessage` and a `DownloadFailureKind` (whether a
   restart is possible) on `DownloadDto`. A download that finds no peers within
   `Download.PEER_DISCOVERY_TIMEOUT_IN_MS` is also reported as `FAILED` instead of sitting at 0 %
   forever. Beyond starting and listing downloads, `BittorrentController` exposes `pause`, `restart`,
   `stopAndDelete` (stops the engine and deletes only the files this download owns — its staging
   directory and finished manifest — leaving every sibling file and folder untouched), and `remove`
   (finished downloads only; deletes metadata but keeps the final media). Each `DownloadDto` carries
   backend-computed `DownloadActionCapabilities` so the UI never has to infer which actions are safe
   from a generic state. `BitTorrentService.shutdown()` (`@PreDestroy`) pauses and persists every
   running download before the process exits. `DefaultBitTorrentClientFactory` attaches every
   client to one application-scoped `BtRuntime`, so concurrent downloads share the listener,
   selector, peer registry, executors, and bounded global connection/I/O limits. The factory shuts
   that runtime down after the service has stopped its clients. `BitTorrentService` sets the
   engine's acceptor address from `RoutableAddressResolver`, because the vendored default picks the
   first non-loopback IPv4 address of any interface (often a Hyper-V/WSL/VPN adapter with no
   internet route). Session snapshots are sampled once per second; `DownloadRecordStore` coalesces
   progress per download on one bounded background writer while lifecycle transitions remain
   immediate atomic writes. Lifecycle writes supersede queued progress, shutdown flushes the latest
   snapshot, and generation checks prevent late callbacks from recreating deleted records.
   `DownloadMetrics` exports low-cardinality Actuator counters, gauges, and milestone timers under
   `torenta.bittorrent.*`; download ids are correlation keys only and never metric tags. The
   vendored tracker integration supports UDP and HTTP(S), filters unsupported URLs from mixed BEP 12
   tiers without discarding usable trackers, follows BEP 15 UDP retransmission timing, and honors
   the configured outbound TCP connection timeout. HTTP announces reject non-public destinations
   and HTTPS downgrades, follow at most three redirects, and read at most 1 MiB per response. Payload
   storage avoids per-block `DSYNC`; the measured local 16 KiB write workload was substantially
   faster with buffered channels. A graceful pause forces and closes each payload file before
   persisting verified-piece resume data. Restart trusts it only when torrent identity, piece count,
   file identity, size, and nanosecond mtime all match; incompatible, changed, malformed, and
   version-1 records fall back to full piece hashing. The preferred incoming port is 6891; a
   pre-bound OS-assigned fallback is retained and advertised when 6891 is occupied.
4. **Library** — completed media is surfaced through `LibraryService`/`DirectoryService`.
5. **Recommend** — the Recommendations page calls `RecommendationController` →
   `RecommendationService`, which by default lists series folders under
   `<download-root>/Series` touched within the last 14 days (`days` query param; `0` scans the
   whole library instead). The filter checks *directory* mtimes, not file mtimes — BitTorrent
   downloads and archive extraction routinely preserve old file timestamps — via
   `DirectoryService.getSeriesNamesModifiedWithin`/`getAllSeriesNames`, trading completeness for
   speed on very large libraries. Each candidate series is resolved via `LibraryService`, and up
   to 3 missing aired episodes are returned per series (chronologically, spanning into the next
   TMDB season even if it has no local folder yet), each carrying the raw TMDB series/episode
   objects so the frontend can start a download without another round trip. The response
   (`RecommendationResultDto`) also reports how many series folders were scanned and lists any
   that could not be resolved to a TMDB show, so a user can tell "nothing missing" apart from
   "couldn't check this" from the UI alone. Results are cached
   (`CustomCacheConfig.RECOMMENDATION_CACHE_NAME`) and evicted every 5 minutes. Each recommended
   series card additionally has its own `SeriesTorrentsComponent`, which lazily searches
   `TorrentService` (same `<series> S0xE0y` query convention as the Search page) for the top 3
   trusted/VIP torrents by seeders and can start a download directly from the page.
   Independently, `/api/recommendation/trending` combines TMDB's weekly movie and TV trending feeds,
   preserves their ranking, and returns the first 10 of each. The SPA loads this once per page visit,
   separately from the filesystem scan, and only fetches full TMDB details plus torrent choices when
   the user opens a title's wide Material download dialog. Movies use the existing title query and
   movie folder; series use a `<title> complete` pack query and download to the series root.
   Trending TMDB calls use the existing hourly TMDB cache and never use torrent seeders to reorder
   the feed. Before returning the feed, the service removes series whose first air date is in the
   future and movies without a past TMDB Digital, Physical, or TV release-date event, so cinema-only
   titles are not offered for download. It also checks `DirectoryService`'s normalized series and
   movie/year paths first and excludes titles already represented in the local library.

## Frontend

Angular 6 SPA under `frontend/src/app/`. Feature folders each have components and a
`*.service.ts` (`@Injectable({ providedIn: 'root' })`) that calls the backend under `api/...`
(dev proxy in `frontend/proxy.conf.json`). Shared DTO interfaces in
`frontend/src/app/shared/dto/**` **mirror the backend DTOs** — keep them in sync when changing an
endpoint (`AI_RULES.md §3.5`).

## Configuration

TMDB and OpenAI API keys are loaded dynamically from the application's user preferences. AI
provider/model settings and non-secret endpoint configuration are injected from the tracked
`application.properties`. See `AI_RULES.md §1` for the rules that keep secrets out of application
configuration.
