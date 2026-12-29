# Releasing Passport Photo Studio from GitHub

Raise `versionCode` and `versionName` in `app/build.gradle.kts`, merge to `main`, then start **Release to Google
Play** under Actions:

| Action | What happens |
|---|---|
| `check` | Tests, builds and signs. Reads the app's tracks on Google Play if access is set up. Uploads nothing. |
| `upload` | The same, then sends the new version to the chosen track. |
| `promote` | Moves the version already on Google Play to another track, without building again. |

For testers first and everyone later, use `upload` to a testing track, then `promote` to `production`.

If Google is still reviewing an earlier change, the run stops and sends nothing, unless `replace_review` is ticked.

## What it needs

| Name | Kind | Where |
|---|---|---|
| `UPLOAD_KEYSTORE_BASE64`, `UPLOAD_KEYSTORE_PASSWORD`, `UPLOAD_KEY_PASSWORD` | secret | the `play-store` environment |
| `UPLOAD_KEY_ALIAS`, `UPLOAD_CERT_SHA256` | variable | repository |
| `GCP_WORKLOAD_IDENTITY_PROVIDER`, `PLAY_SERVICE_ACCOUNT` | variable | repository |

The first five are set in one go, on the computer that has the key:

```bash
.github/scripts/load_upload_key.sh anastutemind/passport-photo-studio keystore.properties "<SHA-256 of the upload key certificate in Play Console>" play-store main
```

## How the key is kept safe

- `build.yml` runs the app's own code and outside libraries, and never sees a secret. `release.yml` signs in a separate job
  that runs none of that code.
- The key is in the `play-store` environment, which GitHub opens only to runs on `main`. A pull request, a fork or any
  other branch gets nothing.
- There is no Google key to steal. GitHub signs in to Google for each run with a pass that lasts an hour at most.
- Signing stops unless the key's certificate is the one Google Play expects. The signed bundle is never kept as an artifact.
- Actions are pinned to exact commits.
