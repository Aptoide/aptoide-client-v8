# Competitive placement

When someone searches for a competitor of an Aptoide Studio game, or opens its page, the ad
place of that screen shows our game under a headline that names the competitor: "Like Block
Blast? Try this next". This is how it is wired, measured, switched on and rolled back.

| Screen | Takes the place of | Where |
|---|---|---|
| Search results, both layouts | The sponsored (RTB) banner | `sponsoredItem` in `SearchScreen.kt` |
| App page, after the screenshots | The top MAX native, `APP_DETAIL` | `DetailsView` in `AppViewScreen.kt` |

The bottom MAX native of the app page does not change. No other screen has a place for the card,
and `AdExclusionGuardTest` keeps it so. The code is in `ads/competitive`.

## 1. Where the rules come from

The rules are written in the live-ops console of Aptoide Studio, which publishes one document
per store. The contract between the server and the stores is `CONTRACT.md`, in the
`aptoide-studio` repository. The store:

- asks for the document when it comes to the front, at most every 15 minutes, and only when the
  one it has is older than its `ttl_seconds` (kept between 15 minutes and a day);
- keeps the last good one for 7 days, and stops showing the card after that;
- decides on the phone. No screen ever waits for the server.

**The server is never sent** the search, the page seen, the installation id or the apps
installed. Its HTTP client (`competitiveAdsApi`) has none of the store's interceptors and sends the
store's name and version alone. It gets counters back, per rule, screen and UTC day, when 20 are
waiting, or after the next request that brings the document or says that it has not changed. A counter does say that some
phone at that address made one of the searches, or opened one of the pages, of that rule.

The document gives the competitor's name and a tagline, shown as plain text. The name, art,
size and install of the promoted game come from the store's own catalogue. The card has no "AD"
label: nobody pays for the place, the store recommends a game of its own.

## 2. What it takes for the card to show

A rule applies when all of these hold (`CompetitiveAdSelector`):

1. it is for this screen, this store build and today, and has a headline this build knows;
2. the country is not excluded and, where the rule lists countries, is one of them; an unknown
   country only gets rules for every country;
3. the search, normalised, matches one of its terms, or the page is of one of its packages;
4. the promoted game is not installed, and this is not its own page;
5. the installation is in the share of the rule, which never passes `competitive_ad_max_share`.

A screen where any rule applies is in the A/B test, and only the arm with the card goes on:

6. rules whose game reached the caps of the document (per UTC day, and in 7 days) are passed over;
7. of the others the highest priority wins, then the lowest id;
8. the catalogue has 2 seconds to answer with the game, and its page must be one that opens.

With no rule left, or if 8 fails, the user of that arm sees today's ad and still counts in it.
Where no rule applies, the screen is out of the test and is the same as without this feature.

**The page that can be opened.** With `v1_appview` off, the app page still reads the old v7
service, which may not hold a game of ours: in the Aptoide store it does not have Blockamo.
Touching the card would then open an error, so there is no card.

## 3. Switches

| What | Where | Default | Effect |
|---|---|---|---|
| `exp_comp_ad` | Remote Config | absent | The A/B test, as every other in `Experiment.kt`. Absent: today's ad for everyone. `ship:card`: the card for everyone |
| `competitive_ad_max_share` | Remote Config | `100` | Ceiling on the share of any rule. `0` turns the feature off for all |
| `STUDIO_LIVEOPS_HOST` | Gradle property | live-ops dev or prod, by flavor | Blank: nothing is asked, kept or shown |
| `COMPETITIVE_ADS_AVAILABLE` | `ads/AdsConfig.kt`, per distribution | `true` in `direct`, `false` in `gplay` | Google Play builds never ask for the rules |
| Rules, caps and shares | Live-ops console | no rules | What shows, where and to how many |

Both screens are one test, so that a user sees the same arm everywhere.

## 4. Switching it on

1. Publish a rule in the live-ops console and check that the document has it:
   `GET https://liveops-studio.aptoide.com/v1/store/placements/competitive?store=aptoide-games`
   (`store=aptoide` for the Aptoide store).
2. Give `exp_comp_ad` its arms, `ad` (the control) and `card`, in the store's Remote Config.
3. In the Aptoide store, `v1_appview` must be on for the users in the test: see section 2.
4. Watch `comp_ad_ruleset`, then the impressions per rule in the console.

**Rolling back.** Pausing the rule in the console reaches a phone at its next request for the
document, 6 hours apart by default. `competitive_ad_max_share = 0` works on the next screen after
the config is fetched. `exp_comp_ad` is read when the app starts, as every experiment, so a
change reaches a user on the launch after the one that fetched it. A card that is on screen
stays until the screen is left.

## 5. What is reported

To the store's analytics (`CompetitiveAdAnalytics`):

| Event | When | Parameters besides the common ones |
|---|---|---|
| `comp_ad_search_impression`, `comp_ad_appview_impression` | Half of the card is on a resumed screen, once per screen | `mmp_links` |
| `comp_ad_search_click`, `comp_ad_appview_click` | The card or its button is touched | `target`: `card` or `install` |
| `comp_ad_search_install`, `comp_ad_appview_install` | An install starts from the card | |
| `comp_ad_ruleset` | The server was asked for the document | `result`, `rules`, `version` |

The common ones are `rule_id`, `campaign`, `promoted_package`, `headline`, `displaced` (`rtb` or
`max`: the ad that was not shown), `version_code` and, on the app page, `trigger_package`.

Installs carry the bundle tag `competitive-search` or `competitive-appview`. The arm of the test is
reported by the experiments, as in every other one.

To the Aptoide MMP (`CompetitiveAdMmp`), if the promoted game has tracking links: one impression
per screen and one click per action, with source `aptoide`, medium `competitive` and the campaign
of the rule. Clicks and downloads also say where, as content `search` or `appview`, and as term the
search made or, on the app page, the package of the competitor. The MMP therefore does hear what
was searched for; live ops does not.

## 6. Trying it

A `dev` build reads the rules of the live-ops dev server.

```bash
./gradlew :app-games:installAptoideGamesDirectDevDebug -Pexperiments=comp_ad:card
```

```bash
./gradlew :app-games:installVanillaDirectDevDebug -Pexperiments=comp_ad:card -Pv1Surfaces=appview
```

With the promoted game not installed, open the app, wait a few seconds for the rules, and search
for the competitor. The caps count here too: clearing the app's data starts them again.
`adb logcat -s GA` shows the events.
