"""Publish a stable, versioned Android release only after verifying both assets."""
import base64
import hashlib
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
    if len(matches) != 1 or not matches[0]["draft"] or matches[0]["target_commitish"] != sha:
        raise ValueError("Release already exists or draft belongs to another commit")
    return matches[0]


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
    if draft is None:
        gh("release", "create", tag, "--target", sha, "--draft",
           "--title", f"肥鱼助手 {name}", "--notes-file", str(notes))
        draft = draft_for(tag, sha, releases())
    if not draft:
        raise RuntimeError("Draft not found")
    expected = {item.name: "sha256:" + sha256(item) for item in (apk, checksum)}
    if any(a["name"] not in expected for a in draft["assets"]):
        raise ValueError("Draft contains unrelated files")
    # Only an unpublished draft of this exact commit may be repaired after a failed upload.
    gh("release", "edit", tag, "--notes-file", str(notes))
    gh("release", "upload", tag, str(apk), str(checksum), "--clobber")
    uploaded = api(f"releases/{draft['id']}")
    actual = {a["name"]: a.get("digest") for a in uploaded["assets"] if a["state"] == "uploaded"}
    if not uploaded["draft"] or actual != expected:
        raise ValueError("Remote assets failed integrity checks, leaving release unpublished")
    gh("release", "edit", tag, "--draft=false", "--latest")
    live = api(f"releases/tags/{tag}")
    if live["draft"] or live["id"] != draft["id"]:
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
