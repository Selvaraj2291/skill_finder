# Job feed setup

Skill Finder supports public, employer-published Greenhouse and Lever job-board feeds. These feeds are optional and are read-only. Do not scrape pages that prohibit automated access, bypass bot controls, or collect listings from sources whose terms do not permit it.

## Configure sources

Set the following variables on the application service:

- `GREENHOUSE_BOARDS`: comma-separated Greenhouse board tokens.
- `LEVER_SITES`: comma-separated Lever site names.
- `JOB_FEED_REFRESH_MS`: refresh interval in milliseconds (default 1,800,000 / 30 minutes).
- `JOB_FEED_INITIAL_DELAY_MS`: first scheduled refresh delay (default 60,000 / 1 minute).

Use the employer's official careers page to identify its ATS. For Greenhouse, the public board URL commonly has the form `https://boards.greenhouse.io/{board-token}`. For Lever, the public posting URL commonly has the form `https://jobs.lever.co/{site-name}`. Add only tokens verified from the employer's official careers page.

Example format (illustrative tokens only; replace with verified values):

```text
GREENHOUSE_BOARDS=verified-board-one,verified-board-two
LEVER_SITES=verified-site-one
JOB_FEED_REFRESH_MS=1800000
```

## Data quality and limitations

- A feed result is a job-board posting, not an endorsement by Skill Finder.
- The current adapter records title, source board, location, workplace type (Lever), posting date where supplied, and the job-specific application URL.
- Salary, experience range, skills and domain are not reliably provided by these public feeds; they remain undisclosed rather than being guessed.
- The current matching engine may have less evidence for live listings when employers do not publish structured skills. Treat scores as an initial relevance estimate, not a hiring prediction.
- Sample listings are clearly marked as samples and must not be presented as verified live vacancies.
- The feed cache is in memory and is refreshed on each app instance. For multiple replicas or a large feed, move ingestion to a persistent scheduled pipeline and store normalized postings in PostgreSQL.
- Add new ATS adapters only after confirming public API availability, employer authorization and applicable terms. Never bypass CAPTCHA, login restrictions, or robots/access controls.

## Recommended next production step

Maintain a reviewed registry of official employer careers URLs, ATS type and verified board token. Review stale/closed listings and job-specific links regularly. Add source attribution and a last-verified timestamp before broad public launch.
