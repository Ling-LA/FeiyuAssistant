"""Restore pinned upstream models and Sherpa Android libraries. Python 3.11+, stdlib."""
import argparse
import hashlib
import shutil
import tarfile
import time
import urllib.request
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path, PurePosixPath

BASE = Path(__file__).resolve().parent
APP = BASE / "v2"
ASSETS = APP / "assets"
SHERPA = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"
OCR = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/"
# File identity is verified before parsing, including when using an offline cache.
FILES = {
    "runtime": ("v1.12.31/sherpa-onnx-1.12.31.aar", "dceb3df5037f2bc581d0f8cad8dd31a65eea73f5940f52795e86cdbeb753f4bc"),
    "kw": ("kws-models/sherpa-onnx-kws-zipformer-wenetspeech-3.3M-2024-01-01.tar.bz2", "b2f7c89690dc8ce4c6ed6afeab7cd800c36ad1421fb6b6302b4a4b194cf7f35f"),
    "asr": ("asr-models/sherpa-onnx-paraformer-zh-small-2024-03-09.tar.bz2", "da92b3db5218c5be53aad53e57d1b6e63e7fc98a0e054fbdd6dbe18e9c6b1450"),
    "sense": ("asr-models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2025-09-09.tar.bz2", "7305f7905bfcf77fa0b39388a313f3da35c68d971661a65475b56fb2162c8e63"),
    "voice": ("tts-models/sherpa-onnx-zipvoice-distill-int8-zh-en-emilia.tar.bz2", "77219c8b40f4ee8d73a7f902305ff6c1128ef9b54461c41b4ca6ed890b6c2803"),
    "tessdata/chi_sim.traineddata": (OCR + "chi_sim.traineddata","a5fcb6f0db1e1d6d8522f39db4e848f05984669172e584e8d76b6b3141e1f730"),
    "tessdata/eng.traineddata": (OCR + "eng.traineddata","7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2"),
    "scene.tflite": ("https://storage.googleapis.com/mediapipe-models/image_classifier/efficientnet_lite0/int8/1/efficientnet_lite0.tflite","bc2ffe19c1118de0c0c2a9088992da5589722656e0fba81421385300a4a34b16"),
}
RUNTIME = ["libonnxruntime.so", "libsherpa-onnx-c-api.so", "libsherpa-onnx-cxx-api.so", "libsherpa-onnx-jni.so"]
VOICE = {"encoder.int8.onnx", "decoder.int8.onnx", "tokens.txt", "lexicon.txt", "vocos_24khz.onnx"}


def digest(path):
    with path.open("rb") as fp:
        return hashlib.file_digest(fp, "sha256").hexdigest()


def fetch(url, checksum, cache, offline):
    path = cache / url.rsplit("/", 1)[-1]
    if path.is_file() and digest(path) == checksum:
        return path
    if offline:
        raise ValueError(f"Missing or invalid cache file: {path}")
    temp = path.with_name(path.name + ".part")
    for attempt in range(3):
        try:
            print(f"Downloading {path.name}", flush=True)
            with urllib.request.urlopen(url, timeout=120) as response, temp.open("wb") as out:
                shutil.copyfileobj(response, out, 1024 * 1024)
            if digest(temp) != checksum:
                raise ValueError(f"SHA-256 mismatch: {path.name}")
            temp.replace(path)
            return path
        except (OSError, ValueError):
            if attempt == 2:
                raise
            time.sleep(2 ** attempt)


def save(src, target):
    target.parent.mkdir(parents=True, exist_ok=True)
    temp = target.with_name(target.name + ".part")
    with src, temp.open("wb") as out:
        shutil.copyfileobj(src, out, 1024 * 1024)
    temp.replace(target)


def convert_voice(archive, args):
    dest = ASSETS / "fish" / "voice.zip"
    dest.parent.mkdir(parents=True, exist_ok=True)
    temp = dest.with_suffix(".part")
    vocos = fetch(SHERPA + "vocoder-models/vocos_24khz.onnx",
                  "bcb3b970e384161c4d634f0bb9e999ff1c471b34c9bc0b1049a5014065ed3cc0",
                  args.cache, args.offline)
    names = {vocos.name}
    with zipfile.ZipFile(temp, "w", zipfile.ZIP_DEFLATED, compresslevel=1) as out:
        with vocos.open("rb") as src, out.open(vocos.name, "w") as target:
            shutil.copyfileobj(src, target, 1024 * 1024)
        for item in archive:
            if not item.isfile():
                continue
            name = item.name.partition("/")[2]
            if name not in VOICE and not name.startswith("espeak-ng-data/"):
                continue
            if ".." in PurePosixPath(name).parts or "\\" in name or ":" in name or name in names:
                raise ValueError("Unexpected voice archive member")
            names.add(name)
            with archive.extractfile(item) as src, out.open(name, "w") as target:
                shutil.copyfileobj(src, target, 1024 * 1024)
    if not VOICE <= names or "espeak-ng-data/phondata" not in names:
        raise ValueError("Incomplete voice model")
    temp.replace(dest)


def restore(key, args):
    source, checksum = FILES[key]
    url = source if source.startswith("https://") else SHERPA + source
    path = fetch(url, checksum, args.cache, args.offline)
    if key == "runtime":
        with zipfile.ZipFile(path) as aar:
            save(aar.open("classes.jar"), APP / "voice-lib/sherpa.jar")
            for name in RUNTIME:
                save(aar.open("jni/arm64-v8a/" + name), APP / "native/lib/arm64-v8a" / name)
    elif path.name.endswith(".tar.bz2"):
        with tarfile.open(path, "r|bz2") as archive:
            if key == "voice":
                convert_voice(archive, args)
            else:
                wanted = {"tokens.txt": "tokens.txt"}
                if key == "kw":
                    for part in ("encoder", "decoder", "joiner"):
                        wanted[part + "-epoch-99-avg-1-chunk-16-left-64.int8.onnx"] = part + ".onnx"
                else:
                    wanted["model.int8.onnx"] = "model.int8.onnx"
                for item in archive:
                    name = item.name.partition("/")[2]
                    if item.isfile() and name in wanted:
                        save(archive.extractfile(item), ASSETS / key / wanted.pop(name))
                if wanted:
                    raise ValueError(f"Missing assets: {sorted(wanted)}")
    else:
        save(path.open("rb"), ASSETS / key)
    print(f"Verified and prepared {key}", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--cache", type=Path, default=BASE / ".cache")
    parser.add_argument("--offline", action="store_true")
    options = parser.parse_args()
    options.cache.mkdir(parents=True, exist_ok=True)
    with ThreadPoolExecutor(max_workers=3) as pool:
        list(pool.map(lambda k: restore(k, options), FILES))
