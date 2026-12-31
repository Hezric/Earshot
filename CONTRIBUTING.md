# Contributing to Earshot

## Delivery and tracker

GitHub Issues in `Hezric/Earshot` is the formal tracker. A specification is a parent issue; implementation tickets are native sub-issues. Use `gh issue create` and `gh api repos/Hezric/Earshot/issues/<parent>/sub_issues -F sub_issue_id=<child-database-id>` to attach them. Dependencies are explicit issue links in the body. This declaration is complete: no separate tracker setup document is required, and formal delivery stays in Issues rather than `.scratch/`.

Labels map ticket state: `ready-for-agent` -> `in-progress` -> `done`; a blocked ticket uses `blocked` with the exact prerequisite. Accepting completion closes the ticket and records its commit/PR plus verification; close the parent when every sub-issue is accepted. Use Git and Issues for progress. Follow the repository's declared authorities for canonical language, consequential decisions, and delivered behavior.

## Delivery closeout

Finish the authorized delivery before ending: land the verified changes on main through the applicable CI, signing, and review gates; close completed delivery issues with evidence; safely remove owned temporary branches and test resources by exact identity; and synchronize both READMEs with the actual public result. Complete release, distribution, installation, and readback when already authorized; report missing authorization or prerequisites as remaining work. Confirm integration through the merged PR or main reachability before deleting delivery branches; preserve unmerged work, user-owned long-lived branches, and unrelated resources.

For a bounded task, resolve its delivery issues and PRs without sweeping unrelated backlog. When the user explicitly requests whole-repository closeout, inventory every open issue and PR in each named repository and give each a real disposition: complete and verify applicable work; close duplicate, obsolete, or incompatible proposals with the reason; retain genuinely unresolved items with their exact blocker and report them to the designated coordinator or user. Never merge failing CI, bypass signature/review gates, or close unresolved work merely to reach zero open items. State actual main, PR/issue, release/install, verification, cleanup, and remaining-work status in the handoff.

## Git and checks

- Work on `<type>/<short-desc>` branches, for example `feat/add-parser`; the type matches the change. One PR per coherent stage.
- Every commit and PR title uses lowercase `type(scope): subject` (or `type(scope)!:` for breaking changes). Preserve meaningful technical casing and put technical tokens in backticks where useful. Allowed types and exact validation live in `cchk.toml`. The first feature commit introduces the product.
- Sign every commit and release tag with a GitHub-registered signing key. Configure an allowed-signers file locally to verify SSH signatures. Never turn off signing to work around an unavailable key.
- Run `python -B -m unittest` and `python build.py` before proposing completion. CI requires `test` and `policy`, bound to GitHub Actions. Preserve both names when adding platform jobs.
- Main is signed and linear, forbids force pushes and deletion, and requires strict up-to-date checks. Merge each coherent product change in its own PR after green checks. Its scoped Conventional Commit title describes the change for users or maintainers; put details in the PR body. The squash commit uses that title and body. GitHub signs the resulting commit; read back verification. Merged branches are automatically deleted. Preserve merged history.
- Update a stale PR by rebasing locally onto `origin/main`, re-signing rewritten commits, and pushing with `--force-with-lease` to its development branch. Re-run checks. Use GitHub squash merging; update branches locally.
- A direct push must fast-forward main to the exact signed SHA already green on another branch and based on current main. Bot automation follows the same requirement or opens a PR. Keep the main ruleset free of bypass actors.
- Dependabot branches keep their native `dependabot/` names; their branch check alone is exempt. Scoped messages, tests, signatures, and squash merge still apply. Group updates weekly by ecosystem and allow automatic squash merge after CI.

Report vulnerabilities privately using the repository Security tab. Contributions use the repository's MIT license.

## Build from source

