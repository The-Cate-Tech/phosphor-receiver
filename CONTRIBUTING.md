# Contributing

Ideas and bug reports are welcome as [issues](https://github.com/The-Cate-Tech/phosphor-receiver/issues). Say which phone, which Android, and how it was held. Please don't post a pairing code or your Tailscale addresses.

For code:

1. Read [docs/DECISIONS.md](docs/DECISIONS.md). A change that goes against one needs a new numbered decision with its reason.
2. `./gradlew testDebugUnitTest` and `python3 scripts/check-licences.py`. After touching `net/`, also `scripts/test-with-pc.sh`.
3. What the two sides say to each other is described in Phosphor Remote's [docs/PROTOCOL.md](https://github.com/The-Cate-Tech/phosphor-remote/blob/main/docs/PROTOCOL.md). Change both.
4. Correct every document the change makes untrue, in the same commit.
5. Say when an AI tool wrote a significant part: `Assisted-by: NAME (COMPANY)` in the commit. You're the author and answer for it.
6. Sign off your commits (`git commit -s`).

The suite's AI policy (AI-POLICY.md) will be added here when Dennis Godowsky has approved its wording for all repositories.
