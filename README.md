# Keiyoushi Extensions

### Please give the repo a :star:

| Build                                                                                                                                                                               | Need Help?                                                                                                                                              |
|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------|
| [![CI](https://github.com/keiyoushi/extensions-source/actions/workflows/build_push.yml/badge.svg)](https://github.com/keiyoushi/extensions-source/actions/workflows/build_push.yml) | [![Discord](https://img.shields.io/discord/1193460528052453448.svg?label=discord&labelColor=7289da&color=2c2f33&style=flat)](https://discord.gg/3FbCpdKbdY) |

## Komga fork builds

This fork publishes custom-signed builds of the Komga extension
(`eu.kanade.tachiyomi.extension.all.komga`) from the
[Build Komga extension](https://github.com/vodkapmp/extensions-source/actions/workflows/build-komga.yml)
workflow. Manually dispatched runs upload the signed APK as an Actions artifact; tags matching
`v*` also attach it to a [GitHub Release](https://github.com/vodkapmp/extensions-source/releases).

### Signing certificate

```text
SHA-256: cd24e26007156da805dcca04bd4fabd113ca506e30c17ab07aaa5b8316b921d7
         CD:24:E2:60:07:15:6D:A8:05:DC:CA:04:BD:4F:AB:D1:13:CA:50:6E:30:C1:7A:B0:7A:AA:5B:83:16:B9:21:D7
```

The certificate owner is `CN=Komga Extension Custom`. The signing keystore and its passwords are
stored as GitHub Actions secrets (`SIGNING_KEY`, `KEY_STORE_PASSWORD`, `KEY_PASSWORD`, `ALIAS`) and
are not part of this repository.

### Installing and trusting in Komikku

1. **Uninstall the official Komga extension first.** Android refuses to update an installed
   extension with an APK signed by a different key, and the official Komga build uses the
   official Keiyoushi key. Uninstalling removes the extension's saved settings (Komga address,
   credentials, chapter-name template, display name and library filters), so re-enter them after
   installing this build. The extension keeps the same package name and source IDs, so existing
   library entries continue to map to the same sources.
2. Install the signed APK from a GitHub Release or an Actions run.
3. Open Komikku and **trust** the extension when prompted. This fork is not published through an
   extension-store index that declares the certificate above, so Komikku will not trust it
   automatically. Komikku records trust per package, `versionCode` and signature, so **every
   release that bumps `versionCode` must be trusted again** after updating. (A custom extension
   store whose `signingKey`/`meta.signingKeyFingerprint` is the SHA-256 above would make Komikku
   trust these builds automatically, but no such index is provided by this repository.)
4. To switch back to the official extension, uninstall this build first and then install the
   official one.

### Update-check caching behavior

The extension caches each series' `lastModified` timestamp and only asks Komga for a series'
book list when that timestamp changes:

- The cache key is the configured Komga base URL, so changing the server address starts from an
  empty cache and does not mix servers' timestamps.
- Series timestamps come from `GET /api/v1/series/latest?unpaged=true`. The snapshot is refreshed
  when it is older than **60 seconds** (there is no app hook for "an update run started", so a
  short TTL is used). Snapshot requests are serialized with a mutex.
- **First run:** with an empty cache, every series is fetched normally while the cache is
  populated. This also happens after changing the base URL, clearing extension data, or
  uninstalling/reinstalling.
- Unchanged timestamps skip the per-series `/books` request and reuse the chapters Komikku
  already has. Changed/new timestamps fetch the complete book list again (so renames and
  deletions are reflected).
- If `/api/v1/series/latest` fails or is unavailable (for example on an older Komga server), the
  extension falls back to the normal per-series fetch for that call and retries the snapshot on
  the next call. A failed book-list request leaves the previous timestamp untouched so the next
  update retries it.
- Deleted series are dropped from the snapshot and cache on each refresh.
- `fetchChapters == false` is always honored: no book list is fetched and no cache is updated.
  Metadata/detail fetching (`autoUpdateMetadata`/`fetchDetails`) is unchanged.
- No new user-facing preference is added; the TTL and cache are internal.

## Usage
**If you are new to repository/extensions, please read the [Keiyoushi Getting Started guide](https://keiyoushi.github.io/docs/guides/getting-started#adding-the-extension-repo) first.**

* You can add our repo by visiting the [Keiyoushi Website](https://keiyoushi.github.io/add-repo)
* Otherwise, copy & paste the following URL: https://github.com/keiyoushi/extensions/raw/repo/index.pb

## Requests

To request a new source or bug fix, [create an issue](https://github.com/keiyoushi/extensions-source/issues/new/choose).

Please note that creating an issue does not mean that the source will be added or fixed in a timely
fashion, because the work is volunteer-based. Some sources may also be impossible to do or prohibitively
difficult to maintain.

If you would like to see a request fulfilled and have the necessary skills to do so, consider contributing!
Issues are up-for-grabs for any developer if there is no assigned user already.

## Contributing

Contributions are welcome!

Check out the repo's [issue backlog](https://github.com/keiyoushi/extensions-source/issues) for source requests and bug reports.

## License

    Copyright 2015 Javier Tomás

    Licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.
    You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.

## Disclaimer

This project does not have any affiliation with the content providers available.

This project is not affiliated with Mihon/Tachiyomi. Don't ask for help about these extensions at the
official support means of Mihon/Tachiyomi. All credits to the codebase goes to the original contributors.