Use a Git checkout with `vendor/sill` initialized (`git submodule update --init --recursive`), Python 3.11+, wget, JDK 17 (`JAVA_HOME`), the Android SDK (`ANDROID_HOME`) and platform-tools.

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.1"
python -B -m unittest
python build.py --fetch
python build.py --debug
```

Sign debug builds only with the Android debug key. GitHub Actions handles release signing. After the first download, `python build.py` runs the tests and builds an unsigned release APK offline. Use `python build.py --debug` for an unsigned debuggable APK. Bundled dependency licenses: [Shizuku API](assets/licenses/Shizuku-API.txt) and [Sill](assets/licenses/Sill.txt).

## Foldable emulator

Validate the [Earshot profile](qa/emulator.json) offline, then start a headless
emulator with a signed debug APK. Set `ANDROID_HOME` to your SDK directory.

```sh
python vendor/sill/tools/emulator.py validate qa/emulator.json --design-md vendor/sill/DESIGN.md
python vendor/sill/tools/emulator.py up qa/emulator.json --cores 4 --memory 4096 --port 5556 --apk Earshot-qa.apk --json
python vendor/sill/tools/emulator.py status qa/emulator.json --json
python vendor/sill/tools/emulator.py down qa/emulator.json
```

The 360dp cover and 680dp inner display require hardware graphics. The
[launcher](vendor/sill/docs/emulator.md) verifies the Shizuku download and
starts its shell service. Choose **Right** in Earshot and grant access in
Shizuku to test the native icon.

The offline checks run the shared UI lint on Earshot's resources. The
four-form geometry gate validates Earshot's main screen and Sound guard bottom
sheet on the closed cover and open inner display in light and dark mode, for
eight cells in total, including the active and retracted shield states and the
shared transparent close target with its 32 dp press/focus ripple. Build the unsigned APK, then
write the report outside the checkout:

```sh
python vendor/sill/tools/ui_lint.py res debug/res
python tools/run_ui_gate.py --out-dir <report-directory>
```

The gate signs temporary copies with a throwaway certificate and leaves the
built APK untouched. The instrumentation checks anchored labels against
Earshot's localized string resources, so the same scenarios work in either
system locale. It captures each cell's screenshot before returning because
Android force-stops the target package when instrumentation ends; Sill still
validates the image and composes each four-cell matrix. The runner uses the
single `Earshot` profile declared by `qa/project-name` inside a temporary
isolated `ANDROID_AVD_HOME`, a private adb server and a high console port
(5586 by default), and deletes the temporary home on exit, so a running
emulator on another port and the global `~/.android/avd` directory are not
touched. Sill tracks the started emulator process and port until shutdown is
confirmed. Within its isolated adb server, the gate refuses a target AVD that
is already running or already contains the app or test packages. Keep
generated PNG and JSON report files out of Git.

## Release signing

The [release workflow](.github/workflows/release.yml) checks a signed annotated `vX.Y.Z` tag against main and the manifest, then signs `Earshot-X.Y.Z.apk` and generates `SHA256SUMS`. It attests both files. Verify each with `gh attestation verify FILE --repo Hezric/Earshot`. Before publishing manually, download the workflow artifact, check the hash and compare the APK signer with the previous trusted certificate.

Set four repository Actions secrets for signing. Use standard single-line Base64 of the raw PKCS12 bytes for `RELEASE_KEYSTORE_BASE64`, the store password for `RELEASE_KEYSTORE_PASSWORD`, the private key alias for `RELEASE_KEY_ALIAS` and its password for `RELEASE_KEY_PASSWORD`. Supply both passwords even when identical.

## Release

Release only when the user explicitly asks. Mention the `Release due` issue when present. The reminder opens or updates one issue for a security fix (`fix(security):`), breaking change, five unreleased feat/fix/perf changes, or at least one such change after 30 days. It never releases automatically.

Use git-cliff with `cliff.toml` to determine the next SemVer and generate `CHANGELOG.md` from the meaningful change commits. A change released immediately includes its version bump and changelog in the same PR, with a descriptive squash title such as `fix(tray): show status-only tooltip`. A release without an accompanying change uses its own `chore(release): vX.Y.Z` PR containing only changelog, version fields in `AndroidManifest.xml`, and lockfile version fields. After the tested squash merge, verify the commit and that every version field declared in the release workflow matches, then create and verify a signed annotated `vX.Y.Z` tag on that commit and push it. Increment versionCode in the version PR. Download the [release workflow](.github/workflows/release.yml) artifact for the signed tag. Verify both attestations as described in [Release signing](#release-signing), check SHA256SUMS and match the APK signer against the previous trusted certificate. Publish both with `gh release create vX.Y.Z --verify-tag` and notes from that changelog section. Download the assets again and verify their hashes and signature. Protected `v*` tags are immutable; fix a bad release with a new version.
