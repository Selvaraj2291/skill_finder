# Verified employer feed registry

Last reviewed: 2026-12-16. The following public Lever board identifiers were confirmed against employer job-board pages indexed for India opportunities. A company may have no active India vacancy at any given refresh; listings are never fabricated.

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


## Jooble India search integration

Skill Finder supports an optional on-demand Jooble India publisher API integration.

1. Register for the India publisher API at https://in.jooble.org/api/about.
2. Submit the publisher form and wait for Jooble to issue an API key.
3. Add the key to the Railway app service as `JOOBLE_API_KEY`. Never put it in frontend variables or commit it to Git.
4. The backend uses `https://in.jooble.org/api/{key}` by default. Override with `JOOBLE_API_ENDPOINT` only if Jooble supplies a different regional endpoint.
5. Search requests use the entered keyword and selected location. The backend combines Jooble results with configured Greenhouse and Lever employer feeds and removes duplicate company/title/location combinations.
6. Search responses are cached for 15 minutes to reduce calls. Jooble's published REST API documentation currently states a free allowance of 100 requests per day per country key; monitor the account limit.

The API key is optional: without it, the existing employer feeds continue working. Jooble results retain their Jooble/source attribution and the original vacancy link supplied by Jooble. Job seekers apply on the original destination. Do not scrape LinkedIn, Naukri or other platforms outside their permitted access methods.
