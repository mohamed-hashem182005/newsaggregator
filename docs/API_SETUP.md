# API setup

**Implemented in Phase 3; updated through Phase 7.** This guide covers credentials, provider
selection, curated topics, and what the application does when keys are missing. Plan limits were
verified on 16 December 2026 — see [`API_RESEARCH.md`](API_RESEARCH.md) for the comparison behind
these choices.

---

## Default: no credentials needed

The application runs with **sample data** out of the box:

```bash
mvn clean javafx:run
```

`NewsProviderFactory` sees no keys, installs `MockNewsProvider`, and the status bar names the source
as sample data. Nothing contacts the network, so a fresh clone works offline. Sample articles are
explicitly fictional, link to `example.com`, and never mix with a live feed.

---

## Choosing providers

| Credentials present | Providers used |
|---|---|
| none | `MockNewsProvider` (sample data) |
| `GNEWS_API_KEY` | `GNewsProvider` |
| `GUARDIAN_API_KEY` | `GuardianNewsProvider` |
| both | `GNewsProvider`, then `GuardianNewsProvider` |

The mock provider is **never blended into a live feed**. The decision is made once at startup by
`NewsProviderFactory` and registered with `NewsDataFetcher`.

---

## Obtaining keys

### GNews (primary)

1. Create an account at <https://gnews.io>.
2. Copy the API token from the dashboard.
3. Free tier: **100 requests/day, 10 articles/request, 12-hour delay, non-commercial use only**.
   Do not present its articles as real-time.
4. Quota exhaustion is reported as HTTP **403**; the client maps that to `QUOTA_EXCEEDED` and does
   not retry, because retrying only wastes the rest of the day's allowance.

### The Guardian (second live provider)

1. Register at <https://open-platform.theguardian.com/access/>.
2. Use the **Developer** key for non-commercial use.
3. Free tier: **500 requests/day, 1 call/second**, no freshness delay, richer metadata.
4. Guardian content requires its attribution and branding terms. The application always shows the
   source name and links to the original article.

---

## Supplying the keys

Resolution order, highest priority first:

1. Environment variables
2. `./config.local.properties` (git-ignored)
3. `~/.newsaggregator/config.local.properties` (git-ignored)

### Environment variables

PowerShell:

```powershell
$env:GNEWS_API_KEY = "your-gnews-key"
$env:GUARDIAN_API_KEY = "your-guardian-key"
mvn clean javafx:run
```

CMD:

```bat
set GNEWS_API_KEY=your-gnews-key
set GUARDIAN_API_KEY=your-guardian-key
mvn clean javafx:run
```

bash/zsh:

```bash
export GNEWS_API_KEY="your-gnews-key"
export GUARDIAN_API_KEY="your-guardian-key"
mvn clean javafx:run
```

### Local file

Copy the example and fill in only the keys you have:

```bash
cp config.local.properties.example config.local.properties
```

```properties
gnews.api.key=your-gnews-key
guardian.api.key=your-guardian-key
```

`config.local.properties` is listed in `.gitignore` and must never be committed.

---

## Security rules enforced by the code

- Keys are read only by `ApiKeys`; no class hard-codes or logs a value.
- `ApiKeys.toString()` prints provider names only (`ApiKeys[gnews, guardian]`).
- `ApiRequest.describe()` redacts `apikey`, `api-key`, `api_key`, `key`, `token` and
  `access_token`, so logs contain the path and ordinary parameters but never the credential.
- API requests are logged by provider name, status code and retry delay — never by full URL or
  response body.
- Credentials are not stored in SQLite, FXML, CSS, or `app.properties`.

If a key is ever committed by accident, rotate it at the provider. Removing the commit is not
enough.

---

## Behaviour and failure modes

`NewsApiClient` is the only class that talks HTTP:

| Condition | Reason | Retried? | User-facing message |
|---|---|---|---|
| Connection failure | `NETWORK` | yes, 3 attempts | "Network problem while contacting …" |
| Request timeout (10 s) | `TIMEOUT` | yes | "Network problem while contacting …" |
| HTTP 5xx | `SERVER_ERROR` | yes | "… is having server trouble." |
| HTTP 429 | `RATE_LIMITED` | yes, honours `Retry-After` | "… is receiving too many requests." |
| HTTP 403 | `QUOTA_EXCEEDED` | no | "The daily request limit for … is used up." |
| HTTP 401 | `UNAUTHORIZED` | no | "… rejected the API key." |
| Malformed / empty body | `BAD_RESPONSE` | no | "… returned something the app could not read." |
| No key | `NOT_CONFIGURED` | no | "… is not configured." |

Backoff is exponential (500 ms, 1 s, 2 s …) capped at 30 s. A configured client also enforces a
**one request per second** floor, matching Guardian's free-tier limit, so parallel calls cannot
trigger a 429. Provider responses are cached for 10 minutes by `NewsDataFetcher`; the Refresh action
calls `NewsService.refresh()` to bypass that cache.

When several providers are configured, `NewsDataFetcher` merges their results, de-duplicates by
canonical article URL, sorts newest first, and only surfaces an error if **no** provider answered.

---

## Curated topics (Middle East)

Discover includes a **Middle East** card in addition to the canonical sections. Plain keyword search
for "Middle East" on Guardian can match unrelated stories that happen to contain "middle" or
"east", so the topic calls `GuardianNewsProvider.newsByTopic("middle-east", query)` instead, which
requests:

```text
https://content.guardianapis.com/search
  ?api-key=<key>
  &tag=world/middleeast
  &page=1&page-size=20&order-by=newest
  &show-fields=trailText,headline,byline,thumbnail
```

`NewsService.newsByTopic(...)` and `NewsDataFetcher.newsByTopic(...)` handle the topic feed; the
Home preference filters are not applied to explicit topic browsing. Providers without topic support
(GNews and the sample provider) inherit the default `newsByTopic` returning an empty list, so with
only GNews configured the topic screen shows the friendly empty state. Unknown or blank topics
never make a network request.

---

## Pagination and limits

- `NewsQuery` validates page (≥ 1) and page size (1–100).
- GNews requests are clamped to 10 articles, Guardian's to 50.
- GNews receives `page` directly; Guardian receives `page` and `page-size`.
- Guardian is English-language and has no country filter, so language/country preferences are not
  sent to it; the UI must not imply otherwise.

---

## Testing without the network

Unit tests never call a live API:

- `NewsApiClientTest` scripts `TestTransport` responses to exercise status mapping, retries,
  `Retry-After`, throttling and malformed payloads.
- Provider tests map checked-in fixtures in `src/test/resources/fixtures/`.
- `MockNewsProviderTest` uses a fixed `Clock`, so dates and ordering are deterministic.

```bash
mvn clean test
```

If a test ever needs a real response, capture it once into a fixture instead of calling the
provider from the test suite.

---

## Troubleshooting

| Symptom | Likely cause |
|---|---|
| "Sample data" shown despite setting a key | Key set in a different shell, or the IDE was launched before the variable existed. Restart the process. |
| `UNAUTHORIZED` | Wrong key, or a GNews/Guardian key used with the other provider. |
| `QUOTA_EXCEEDED` | Daily allowance used. GNews resets at 00:00 UTC. |
| `RATE_LIMITED` | Guardian's 1 call/second exceeded from outside this app, or another client shares the key. |
| Empty results, no error | The provider returned no matches for the query. Try a broader keyword. |
| 12-hour-old GNews timestamps | Expected on the free tier; the UI shows the article's own date. |
