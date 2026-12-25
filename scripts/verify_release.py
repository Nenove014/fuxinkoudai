#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
官方发布包 MD5 校验（分发给用户的 APK 若被人改过并重新分享，MD5 会不同）。

用法：
  python scripts/verify_release.py 下载的app-release.apk                 # 自动读取同目录 app-release.apk.md5
  python scripts/verify_release.py 下载的app-release.apk app-release.apk.md5
  python scripts/verify_release.py 下载的app-release.apk 3f2c....(官方公布的MD5)

退出码 0 = 与官方一致，1 = 不一致（包被改过或不是官方包）。
也可以不依赖 Python，Windows 直接运行：certutil -hashfile app-release.apk MD5
"""
import hashlib
import os
import re
import sys


def md5_file(path):
    h = hashlib.md5()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    apk = sys.argv[1]
    if not os.path.isfile(apk):
        print(f"[FAIL] 找不到文件：{apk}")
        return 1
    expected = None
    source = ""
    if len(sys.argv) >= 3:
        exp = sys.argv[2]
        if os.path.isfile(exp):
            with open(exp, "r", encoding="utf-8") as f:
                text = f.read().strip()
            m = re.search(r"[0-9a-fA-F]{32}", text)
            expected = m.group(0).lower() if m else None
            source = exp
        else:
            m = re.fullmatch(r"[0-9a-fA-F]{32}", exp.strip())
            expected = m.group(0).lower() if m else None
            source = "命令行参数"
    else:
        side = apk + ".md5"
        if os.path.isfile(side):
            with open(side, "r", encoding="utf-8") as f:
                text = f.read().strip()
            m = re.search(r"[0-9a-fA-F]{32}", text)
            expected = m.group(0).lower() if m else None
            source = side
    actual = md5_file(apk)
    print(f"文件: {os.path.abspath(apk)}")
    print(f"大小: {os.path.getsize(apk)}")
    print(f"MD5: {actual}")
    print(f"SHA-256: {sha256_file(apk)}")
    if not expected:
        print("未找到官方 MD5（请同时下载官方 .md5 文件，或把官方公布的 MD5 作为第二个参数传入）。")
        return 2
    print(f"官方 MD5: {expected}（来源：{source}）")
    if actual.lower() == expected:
        print("PASS：与官方发布包一致，未被修改。")
        return 0
    print("FAIL：与官方 MD5 不一致！这个包被改过或不是官方发布的，不要安装/使用。")
    return 1


if __name__ == "__main__":
    sys.exit(main())
