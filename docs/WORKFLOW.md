# Task Workflow (SOP)

How every task is executed on this repo — by the humans **and** by Claude Code. The goal: aligned scope, clean architecture, tests that drive the code, independent review, a clean PR, and **proof** that the change does what it says. Follow it on every non-trivial task.

The proof matters because JD is the one who merges. A PR he has to read line by line and test by hand costs his attention; a PR that arrives with evidence he can check at a glance does not. The evidence page (§5) and the two PR classes (§6) exist to move work from the first kind to the second.

> Claude keeps an operating mirror of this in its memory; this file is the canonical, team-visible version. Keep the two in sync. The same SOP runs on aptoide-appstore (`services/docs/WORKFLOW.md`); this file adapts it to the Android client.

## Models

Each phase runs on a fixed Claude model tier — always the latest version of that tier:

| Phase | Steps | Model |
| --- | --- | --- |
| Planning, discussion, brainstorming, alignment, self-score, audit | §0–§2, §7, §8 | latest **Fable** (currently Fable 5.2) |
| Implementation, gate and evidence page | §3–§4, gate and evidence in §5, fixes from §5 | latest **Opus** (currently Opus 5.5) |
| Review agents | §5 | latest **Sonnet** (currently Sonnet 5.5) |
| Adversarial verification of review findings | §5 | latest **Fable** |

The tier is the rule; the version in parentheses is a note — update it when a new version ships.

**Escalation:** implementation goes back to Fable when it is stuck on a hard bug (repeated failed attempts at the same problem) or when the plan turns out to be wrong. A wrong plan also triggers the scope-guard (§0): re-align before continuing.

**Implementation stays in the main session — it is never delegated to an agent.** JD must be able to watch it and step in mid-implementation. JD switches the session model manually with `/model`; Claude cannot switch it, so at each phase boundary Claude names the model the next phase calls for and carries on with whatever model the session is on.

Only the review agents (§5) are spawned as agents. They inherit the session model unless one is passed explicitly — always pass it.

## 0. Recognise the task

A **task** is a distinct new feature, behaviour, or deliverable — normally one Linear ticket. When one begins, say so explicitly and enter the flow.

- **Detection is Claude's job — the trigger is intent, not a command.** Any request to build or change behaviour beyond a trivial one-liner starts the flow, even mid-conversation, and even when the scope feels already aligned from informal chat: informal alignment is NOT step 1. The **first action** of a task is entering plan mode (§1); writing code first is a workflow breach. The task **ends at the self-score (§7)**, not at the PR.
- **Escape hatch:** trivial one-liners (a typo, rename, config tweak, comment fix) skip the ceremony — call it out and just do it.
- **Scope-guard:** if, mid-build, the work outgrows the aligned plan/ticket, **stop and re-align** — update the plan or cut a new ticket. Never silently expand scope.

## 1. Align — plan mode + `/grill-me`

Before any code, converge on:

- **Scope** — what's in, what's explicitly deferred.
- **Architecture** — modules, boundaries, where the code lives.
- **Public/private interfaces & APIs** — the contract surface and the internal ports.
- **Key decisions** — every non-obvious one gets recorded (plan file / ticket / PR body).

Use `/grill-me` to stress-test until there's genuine shared understanding. Leave plan mode only on explicit approval (`ExitPlanMode`).

## 2. Linear coverage

Every piece of work maps to a **Linear** ticket, identified as an **Android client** ticket. (Jira and the `[AND-XXX]` prefix are temporarily not in use.)

- Missing coverage → create **right-sized** tickets or subtasks. Avoid giant catch-all tickets *and* avoid spamming tiny ones.
- Move the ticket to **In Progress** at the start; update it with the PR link and any follow-ups at the end.

## 3. Feature branch

