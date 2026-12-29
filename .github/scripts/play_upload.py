"""Sends a signed bundle to Google Play, or moves a version already there to another track.

Uses only Python's own library, so no outside code runs beside the Play access.
Everything comes in through environment variables set in release.yml.
"""
import json
import os
import re
import sys
import urllib.error
import urllib.request

HOST = "https://androidpublisher.googleapis.com"


class Refused(Exception):
    """A stop with a reason a person can act on."""


def call(method, path, token, body=None, bundle=None):
    headers = {"Authorization": f"Bearer {token}"}
    data = None
    if bundle:
        data = open(bundle, "rb")
        headers |= {"Content-Type": "application/octet-stream", "Content-Length": str(os.path.getsize(bundle))}
    elif body is not None:
        data = json.dumps(body).encode()
        headers["Content-Type"] = "application/json"
    elif method == "POST":
        data = b""
    request = urllib.request.Request(HOST + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=900) as answer:
            return json.loads(answer.read() or b"{}")
    except urllib.error.HTTPError as error:
        text = error.read().decode(errors="replace")
        try:
            text = json.loads(text)["error"]["message"]
        except (ValueError, KeyError, TypeError):
            text = text[:500]
        raise Refused(f"Google Play answered {error.code}: {text}") from None
    finally:
        if bundle:
            data.close()


def codes(release):
    return [int(code) for code in release.get("versionCodes", [])]


def plan(tracks, track, code, draft, notes, language, promote):
    """Works out what the chosen track should hold, or says why this must not go ahead."""
    current = next((t.get("releases", []) for t in tracks if t["track"] == track), [])
    found = [r for t in tracks for r in t.get("releases", []) if code in codes(r)]
    if promote and not found:
        raise Refused(f"Version {code} is not on any track yet. Use 'upload' first.")
    if not promote and found:
        raise Refused(f"Version {code} is already on Google Play. Raise versionCode, or use 'promote' to move it.")
    if any(code in codes(r) and r.get("status") == "completed" for r in current):
        raise Refused(f"Version {code} is already out on '{track}'.")
    newest = max((c for r in current for c in codes(r)), default=0)
    if newest > code:
        raise Refused(f"'{track}' already has version {newest}, which is newer than {code}.")

    release = {"versionCodes": [str(code)], "status": "draft" if draft else "completed"}
    if notes:
        release["releaseNotes"] = [{"language": language, "text": notes}]
    else:
        carried = next((r["releaseNotes"] for r in found if r.get("releaseNotes")), None)
        if carried:
            release["releaseNotes"] = carried
    # A draft waits beside what people have now. A finished release takes its place.
    keep = [r for r in current if r.get("status") != "draft" and code not in codes(r)] if draft else []
    return {"track": track, "releases": keep + [release]}


def describe(tracks):
    for t in tracks:
        for r in t.get("releases", []) or [{}]:
            print(f"  {t['track']}: {r.get('name', '-')} {codes(r) or ''} {r.get('status', 'empty')}")


def main(env):
    action, package, track = env["ACTION"], env["PACKAGE"], env["TRACK"]
    code, token = int(env["VERSION_CODE"]), env["PLAY_ACCESS_TOKEN"]
    draft, notes = env["DRAFT"] == "true", env.get("RELEASE_NOTES", "").strip()
    if action not in ("check", "upload", "promote"):
        raise Refused(f"Unknown action '{action}'.")
    if not re.fullmatch(r"[A-Za-z0-9:_ -]+", track):
        raise Refused(f"'{track}' is not a track name.")
    if len(notes) > 500:
        raise Refused(f"The release notes are {len(notes)} characters. Google Play takes 500 at most.")

    app = f"/androidpublisher/v3/applications/{package}/edits"
    edit = call("POST", app, token, {})["id"]
    committed = False
    try:
        tracks = call("GET", f"{app}/{edit}/tracks", token).get("tracks", [])
        print(f"{package} on Google Play now:")
        describe(tracks)
        if action == "check":
            return "The bundle is signed and Google Play access works. Nothing was uploaded or changed."

        language = call("GET", f"{app}/{edit}/details", token).get("defaultLanguage", "en-US")
        wanted = plan(tracks, track, code, draft, notes, language, action == "promote")
        if action == "upload":
            sent = call("POST", f"/upload{app}/{edit}/bundles?uploadType=media", token, bundle=env["BUNDLE"])
            if sent["versionCode"] != code:
                raise Refused(f"The bundle holds version {sent['versionCode']}, but the source says {code}.")
        call("PUT", f"{app}/{edit}/tracks/{track.replace(' ', '%20')}", token, wanted)
        call("POST", f"{app}/{edit}:validate", token)
        # Without this, Google drops whatever it is reviewing and starts over with this change.
        review = "CANCEL_IN_REVIEW_AND_SUBMIT" if env.get("REPLACE_REVIEW") == "true" else "ERROR_IF_IN_REVIEW"
        try:
            call("POST", f"{app}/{edit}:commit?changesInReviewBehavior={review}", token)
        except (urllib.error.URLError, TimeoutError) as error:
            committed = True  # it may have gone through, so leave the edit alone
            raise Refused(f"No answer to the last step ({error}). Look in Play Console before trying again.") from None
        committed = True
        state = "saved as a draft on" if draft else "sent to"
        return f"Version {code} of {package} was {state} '{track}'."
    finally:
        if not committed:
            try:
                call("DELETE", f"{app}/{edit}", token)
            except (Refused, OSError):
                pass  # an unfinished edit changes nothing and expires by itself


if __name__ == "__main__":
    try:
        result = main(os.environ)
    except (Refused, OSError) as error:
        sys.exit(f"::error::{str(error).replace(chr(10), ' ')}")
    print(result)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as summary:
            summary.write(result + "\n")
