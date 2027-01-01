#!/usr/bin/env python3
"""
发版校验值写入脚本（发布侧，不进用户侧工具链）。

用法：
  python scripts/stamp_release.py <apk> <closed.aar> [--notes docs/RELEASE_NOTES.md]

做四件事：
  1. APK SHA-256 与字节数
  2. 签名证书 SHA-256（调 keytool -printcert -jarfile，与 README 的核对方式一致）
  3. closed.aar SHA-256 与字节数
  4. 包内 classes.dex SHA-256

然后只替换 RELEASE_NOTES.md 里 <!-- HASHES:START --> 与 <!-- HASHES:END --> 之间的内容，
人写的正文一律不动。同时写出 <apk>.md5 侧文件（verify_release.py 默认就读它）。
"""
import argparse
import hashlib
import os
import re
import subprocess
import sys
import zipfile

ANCHOR_START = "<!-- HASHES:START -->"
ANCHOR_END = "<!-- HASHES:END -->"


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


def keytool_cert_sha256(apk):
    out = subprocess.run(
        ["keytool", "-printcert", "-jarfile", apk],
        check=True, capture_output=True, text=True, encoding='gbk', errors='replace',
    ).stdout
    # 优先取 "certificate SHA-256 digest"，兼容裸 SHA256: 行
    m = re.search(r"certificate SHA-256 digest:\s*([0-9a-fA-F:]+)", out)
    if not m:
        m = re.search(r"SHA256:\s*([0-9a-fA-F:]+)", out)
    if not m:
        raise SystemExit("keytool 输出里没找到 SHA-256 证书指纹")
    return m.group(1).strip()


def dex_sha256(apk):
    with zipfile.ZipFile(apk) as z:
        names = [n for n in z.namelist() if re.fullmatch(r"classes\d*\.dex", n)]
        if not names:
            raise SystemExit("APK 里没有 classes*.dex")
        names.sort(key=lambda n: (len(n), n))
        lines = []
        for name in names:
            h = hashlib.sha256(z.read(name)).hexdigest()
            lines.append((name, h))
        return lines


def build_block(apk, aar):
    apk_size = os.path.getsize(apk)
    aar_size = os.path.getsize(aar)
    apk_sha = sha256_file(apk)
    aar_sha = sha256_file(aar)
    cert = keytool_cert_sha256(apk)
    dexes = dex_sha256(apk)

    rows = [
        f"- APK `{os.path.basename(apk)}`（{apk_size:,} 字节）SHA-256：`{apk_sha}`",
        f"- 签名证书 SHA-256：`{cert}`",
        f"- 闭源模块 `app/libs/closed.aar`（{aar_size:,} 字节）SHA-256：`{aar_sha}`",
    ]
    for name, h in dexes:
        rows.append(f"- 包内 `{name}` SHA-256：`{h}`")
    return "\n".join(rows)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("apk")
    ap.add_argument("aar")
    ap.add_argument("--notes", default=None, help="RELEASE_NOTES.md 路径，默认从脚本位置推断")
    args = ap.parse_args()

    apk = os.path.abspath(args.apk)
    aar = os.path.abspath(args.aar)
    if not os.path.isfile(apk):
        raise SystemExit(f"APK 不存在：{apk}")
    if not os.path.isfile(aar):
        raise SystemExit(f"closed.aar 不存在：{aar}")

    notes = args.notes
    if notes is None:
        root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
        notes = os.path.join(root, "docs", "RELEASE_NOTES.md")

    block = build_block(apk, aar)

    with open(notes, encoding="utf-8") as f:
        text = f.read()
    if ANCHOR_START not in text or ANCHOR_END not in text:
        raise SystemExit(f"{notes} 里缺少 HASHES 锚点区块")
    new_text = re.sub(
        re.escape(ANCHOR_START) + r".*?" + re.escape(ANCHOR_END),
        ANCHOR_START + "\n" + block + "\n" + ANCHOR_END,
        text,
        flags=re.S,
    )
    with open(notes, "w", encoding="utf-8", newline="\n") as f:
        f.write(new_text)

    md5 = md5_file(apk)
    with open(apk + ".md5", "w", encoding="utf-8", newline="\n") as f:
        f.write(md5 + "\n")

    print(f"已写入：{notes}")
    print(block)
    print(f"MD5 侧文件：{apk}.md5 -> {md5}")


if __name__ == "__main__":
    sys.exit(main())