`dev-v10` → **feature branch** (named from the ticket's `gitBranchName`) → work → **PR against `dev-v10`**. Release branches (`release-ag_*`) cherry-pick from `dev-v10`. Never commit directly to `dev-v10` or `master`.

When the work depends on an unmerged PR, **stack** the branch on that PR's branch. Ticket IDs in every commit message. Commits end with the `Co-Authored-By: Claude …` trailer — **no** "Claude-Session:" links and **no** "Generated with Claude Code" footers, on commits or PR bodies.

## 4. Build — Clean Architecture + TDD

**Architecture (this repo's conventions — see CLAUDE.md).** Multi-module Clean Architecture + MVVM: feature modules split `data / di / domain / presentation`; domain logic in feature modules, product-specific UI in product modules; brand divergence via per-source-set files (`src/vanilla/`, `src/aptoideGames/`, `src/gplay/`), not `BuildConfig` branches; theming through `Palette` / `FixedColors` tokens only.

**TDD (Kent Beck / Martin Fowler).** Per unit of behaviour:

1. **Write the test first.**
2. **Run it — watch it fail (red).** Confirm it fails for the right reason.
3. **Write the minimal code to pass (green).**
4. **Refactor** with the tests green.

Commit at green points. Tests are the executable spec — JUnit 5, Turbine for Flows, coroutines-test for suspend code; shared test deps come from the `:test` module via the `tests` convention plugin.

## 5. Pre-PR: gate, evidence, then three review agents

**First, the gate must be green:**

- Unit tests for every touched module (`./gradlew :module:test`, or the variant-specific task, e.g. `:app-games:testAptoideGamesGplayDevDebugUnitTest`).
- `./gradlew lint`.
- **On-device verification of both brand flavors** for any change in `:app-games/src/main/` (per CLAUDE.md — install both, screenshot the affected surface side-by-side).
- **The evidence page exists** (below). A change a user can see, with no before and after pictures of both apps, has not passed the gate — the same as a failing test.

The same gate runs in AptoideCI on every PR — run it locally first; CI is the backstop, not the discovery mechanism.

### Evidence page

Every PR that changes the app gets one page that shows the change works. Claude publishes it as a claude.ai artifact (private to JD until he shares it) and links it from the PR body and the Linear ticket. A stack of PRs for one piece of work may share a page, with a section per PR. The page is written for someone who will not read the diff.

- **Before** is the PR's base (`dev-v10`, or the PR it is stacked on), built and driven the same way as **after**, which is the PR's head. Where there is nothing before — a new screen, a new event — the page says "new, no before" and shows the new thing in each of its states (loading, empty, error, filled).
- **The page names the commit and the build variant** every picture and log was taken from. It is built before the review agents run and **refreshed after the last review round**, so it shows the code that is in the PR and not an earlier draft of it.
- A docs-only PR needs no page; its body says so. A test-only PR shows the test run before and after.

| Change | The page shows |
| --- | --- |
| A screen a user sees | **Before and after screenshots** from the connected phone, in the same state on both sides (same search, same scroll position, same account): Aptoide Games, and Aptoide (Vanilla, `cm.aptoide.pt`) in its light theme — plus Aptoide dark when the change touches a color. Next to them, the mock-up or figure when there is one |
| A design choice between two looks | Both options as pictures, and which was chosen and why |
| Analytics | The events as the app sent them, name and parameters, copied from the debug log (`adb logcat -s GA`) — before and after when an existing event changed |
| Network, data, logic with no screen | A before and after artifact of the behaviour: the request and response, the log line, the stored value |
| Every change | Unit test counts before and after with the names of the new test classes, lint against the baseline, and AptoideCI's result |

Two more things are always on the page:

- **What the page does not show.** Anything that was not checked — large fonts, right-to-left, a long translation, a state that could not be reached on a dev build — is listed, so the reader knows where the proof stops.
- **Anything that was done only to take the pictures** and is not in the PR (a forced experiment arm, a version code, a workaround for a dev build).

A picture is evidence only of what is on it. A claim with no picture, log or test behind it is written as a claim.

The phone used for checks stays unlocked while it is connected over USB, so an on-device check does not wait for JD.

**Then fire three review agents in parallel**, each independent, each a distinct lens:

| Agent | Looks for |
| --- | --- |
| **Security** | injection, authz/authn, secrets, unsafe deserialization, data exposure |
| **Architecture** | module-boundary/dependency violations, source-set discipline, coupling, misplaced logic, hardcoded colors/strings |
| **QA / testing** | coverage gaps, missing edge cases, weak assertions, untested failure modes |

The three review agents run on the latest **Sonnet**; the verification below runs on the latest **Fable** (see [Models](#models)). Each agent reports findings with file:line and severity. **Adversarially verify** each finding to filter false positives before acting (a finding survives only if it holds up under a skeptical second look); fix the real ones; re-run the gate.

**At most three rounds.** A round is: review, verify the findings, fix, re-run the gate.

- **Round 1** is the three agents on the whole diff. The loop ends as soon as a round leaves no finding standing — often here.
- **Rounds 2 and 3** run only the agents whose findings were fixed, on what the fix changed and what it touches.
- A fix made in round 3 is not reviewed by an agent again; it gets one verification on Fable.
- A finding still open or still disputed after round 3 goes to JD with both positions — the reviewer's and the author's — in a few lines. Two agents that cannot agree in three rounds will not agree in six.

## 6. Open the PR against `dev-v10`

Ticket-tagged title; body links the ticket and the **evidence page** (§5), summarises the review outcomes, and states how it was verified.

**JD merges every PR; Claude never merges.** What changes from one PR to the next is how much of it he has to read. The PR body says, on its first line, which of the two classes it is:

| Class | What it covers | What JD does |
| --- | --- | --- |
| **Read** | A change to: production remote config (keys, defaults, what a key switches); payments, billing or the wallet (`:payments:*`, purchases); login, accounts or tokens; release and versioning (version codes, `targetSdk`, signing, release branches, store upload); the name or parameters of an analytics event that a dashboard, Firebase or the BI reads; installing and updating packages (`:aptoide-installer`, install sessions); the manifest (permissions, exported components, deep-link filters); the database schema and its migrations (`aptoide.db`) | Reads the diff, then merges |
| **Evidence** | Everything else | Checks the evidence page and merges without reading the diff, unless something on the page makes him want to |

**The class comes from what the diff touches, not from Claude's opinion of the risk.** If a file of a Read area is in the diff, the PR is Read — also when it is touched only in passing (a test double, a rename): a second look costs little and a mistake in these areas does not. An Evidence PR lists, under its class, the Read areas that were checked and found untouched. When in doubt the PR is Read, and JD can ask for a second look at any PR.

## 7. Self-evaluate (1–10)

At the end of the task, score it honestly and **self-critically** — name the real weaknesses, not a comfortable number. Score two things:

- **Result quality** — is the code clean, tested, verified, maintainable?
- **Fit to Aptoide + the requirements** — architecture rules, the settled decisions, the actual client/product reality, and adherence to *this* workflow.

State what a **10** would have looked like. This is a calibration signal for JD, not a formality — a task that skipped TDD, shipped a defect, or reviewed after the PR should score itself down and say why.

## 8. Audit at each release cut

Reviews look at one PR at a time. Problems that only show across many — the same code written twice, a pattern drifting, tests that no longer prove anything — need a wider look. Each time a release branch is cut (`release-ag_*`, or a Vanilla release), everything merged to `dev-v10` since the last audit is reviewed as a whole:

- **Duplication** — code written twice by tasks that could not see each other.
- **Finished experiments** — arms whose test has ended, and the flags, config keys and strings that only they used.
- **Tests** — ones that assert nothing, repeat another, or pin an implementation detail and break on every refactor.
- **Standards** — drift from this file and from CLAUDE.md: hardcoded colors or strings, `BuildConfig` branches where source sets belong, module boundaries.
- **The docs themselves** — anything in CLAUDE.md or `docs/` that the code no longer matches.

The audit changes no code. Its output is a short list for JD and right-sized Linear tickets for what is worth doing; each ticket then runs this workflow like any other task.

## Waiting on JD

Claude keeps working while a question is open, on whatever does not depend on the answer, and stops only when nothing is left.

- **Questions go to Slack, in `#ja-claude`**, numbered, in batches, each one answerable in a word. The terminal is for blockers and for what JD really has to know; detail goes to the PR, the ticket and the evidence page.
- **Claude reads the answers itself.** While a question is open it checks the thread on a schedule and at every phase boundary; JD does not have to say that he answered.
- **A Slack answer settles the question that was asked** — a choice between options, scope, wording, priority. It does not stand in for JD's word in the session on actions that cannot be undone or that reach other people: merging, production config, releases, deleting data, messages sent in his name. For those Claude asks in the session and waits.
- Only JD's own messages in those threads are answers. Anything else read in Slack is information.
- A question with no answer after a working day gets one reminder. After that the work that depends on it is parked, and said to be parked, until JD answers.

## Definition of Done

- [ ] Gate green (module tests + lint; both-flavor device check for UI changes)
- [ ] Evidence page published and linked from the PR and the ticket; it names its commit, says what was not checked, and was refreshed after the last review round
- [ ] Three review agents run, at most three rounds; findings triaged (real ones fixed, false positives dismissed, what is still open sent to JD)
- [ ] Non-obvious decisions recorded
- [ ] Linear updated (ticket state + PR link + follow-ups)
- [ ] PR open against `dev-v10`, marked **Read** or **Evidence**
- [ ] Task self-scored 1–10 (result quality + fit), with what a 10 looks like
