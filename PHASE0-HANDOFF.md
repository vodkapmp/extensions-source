# Phase 0 key handoff — Komga extension fork

Generated 2026-12-29. All secret material lives **outside** the Git repository in
`/workspace/.config/komga-extension-keys/` (directory mode 700, files mode 600).

The ed25519 deploy key public half has been added to
`vodkapmp/extensions-source` as a write deploy key (SSH push access works).
The GitHub Actions **secrets have not been installed or verified** from this
environment because `gh` is unauthenticated here (and the workspace has no `gh`
auth session). Install them with the commands below before relying on the
workflow.

## Files generated

| File | Purpose |
| --- | --- |
| `signingkey.jks` | Android signing keystore (JKS, RSA 2048, alias `komga-extension`, validity 10000 days) |
| `signingkey.b64` | base64 of `signingkey.jks` — value for the `SIGNING_KEY` secret |
| `storepass.txt` | keystore password — value for `KEY_STORE_PASSWORD` |
| `keypass.txt` | key password — value for `KEY_PASSWORD` |
| `komga-extension-actions` | ed25519 private deploy key — value for the `DEPLOY_KEY` secret |
| `komga-extension-actions.pub` | public half registered as a write deploy key |

- Keystore alias: `komga-extension` (value for the `ALIAS` secret)
- Certificate owner: `CN=Komga Extension Custom`
- Certificate SHA-256 fingerprint:
  `CD:24:E2:60:07:15:6D:A8:05:DC:CA:04:BD:4F:AB:D1:13:CA:50:6E:30:C1:7A:B0:7A:AA:5B:83:16:B9:21:D7`
  (colon form; lowercase without colons: `cd24e26007156da805dcca04bd4fabd113ca506e30c17ab07aaa5b8316b921d7`)
- Deploy key public key:
  `ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIFpXx12VJ399gZYhkZE1TAl3ddWBpYTIkkDqhPSHF3Pr komga-extension-actions`

Passwords and private key contents are intentionally not reproduced in this
file or in the conversation.

**Back up `signingkey.jks`, `storepass.txt`, and `keypass.txt` in a password
manager now.** Losing the signing key means future APKs cannot update an
installed extension.

## Install the GitHub Actions secrets (exact commands)

Authenticate first (`gh auth login` as an account with admin rights on
`vodkapmp/extensions-source`), then from this workspace:

```bash
KEYDIR=/workspace/.config/komga-extension-keys
FORK=vodkapmp/extensions-source

gh secret set SIGNING_KEY          -R "$FORK" < "$KEYDIR/signingkey.b64"
gh secret set KEY_STORE_PASSWORD   -R "$FORK" < "$KEYDIR/storepass.txt"
gh secret set KEY_PASSWORD         -R "$FORK" < "$KEYDIR/keypass.txt"
gh secret set ALIAS                -R "$FORK" --body "komga-extension"
gh secret set DEPLOY_KEY           -R "$FORK" < "$KEYDIR/komga-extension-actions"
```

The deploy key is already registered; verify it (or re-add it if it is missing):

```bash
gh repo deploy-key list -R vodkapmp/extensions-source
# If missing:
gh repo deploy-key add "$KEYDIR/komga-extension-actions.pub" \
  -R "$FORK" --title "komga-extension-actions" --allow-write
```

Verify:

```bash
gh secret list        -R vodkapmp/extensions-source
gh repo deploy-key list -R vodkapmp/extensions-source
```

Expected secrets: `SIGNING_KEY`, `KEY_STORE_PASSWORD`, `KEY_PASSWORD`, `ALIAS`,
`DEPLOY_KEY`. Expected deploy key: title `komga-extension-actions`, write
access allowed.

## After installation

The implementation, tests, workflow, and README are on branch
`feat/komga-timestamp-update-check`. Once the secrets are installed, run the
`Build Komga extension` workflow (`workflow_dispatch`) or push a `v*` tag to
build and publish the signed APK.

If a separate release/extension-index repository is later used for push access,
generate a second ed25519 deploy key for that repository and register it there
only; do not reuse `komga-extension-actions`.
