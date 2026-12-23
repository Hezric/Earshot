<!-- hezric-kit: rev=4 -->
# Scope

Earshot is a public Android product. Keep the package identity stable and all device recognition offline.

## Authorities

Start with [README.md](README.md). Before changing Bluetooth detection, permissions, status icons or recovery, read the [badge contract](docs/features/badge.md). Before changing packaging, read [the build instructions](CONTRIBUTING.md#build-from-source). Before signing or releasing, read [release signing](CONTRIBUTING.md#release-signing) and [release rules](CONTRIBUTING.md#release). GitHub Issues is the tracker.

## Verification

With the SDK and dependencies prepared as in CONTRIBUTING.md, run `python build.py` offline from a Git checkout. It runs the Python and Java suites and validates the unsigned APK. Keep signing material outside the checkout. Run `python build.py --debug`, `python tools/product_policy.py`, `python vendor/sill/tools/product_policy.py --sources` and `truing validate .` locally. Before landing, run `truing run .` against both READMEs. Keep the inherited product pack and local rubric rule synchronized with the tracked packs.

## Capability contracts

Update the badge contract and its tests together. Use synthetic names in fixtures. Preserve the Android resources for both languages.

## Public collaboration

Public source, issues, PRs, commits, and documentation are English; `README.zh-CN.md` is the synchronized Chinese version of authoritative `README.md`, phrased natively rather than translated literally. The README and the GitHub About description keep a literary, humane voice; commands, options, and facts stay exact.

Before creating issues or planning delivery, read [Delivery and tracker](CONTRIBUTING.md#delivery-and-tracker). Before committing or integrating, read [Git and checks](CONTRIBUTING.md#git-and-checks). Before handing off, follow [Delivery closeout](CONTRIBUTING.md#delivery-closeout).
