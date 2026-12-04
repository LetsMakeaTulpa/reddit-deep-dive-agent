# reddit-deep-dive-agent

A Reddit deep-dive research agent built with the Mistral Agents SDK (`mistralai-agents`),
deployed on Mistral Cloud as a managed deployment.

Give it a topic (or several), keywords, and optionally Reddit links. It discovers the most
relevant subreddits (via Google SERPs with `site:reddit.com`), then scrapes Reddit
best-of-all-time and recent-best threads and their comments through the connected Apify
Reddit actors, reads the material deeply, and presents structured findings with permalinks.
It remembers the whole session, answers follow-ups, and proactively pursues adjacent
tangents.

## Connectors used

- `apify_reddit_rag_markdown_7329` — prodiger/reddit-scraper (search, sort/time filters,
  comments, rag-markdown output)
- `apify_reddit_scraper_pro_5378` — coding-doctor-omar/Reddit-Scraper-Pro (subreddits,
  post URLs, site-wide keyword search, top-all-time … top-past-year)
- `apify_reddit_google_scraper_6b4d` — Google SERP scraping for subreddit/thread discovery
- `apify_reddit_a103` — prodiger/reddit-scraper (parallel scraping)

Connectors run as the session user (on-behalf-of), so the managed deployment is hardened.

## Run locally

```bash
uv sync
export MISTRAL_API_KEY=...  # or put it in .env
uv run agents chat
```

## Deploy (Mistral-managed)

Commit and push, then deploy the pushed revision (via the Mistral CLI `mistral agents deploy`
or the Studio/MCP managed-deployment tooling) with `hardened=true`.

## Chat with the deployed agent

- In Vibe (web chat at chat.mistral.ai): open the managed agent `reddit-deep-dive` — the
  deploy output prints a direct "Vibe Code Web" link of the form
  `https://chat.mistral.ai/managed-agents/reddit-deep-dive?...`.
- From a terminal: `mistral agents chat reddit-deep-dive`.
- From code: `agent = agents.Agent.load_from(agent_name="reddit-deep-dive")`, then
  `await agent.start_session()` and `session.run(...)` for multi-turn conversations.

## Tests

```bash
uv run pytest
```
