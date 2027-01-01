"""Publish a stable, versioned Android release only after verifying both assets."""
import base64
import hashlib
import http.client
import time
import json
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

REPO = "Ling-LA/FeiyuAssistant"
ASSET = "FeiyuAssistant-arm64-v8a.apk"
MANIFEST = "v2/AndroidManifest.xml"
NS = "{http://schemas.android.com/apk/res/android}"
VERSION = re.compile(r"(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(?:\.(0|[1-9][0-9]*))?")


def read_version(xml):
    root = ET.fromstring(xml)
    name = root.attrib[NS + "versionName"]
    code = int(root.attrib[NS + "versionCode"])
    if root.get("package") != "io.github.ling.echocheck" or not VERSION.fullmatch(name) or not 0 < code <= 2100000000:
        raise ValueError("Invalid app id, versionName or versionCode")
    return name, code


def order(name):
    return tuple(int(p or 0) for p in VERSION.fullmatch(name).groups())


def gh(*args):
    return subprocess.run(["gh", *args], check=True, text=True, encoding="utf-8",
                          stdout=subprocess.PIPE).stdout.strip()


def api(path):
    return json.loads(gh("api", f"repos/{REPO}/" + path))


def decide(name, code, releases, previous_code):
    versions = {r["tag_name"][1:]: r for r in releases
                if not r["draft"] and not r["prerelease"] and r["tag_name"].startswith("v")
                and VERSION.fullmatch(r["tag_name"][1:])}
    if not versions:
        return True
    latest = max(versions, key=order)
    old_code = previous_code(latest)
    if latest == name and old_code == code:
        return False
    if order(name) <= order(latest) or code <= old_code:
        raise ValueError(f"Increase both versionName and versionCode beyond {latest} ({old_code})")
    return True


def previous_code(name):
    blob = api(f"contents/{MANIFEST}?ref=v{name}")
    published, code = read_version(base64.b64decode(blob["content"]))
    if published != name:
        raise ValueError("Release tag and previous Android manifest disagree")
    return code


def releases():
    pages = json.loads(gh("api", "--paginate", "--slurp", f"repos/{REPO}/releases?per_page=100"))
    return [release for page in pages for release in page]


def draft_for(tag, sha, history):
    matches = [r for r in history if r["tag_name"] == tag]
    if not matches:
        return None
    if len(matches) != 1 or not matches[0]["draft"]:
        raise ValueError("Refusing to change a published release")
    draft = matches[0]
    if draft["target_commitish"] != sha:
        # An earlier failed run may have created the draft just before a CI fix.
        if draft.get("author", {}).get("login") != "github-actions[bot]" or draft.get("assets") != [] or draft.get("name") != f"肥鱼助手 {tag[1:]}":
            raise ValueError("Cannot repurpose another commit's draft")
    return draft


def write_release(endpoint, payload, method):
    result = subprocess.run(["gh", "api", "--method", method, f"repos/{REPO}/{endpoint}", "--input", "-"],
                            input=json.dumps(payload).encode("utf-8"), check=True, stdout=subprocess.PIPE)
    return json.loads(result.stdout)


def upload(release_id, path):
    # Send file bytes only to the fixed GitHub Releases endpoint. Never follow redirects with the token.
    conn = http.client.HTTPSConnection("uploads.github.com", timeout=600)
    headers = {"Authorization": "Bearer " + os.environ["GH_TOKEN"], "User-Agent": "Feiyu-Release",
               "Content-Length": str(path.stat().st_size),
               "Content-Type": "application/vnd.android.package-archive" if path.suffix == ".apk" else "text/plain"}
    try:
        with path.open("rb") as fp:
            conn.request("POST", f"/repos/{REPO}/releases/{release_id}/assets?name={path.name}", fp, headers)
        response = conn.getresponse()
        if response.status != 201:
            raise RuntimeError(f"Upload failed for {path.name}: HTTP {response.status}")
        return json.load(response)
    finally:
        conn.close()


def sha256(path):
    with path.open("rb") as src:
        return hashlib.file_digest(src, "sha256").hexdigest()


