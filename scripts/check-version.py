"""Validate Android versions and reject reused release tags/codes."""
import json
import os
from pathlib import Path
import re
import subprocess
import sys

values = dict(line.split('=', 1) for line in Path('version.properties').read_text().splitlines() if line and not line.startswith('#'))
name = values['versionName']
code = int(values['versionCode'])
if not re.fullmatch(r'[0-9]+\.[0-9]+(?:\.[0-9]+)?', name) or not 0 < code <= 2100000000:
    sys.exit('Version invalida: usar X.Y o X.Y.Z y un codigo Android positivo.')
tag = f'v{name}'
if '--release' in sys.argv:
    def git(*args):
        return subprocess.check_output(['git', *args], text=True).strip()

    tags = git('tag', '--list', 'v*').splitlines()
    releases = json.loads(subprocess.check_output([
        'gh', 'api', '--paginate', '--slurp',
        f'repos/{os.environ["GITHUB_REPOSITORY"]}/releases?per_page=100'
    ], text=True))
    if tag in tags or any(r['tag_name'] == tag for page in releases for r in page):
        sys.exit(f'La version {tag} ya existe, incluso como borrador.')
    for old_tag in tags:
        files = git('ls-tree', '--name-only', old_tag).splitlines()
        if 'version.properties' in files:
            text = git('show', f'{old_tag}:version.properties')
            match = re.search(r'^versionCode=(\d+)$', text, re.M)
        else:
            text = git('show', f'{old_tag}:app/build.gradle')
            match = re.search(r'\bversionCode\s+(\d+)', text)
        if not match or code <= int(match[1]):
            sys.exit(f'versionCode debe superar el de {old_tag}; revisar su configuracion.')
    for page in releases:
        for release in page:
            if release['tag_name'] not in tags:
                match = re.search(r'versionCode=(\d+)', release.get('body') or '')
                if not match or code <= int(match[1]):
                    sys.exit('Revisar versionCode del borrador existente antes de continuar.')
if os.environ.get('GITHUB_OUTPUT'):
    with open(os.environ['GITHUB_OUTPUT'], 'a') as output:
        output.write(f'version={name}\ncode={code}\ntag={tag}\n')
print(f'Recordat {name} (versionCode={code})')
