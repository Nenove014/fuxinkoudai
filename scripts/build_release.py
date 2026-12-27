#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
一键构建正式发布包（私有脚本，不进入公开快照）：
  gradle :app:assembleRelease -PreleaseSigningProperties=...
  → scripts/harden_release.py（zipalign + apksigner 重签 + 写出 .md5/.sha256）

0.0.2 起不再注入 DEX 完整性清单，客户端只校验签名证书。

用法（在 fjpit-GT 目录下）：
  python scripts/build_release.py \
      --props F:/Ai/Qoder/Dump/backups/keystores/fuxintong-release.properties \
      --gradle F:/Ai/Qoder/Dump/gradle-8.14.3/gradle-8.14.3/bin/gradle.bat \
      --build-tools F:/Ai/Qoder/Dump/android-sdk/build-tools/36.0.0
"""
import argparse
import os
import subprocess
import sys


def run(cmd, cwd, shell_win=False):
    print("$", subprocess.list2cmdline(cmd) if os.name == "nt" else " ".join(cmd))
    if os.name == "nt" and shell_win:
        p = subprocess.run(subprocess.list2cmdline(cmd), cwd=cwd, shell=True)
    else:
        p = subprocess.run(cmd, cwd=cwd)
    return p.returncode


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--props", required=True, help="release 签名 properties")
    ap.add_argument("--gradle", default="gradle", help="gradle 可执行文件（Windows 传 gradle.bat 完整路径）")
    ap.add_argument("--build-tools", default=None)
    ap.add_argument("--python", default=sys.executable)
    args = ap.parse_args()

    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    props = os.path.abspath(args.props)
    if not os.path.isfile(props):
        raise SystemExit(f"签名配置不存在：{props}")

    rc = run(
        [args.gradle, ":app:assembleRelease", f"-PreleaseSigningProperties={props.replace(os.sep, '/')}"],
        cwd=root,
        shell_win=os.name == "nt" and args.gradle.lower().endswith((".bat", ".cmd")),
    )
    if rc != 0:
        return rc

    apk = os.path.join(root, "app", "build", "outputs", "apk", "release", "fuxinkoudai-v0.0.2.apk")
    harden = os.path.join(root, "scripts", "harden_release.py")
    cmd = [args.python, harden, "--apk", apk, "--props", props]
    if args.build_tools:
        cmd += ["--build-tools", args.build_tools]
    return run(cmd, cwd=root)


if __name__ == "__main__":
    sys.exit(main())