def publish(name, code, history):
    tag = f"v{name}"
    sha = os.environ["GITHUB_SHA"]
    draft = draft_for(tag, sha, history)
    # Never attach an APK to an existing tag pointing elsewhere.
    refs = api(f"git/matching-refs/tags/{tag}")
    for ref in refs:
        if ref["ref"] == f"refs/tags/{tag}" and ref["object"]["sha"] != sha:
            raise ValueError("Release tag already exists on a different commit")
    path = Path("stage/publish")
    apk = path / ASSET
    checksum = path / (ASSET + ".sha256")
    checksum.write_text(f"{sha256(apk)}  {ASSET}\n", encoding="ascii", newline="\n")
    cert = Path(".github/scripts/release-cert.sha256").read_text().strip()
    notes = path / "notes.md"
    notes.write_text(
        f"## 肥鱼助手 {name}\n\n"
        f"[下载 Android 安装包](https://github.com/{REPO}/releases/download/{tag}/{ASSET})"
        f" · Android 11 或更高版本 · arm64-v8a · 版本号 {code}\n\n"
        "内置「大肥鱼」音色，可自行配置 OpenAI 兼容接口。DSH Go 与 Shizuku 为可选组件。\n\n"
        "请下载 APK 安装。使用相同发布签名的旧版可以覆盖更新。"
        "自行编译的版本或个人版可能使用其他签名，请先备份配置。\n\n"
        f"APK SHA-256 `{sha256(apk)}`\n\n"
        f"签名证书 SHA-256 `{cert}`\n\n"
        f"[对应源码](https://github.com/{REPO}/tree/{sha}) · "
        f"[使用说明](https://github.com/{REPO}/blob/{sha}/README.md)\n",
        encoding="utf-8")
    expected = {item.name: "sha256:" + sha256(item) for item in (apk, checksum)}
    payload = {"name": f"肥鱼助手 {name}", "tag_name": tag, "target_commitish": sha,
               "draft": True, "body": notes.read_text(encoding="utf-8")}
    # Use the response id directly. The release list can lag behind a successful write.
    if draft is None:
        draft = write_release("releases", payload, "POST")
    else:
        if draft.get("author", {}).get("login") != "github-actions[bot]":
            raise ValueError("Refusing to change a manually maintained draft")
        draft = write_release(f"releases/{draft['id']}", payload, "PATCH")
    release_id = draft["id"]
    if not draft["draft"] or draft["target_commitish"] != sha or draft["tag_name"] != tag:
        raise RuntimeError("Unexpected release identity")
    existing = {a["name"]: a for a in draft["assets"]}
    if existing.keys() - expected.keys():
        raise ValueError("Draft contains unrelated files")
    for item in (apk, checksum):
        old = existing.get(item.name)
        if old:
            if old.get("digest") == expected[item.name] and old["state"] == "uploaded":
                continue
            if old["uploader"]["login"] != "github-actions[bot]" or not api(f"releases/{release_id}")["draft"]:
                raise ValueError("Cannot repair this upload")
            gh("api", "--method", "DELETE", f"repos/{REPO}/releases/assets/{old['id']}")
        result = upload(release_id, item)
        if result["name"] != item.name or result["size"] != item.stat().st_size:
            raise ValueError("Uploaded file metadata mismatch")
        print(f"Uploaded {item.name}: {expected[item.name]}", flush=True)
    for delay in (0, 2, 4, 8, 12, 20):
        time.sleep(delay)
        uploaded = api(f"releases/{release_id}")
        actual = {a["name"]: a.get("digest") for a in uploaded["assets"] if a["state"] == "uploaded"}
        if uploaded["draft"] and actual == expected and len(uploaded["assets"]) == 2:
            break
    else:
        raise ValueError("Uploaded assets failed integrity checks, leaving release unpublished")
    live = write_release(f"releases/{release_id}", {"draft": False, "make_latest": "true"}, "PATCH")
    if live["draft"] or live["id"] != release_id or live["tag_name"] != tag:
        raise RuntimeError("Release publication could not be confirmed")
    print(live["html_url"])


def main():
    name, code = read_version(Path(MANIFEST).read_bytes())
    main_push = (os.environ["GITHUB_REPOSITORY"] == REPO and os.environ["GITHUB_REF"] == "refs/heads/main"
                 and os.environ["GITHUB_EVENT_NAME"] in ("push", "workflow_dispatch")
                 and os.getenv("OMIT_VOICE", "").lower() != "true"
                 and (os.environ["GITHUB_EVENT_NAME"] == "push" or os.getenv("PUBLISH") == "true"))
    history = releases() if main_push else []
    enabled = main_push and decide(name, code, history, previous_code)
    if sys.argv[1] == "plan":
        with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as fp:
            print(f"release={str(enabled).lower()}\ncode={code}\nversion={name}", file=fp)
        print(f"Android {name} ({code}), publish={enabled}")
    elif sys.argv[1] == "publish" and enabled:
        publish(name, code, history)
    else:
        raise ValueError("Publication is not authorized for this run")


if __name__ == "__main__":
    main()
