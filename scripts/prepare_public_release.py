"""Prepare a clean public source snapshot; never copy private development history.

Run from the project directory: python scripts/prepare_public_release.py <new-output-dir>
The output directory must not already exist. This script does not publish anything.
"""
from pathlib import Path
import shutil
import sys

PROJECT = Path(__file__).resolve().parents[1]
FILES = (
    '.gitignore', 'README.md', 'BUILD.md', 'LICENSE', 'THIRD_PARTY_NOTICES.md',
    'PRIVACY.md', 'SECURITY.md',
    'build.gradle.kts', 'settings.gradle.kts', 'gradle.properties', 'gradlew', 'gradlew.bat',
    'keystore.properties.example', 'app/build.gradle.kts',
    'app/proguard-rules.pro', 'app/obfuscation-dictionary.txt', 'app/libs/closed.aar',
    'docs/RELEASE_NOTES.md', 'docs/app_icon.png', 'docs/banner.svg',
    'docs/icon-src/app_icon_1254.png',
    'scripts/build_release.py', 'scripts/harden_release.py', 'scripts/prepare_public_release.py',
    'scripts/stamp_release.py', 'scripts/verify_release.py',
)
# 本机私有构建参数不进公开快照（如指向开发者磁盘的 aapt2 覆盖）
GRADLE_PROPERTIES_DROP_PREFIXES = ('android.aapt2FromMavenOverride',)
DIRECTORIES = ('gradle', 'app/src/main', 'app/src/test', 'docs/screens')

def prepare(target):
    if target.exists():
        raise SystemExit('Output already exists; choose a new directory.')
    target.mkdir(parents=True)
    try:
        for name in FILES:
            src = PROJECT / name
            dst = target / name
            dst.parent.mkdir(parents=True, exist_ok=True)
            if name == 'gradle.properties':
                lines = [ln for ln in src.read_text(encoding='utf-8').splitlines()
                         if not ln.strip().startswith(GRADLE_PROPERTIES_DROP_PREFIXES)]
                dst.write_text('\n'.join(lines) + '\n', encoding='utf-8')
            else:
                shutil.copy2(src, dst)
        for name in DIRECTORIES:
            shutil.copytree(PROJECT / name, target / name,
                ignore=shutil.ignore_patterns('__pycache__', '*.pyc', '*.log', 'build'))
        forbidden = {'keystore.properties', 'local.properties', 'memory.md', '.git', '.env'}
        suffixes = {'.jks', '.keystore', '.apk', '.pyc', '.log', '.pem', '.p12', '.key', '.env'}
        for p in target.rglob('*'):
            if p.is_file() and (p.name in forbidden or p.suffix in suffixes):
                raise SystemExit('Forbidden file: ' + str(p.relative_to(target)))
    except BaseException:
        # 失败不留半成品目录：清掉 target 再抛出
        shutil.rmtree(target, ignore_errors=True)
        raise
    print('Prepared', sum(p.is_file() for p in target.rglob('*')), 'files at', target)

if __name__ == '__main__':
    prepare(Path(sys.argv[1]).resolve())
