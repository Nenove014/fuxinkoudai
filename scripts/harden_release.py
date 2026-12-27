#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
发布前加固脚本：
  1) zipalign + apksigner 重新签名（自动去掉旧 v1 签名与 v2/v3 签名块）
  2) 输出 <apk>.md5 与 <apk>.sha256 侧文件供发布校验

不再往包里注入 DEX 完整性清单：0.0.2 起客户端只校验签名证书，
不再做「自己检查自己」的 DEX 哈希比对（改包顺手改清单，本来也没有防护意义）。

用法（在 app 工程根目录 fjpit-GT 下执行）：
  python scripts/harden_release.py \
      --apk app/build/outputs/apk/release/fuxinkoudai-v0.0.2.apk \
      --props F:/Ai/Qoder/Dump/backups/keystores/fuxintong-release.properties \
      --build-tools F:/Ai/Qoder/Dump/android-sdk/build-tools/36.0.0
"""
import argparse
import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile

SIGNATURE_ENTRIES = re.compile(r"^META-INF/(?:.*\.(?:RSA|DSA|EC|SF|MF))$", re.IGNORECASE)


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def md5_file(path):
    h = hashlib.md5()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def read_props(path):
    props = {}
    with open(path, "r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            k, v = line.split("=", 1)
            props[k.strip()] = v.strip()
    return props


def run(cmd, cwd=None):
    print("$", " ".join(cmd))
    p = subprocess.run(cmd, cwd=cwd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, shell=False)
    if p.stdout:
        print(p.stdout.strip())
    if p.returncode != 0:
        raise RuntimeError(f"command failed ({p.returncode}): {' '.join(cmd)}")
    return p.stdout


def find_build_tools(explicit):
    if explicit:
        return explicit
    for env in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        root = os.environ.get(env)
        if root and os.path.isdir(os.path.join(root, "build-tools")):
            versions = sorted(os.listdir(os.path.join(root, "build-tools")))
            if versions:
                return os.path.join(root, "build-tools", versions[-1])
    raise SystemExit("未指定 --build-tools，且环境变量里找不到 ANDROID_HOME/build-tools")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk", default="app/build/outputs/apk/release/fuxinkoudai-v0.0.2.apk")
    ap.add_argument("--props", required=True, help="release 签名 properties（storeFile/storePassword/keyAlias/keyPassword）")
    ap.add_argument("--build-tools", default=None)
    args = ap.parse_args()

    apk = os.path.abspath(args.apk)
    if not os.path.isfile(apk):
        raise SystemExit(f"APK 不存在：{apk}")
    props = read_props(args.props)
    for k in ("storeFile", "storePassword", "keyAlias", "keyPassword"):
        if k not in props:
            raise SystemExit(f"签名配置缺少 {k}")
    bt = find_build_tools(args.build_tools)
    zipalign = os.path.join(bt, "zipalign.exe") if os.name == "nt" else os.path.join(bt, "zipalign")
    apksigner = os.path.join(bt, "apksigner.bat" if os.name == "nt" else "apksigner")
    for tool in (zipalign, apksigner):
        if not os.path.isfile(tool):
            raise SystemExit(f"找不到构建工具：{tool}")

    tmp_dir = tempfile.mkdtemp(prefix="harden_release_")
    unsigned_apk = os.path.join(tmp_dir, "unsigned.apk")
    aligned_apk = os.path.join(tmp_dir, "aligned.apk")

    # 1) 重写 zip：仅移除旧签名文件（v1 + v2/v3 块在重写时自然丢弃），其余条目原样保留
    with zipfile.ZipFile(apk, "r") as zin, zipfile.ZipFile(unsigned_apk, "w") as zout:
        for info in zin.infolist():
            if SIGNATURE_ENTRIES.match(info.filename):
                continue
            new_info = zipfile.ZipInfo(info.filename, date_time=info.date_time)
            new_info.compress_type = info.compress_type
            new_info.external_attr = info.external_attr
            new_info.internal_attr = info.internal_attr
            new_info.create_system = info.create_system
            with zin.open(info, "r") as src:
                with zout.open(new_info, "w") as dst:
                    shutil.copyfileobj(src, dst, 1024 * 1024)

    try:
        run([zipalign, "-f", "-p", "4", unsigned_apk, aligned_apk])
        run([
            apksigner, "sign",
            "--ks", props["storeFile"],
            "--ks-key-alias", props["keyAlias"],
            "--ks-pass", "pass:" + props["storePassword"],
            "--key-pass", "pass:" + props["keyPassword"],
            "--out", apk,
            aligned_apk,
        ])
        out = run([apksigner, "verify", "--verbose", "--print-certs", apk])
        for line in out.splitlines():
            if "certificate SHA-256" in line:
                print("签名证书:", line.strip())
    finally:
        shutil.rmtree(tmp_dir, ignore_errors=True)

    md5 = md5_file(apk)
    sha = sha256_file(apk)
    sidecar = apk + ".md5"
    with open(sidecar, "w", encoding="utf-8", newline="\n") as f:
        f.write(f"{md5}  {os.path.basename(apk)}\n")
    with open(apk + ".sha256", "w", encoding="utf-8", newline="\n") as f:
        f.write(f"{sha}  {os.path.basename(apk)}\n")
    print("---")
    print("APK:", apk)
    print("size:", os.path.getsize(apk))
    print("MD5:", md5)
    print("SHA-256:", sha)
    print("已写出:", sidecar, "和", apk + ".sha256")


if __name__ == "__main__":
    sys.exit(main())
