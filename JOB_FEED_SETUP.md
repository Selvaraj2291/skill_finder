# Verified employer feed registry

Last reviewed: 2026-12-17. The following public Lever board identifiers were confirmed against employer job-board pages indexed for India opportunities. A company may have no active India vacancy at any given refresh; listings are never fabricated.

| Employer | Verified public board | India evidence |
|---|---|---|
| Drivetrain | https://jobs.lever.co/drivetrain | Existing configured board |
| Doxel | https://jobs.lever.co/doxel | India hybrid engineering roles in Bengaluru |
| Smarsh | https://jobs.lever.co/smarsh | Java Full Stack Developer, Bengaluru |
| Hevo Data | https://jobs.lever.co/hevodata | Associate SDE, SDE I/II/III and platform engineering |
| Acceldata | https://jobs.lever.co/acceldata | Software engineering, SDET and DevOps roles in India |
| Sprinto | https://jobs.lever.co/Sprinto | Remote and Bengaluru engineering roles |
| Sonatype | https://jobs.lever.co/sonatype | Full Stack engineering role in Hyderabad |
| JumpCloud | https://jobs.lever.co/jumpcloud | Remote India engineering role |
| AHEAD | https://jobs.lever.co/thinkahead | Software engineering roles in India |
| Spreetail | https://jobs.lever.co/spreetail | Remote Software Engineer role in India |
| Keyloop | https://jobs.lever.co/keyloop | Software engineering role in Hyderabad |
| Cin7 | https://jobs.lever.co/cin7 | Intermediate Software Engineer, Pune |
| Neuron7 | https://jobs.lever.co/neuron7 | Java Software Engineer, Bengaluru |
| Onehouse | https://jobs.lever.co/Onehouse | India-remote engineering role |

## Configure sources

The app reads public, employer-published Lever and Greenhouse job-board feeds. Set `LEVER_SITES` to the comma-separated identifiers above (or a reviewed subset), and `GREENHOUSE_BOARDS` to verified Greenhouse board tokens. Do not infer tokens from company names. Use the employer's own careers page to verify any new board before adding it.

The production feed refreshes every 30 minutes by default. A feed outage is isolated so one employer does not prevent other employers' vacancies from loading.

## Data quality

- Every listing must have a job-specific HTTPS application URL.
- Location, workplace mode, experience range and skills are extracted only when published in the posting. Missing values remain undisclosed.
- Experience parsing is heuristic; always treat "Not specified" as unknown, not zero years.
- Skill extraction uses a known technology vocabulary and word boundaries to reduce false positives.
- Resume match scores are shown only when the posting contains structured skills to compare. They are relevance estimates, not hiring predictions.
- Public feeds may include non-India jobs; Skill Finder defaults its discovery view to India but users can switch to all countries.
- Board membership does not imply endorsement by the employer. Openings can close between refreshes.

## Compliance and next steps

These are public employer job-board endpoints, accessed read-only. Do not bypass login walls, CAPTCHA, bot controls or terms that prohibit automated access. Review the registry regularly and remove unavailable boards. Add new ATS adapters only after confirming public API availability and applicable terms.


## Additional public ATS sources

The backend also supports Ashby and SmartRecruiters public postings. SmartRecruiters company identifiers below were checked against public employer job portals showing India opportunities on 2026-12-17:

| Employer | SmartRecruiters company identifier | Public portal |
|---|---|---|
| Bosch Group | `BoschGroup` | https://careers.smartrecruiters.com/BoschGroup |
| Bosch Home Comfort | `Bosch-HomeComfort` | https://careers.smartrecruiters.com/Bosch-HomeComfort |
| Tieto | `Tieto2` | https://jobs.smartrecruiters.com/Tieto2 |
| Experian | `Experian` | https://jobs.smartrecruiters.com/Experian |
| AECOM | `AECOM2` | https://jobs.smartrecruiters.com/AECOM2 |
| PhonePe | `PHONEPELIMITED` | https://jobs.smartrecruiters.com/PHONEPELIMITED |
| LinkedIn | `LinkedIn3` | https://jobs.smartrecruiters.com/LinkedIn3 |

