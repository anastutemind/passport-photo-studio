#!/usr/bin/env bash
# Run once, on the computer that holds this app's upload key. Puts the key into GitHub's
# encrypted secrets for this repository. It never prints or changes the key, and makes no new one.
#
#   load_upload_key.sh OWNER/REPO SIGNING.properties PLAY_UPLOAD_CERT_SHA256 [ENVIRONMENT BRANCH]
#
# SIGNING.properties   the file the app is signed with now (storeFile, storePassword, keyAlias, keyPassword)
# PLAY_UPLOAD_CERT_SHA256   from Play Console, Play app signing, "Upload key certificate"
# ENVIRONMENT BRANCH   public repositories: keep the key in this environment, open to this branch only
set -euo pipefail
umask 077
[ $# = 3 ] || [ $# = 5 ] || { sed -n '2,10s/^# \{0,1\}//p' "$0"; exit 2; }
repo=$1 props=$2 expected=$3 environment=${4:-} branch=${5:-}

value() { sed -n "s/^[[:space:]]*$1[[:space:]]*[=:][[:space:]]*//p" "$props" | tail -n1 | tr -d '\r'; }
store=$(value storeFile)
UPLOAD_KEYSTORE_PASSWORD=$(value storePassword)
UPLOAD_KEY_PASSWORD=$(value keyPassword)
alias=$(value keyAlias)
export UPLOAD_KEYSTORE_PASSWORD UPLOAD_KEY_PASSWORD
case $store in /*) ;; *)
  root=$(dirname "$props")
  if [ -f "$root/$store" ]; then store=$root/$store; else store=$root/app/$store; fi ;;
esac
[ -f "$store" ] || { echo "The keystore named in $props was not found."; exit 1; }

# Sign a scrap file first: it proves the file, both passwords and the alias belong together.
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
echo test > "$work/scrap"
(cd "$work" && jar cf scrap.jar scrap)
jarsigner -keystore "$store" -storepass:env UPLOAD_KEYSTORE_PASSWORD -keypass:env UPLOAD_KEY_PASSWORD \
  "$work/scrap.jar" "$alias" > /dev/null 2>&1 || { echo "This keystore, alias and password do not work together. Nothing was sent."; exit 1; }
plain() { tr -d ':[:space:]' | tr 'a-f' 'A-F'; }
keytool -printcert -jarfile "$work/scrap.jar" > "$work/certs"
found=$(grep -m1 'SHA256:' "$work/certs" | sed 's/.*SHA256://' | plain)
[ "$found" = "$(printf '%s' "$expected" | plain)" ] || {
  echo "This is not the upload key Google Play expects for the app. Nothing was sent."; exit 1; }

base64 -w0 "$store" > "$work/keystore.b64"
[ "$(stat -c %s "$work/keystore.b64")" -le 48000 ] || { echo "The keystore is too big for a GitHub secret."; exit 1; }

where=()
if [ -n "$environment" ]; then
  [ "$(gh api "repos/$repo" --jq .private)" = false ] || {
    echo "$repo is private. GitHub Free offers environment secrets in public repositories only."; exit 1; }
  # Close the environment to every other branch before any secret goes in.
  echo '{"deployment_branch_policy":{"protected_branches":false,"custom_branch_policies":true}}' |
    gh api -X PUT "repos/$repo/environments/$environment" --input - > /dev/null
  policies=repos/$repo/environments/$environment/deployment-branch-policies
  names() { gh api "$policies" --jq '[.branch_policies[].name] | join(" ")'; }
  [ "$(names)" = "$branch" ] || gh api -X POST "$policies" -f name="$branch" -f type=branch > /dev/null
  [ "$(names)" = "$branch" ] || { echo "The environment is open to: $(names). It must be $branch alone. No secret was sent."; exit 1; }
  where=(--env "$environment")
fi

gh secret set UPLOAD_KEYSTORE_BASE64 --repo "$repo" "${where[@]}" < "$work/keystore.b64"
printf '%s' "$UPLOAD_KEYSTORE_PASSWORD" | gh secret set UPLOAD_KEYSTORE_PASSWORD --repo "$repo" "${where[@]}"
printf '%s' "$UPLOAD_KEY_PASSWORD" | gh secret set UPLOAD_KEY_PASSWORD --repo "$repo" "${where[@]}"
gh variable set UPLOAD_KEY_ALIAS --repo "$repo" --body "$alias"
gh variable set UPLOAD_CERT_SHA256 --repo "$repo" --body "$found"
echo "Done. Names now stored for $repo:"
gh secret list --repo "$repo" "${where[@]}"
gh variable list --repo "$repo"
