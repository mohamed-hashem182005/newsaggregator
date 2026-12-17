# API research — Phase 1

**Verified: 16 December 2026** against the providers' own pricing/access pages.
Plan limits change without notice — re-verify before any public release.

This document records the comparison behind the provider choice. Implementation details live in
`docs/API_SETUP.md` (Phase 3).

---

## Summary

| | **GNews** | **The Guardian Open Platform** | **NewsAPI** | **RSS** |
|---|---|---|---|---|
| Free tier | Yes, **non-commercial only** | Yes, **non-commercial key** | Yes, **development/testing only** | Yes (per publisher) |
| Free request limit | 100 / day | 500 / day, 1 call/sec | 100 / day | None imposed by provider |
| News freshness | **12-hour delay** | **Real-time** | **24-hour delay** | Whatever the feed publishes |
| Articles per request | 10 (free) | 50 (`page-size`) | 100 | Feed-defined (10–50) |
| Full article text | No — cut to 250 chars | **Yes** | No | Summary only |
| History window | Last 30 days | Full archive (~1.9M items) | Last month | Feed window |
| Source coverage | 80,000+ | Guardian only | 80,000+ | One per feed |
| Search | Keyword + category + country + language | Keyword + tag + section | Keyword | None (client-side only) |
| Category filtering | Yes (`category` param) | Yes (sections/tags) | Yes | No |
| Images | Yes (`image` URL) | Yes (media fields) | Yes (`urlToImage`) | Often via `<enclosure>` |
| API key | Required | Required | Required | None |
| Commercial use | Paid plan from €49.99/mo | Custom commercial key | Paid plan from $449/mo | Depends on publisher |

## Decision

1. **`GNewsProvider` — primary**, as the PRD recommends for a multi-source prototype.
   Free tier suits an academic demo: 100 requests/day, 10 articles/request, real images and
   metadata, keyword + category + country + language support.

2. **`GuardianNewsProvider` — second provider, built in the same phase as GNews.**
   Stronger than the PRD's "optional" framing suggests: 5× the daily requests, no freshness
   delay, full article text, and a real archive. It also gives the provider abstraction a second
   live implementation, which is exactly what proves the normalization layer is not shaped
   around one vendor's JSON.

3. **`MockNewsProvider` — always available.** Ships deterministic sample articles so the app
   demonstrates fully with **no credentials and no network**. This is the default when no key is
   configured, so `mvn clean javafx:run` never shows an error on a fresh clone.

4. **RSS — deliberately out of scope for now.** Parsing feeds is easy but each publisher imposes
   its own copyright terms, and it adds an XML parser path without improving the demo. Revisit
   only if asked.

## Constraints this places on the implementation

- **Never present delayed articles as real-time.** GNews free articles are up to 12 hours old and
  NewsAPI's are 24 hours old. The UI will show the article's own `publishedAt`, and must not
  claim "live" or "breaking" for delayed data. A visible data-source note is required.
- **Attribution is mandatory.** Every card and detail view carries the source name, and the
  detail view links to the original article. Guardian content additionally requires its
  attribution/branding terms.
- **No scraping, no full-content redistribution.** GNews free text is truncated to 250 characters
  by the provider; we store and display only what the API returns.
- **Handle `403` as a quota signal.** GNews returns `403` once the daily quota is exhausted
  (resets 00:00 UTC). The client treats it as an exhausted-quota state, not a generic failure,
  and stops retrying.
- **Respect rate limits.** Guardian's free key allows 1 call/second — the client must throttle
  rather than retry in a tight loop, and responses must be cached.
- **Keys never touch the repository.** Read from `GNEWS_API_KEY` / `GUARDIAN_API_KEY`, falling
  back to a git-ignored `config.local.properties`. Absent keys are not an error — they select
  mock mode.

## Sources

- GNews pricing and FAQ — <https://gnews.io/pricing>
- Guardian Open Platform access levels — <https://open-platform.theguardian.com/access/>
- NewsAPI pricing — <https://newsapi.org/pricing>