The production profile enables the identifiers that have returned India-facing public job pages. Bosch Home Comfort is documented as a verified candidate board but is not enabled by default to avoid overlapping Bosch Group coverage. These boards can still contain no matching vacancy at refresh time.

Ashby is implemented but intentionally has no default board identifiers yet. Configure `ASHBY_BOARDS` only after confirming the employer's own hosted Ashby job-board URL; the last path segment is the board name. Ashby's official public API returns published job postings and documents the job URL, apply URL, location, workplace type and published date:
https://developers.ashbyhq.com/docs/public-job-posting-api

SmartRecruiters' official public postings endpoint supports public-only listings, pagination and location filters:
https://developers.smartrecruiters.com/reference/v1listpostings

Set the production environment variable `SMARTRECRUITERS_COMPANIES` to a comma-separated list of verified company identifiers to override the defaults. Set `ASHBY_BOARDS` for confirmed Ashby boards.


## Expanded public employer feed connectors

The service also supports public job-board widgets and feeds for Workable, Recruitee, Breezy HR and Pinpoint. These are direct employer career-site sources, not copied from job aggregators.

Production defaults include the following Workable boards, whose public career pages were verified during this update: `gsstech-group`, `docyt`, `youtrip`, `mercari-india`, `minderacraft`, `astrome-technologies`, `rapyuta-robotics` and `digitals`. The existing Ashby configuration is enabled for `zapier`, `surveymonkey`, `aiprise` and `ontic`; verify current availability on each employer page because boards can change.

Set `WORKABLE_BOARDS`, `RECRUITEE_BOARDS`, `BREEZY_BOARDS` and `PINPOINT_BOARDS` to comma-separated employer board identifiers. Only verified public employer board identifiers should be added. Empty Recruitee/Breezy/Pinpoint values are intentional until employer-specific boards are validated.

Authenticated endpoint `GET /api/jobs/feeds/status` reports configured board counts, source vacancy counts and per-board failures. The Discover page displays the latest refresh summary. Posting dates are displayed when the employer feed publishes them; otherwise the UI explicitly says the date was not provided.

The India filter now recognises Indian states and union territories, not only a short list of major cities. Vacancy dates remain source-provided and are not fabricated.


## Additional employer coverage (2026-12-17)

The production Postgres profile now includes four additional SmartRecruiters public boards, selected from current public employer-board listings:

| Employer | SmartRecruiters identifier | Public board |
|---|---|---|
| Accor | `AccorHotel` | https://careers.smartrecruiters.com/AccorHotel |
| Nagarro | `Nagarro1` | https://careers.smartrecruiters.com/Nagarro1 |
| Radisson Hotel Group | `rhg` | https://careers.smartrecruiters.com/rhg |
| Amgen | `Amgen` | https://careers.smartrecruiters.com/Amgen |

These expand coverage beyond the existing technology-company directory into hospitality, consulting and life sciences. The SmartRecruiters adapter now records per-company/page errors in the feed status endpoint rather than silently swallowing failures.

Coverage remains based on configured public boards, not an exhaustive global job index. Additional Workday, SAP SuccessFactors, Oracle Recruiting, Eightfold, iCIMS, Radancy, Keka, Zoho Recruit and other employer systems need their own supported adapters and verified tenant identifiers. Do not add unverified slugs or manufacture vacancy data. Review actual per-board counts and errors after deployment before claiming a source is operational.


## Workday public career-site adapter

The backend now supports employer-specific Workday career sites through the public career-site search route. The initial production configuration is Accenture India:

- Employer: Accenture
- Career site: https://accenture.wd103.myworkdayjobs.com/AccentureCareers
- Configuration: `WORKDAY_SITES=Accenture|accenture.wd103.myworkdayjobs.com|accenture|AccentureCareers`

Multiple entries can be separated with semicolons. Each entry is `Company|host|tenant|site`. The adapter pages through the public listing endpoint, builds job-specific employer URLs from each returned external path, and preserves the relative posting age when Workday does not return an absolute date. Workday's career-site route is not a documented third-party public API, so it is best-effort and must be monitored for changes or access restrictions. If a tenant blocks this access, Skill Finder records the source error and keeps other feeds available.
