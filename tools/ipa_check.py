import plistlib
import re
import struct
import sys
import zipfile

ARM64 = 0x0100000C
MAGIC_64 = 0xFEEDFACF
MAGIC_FAT = 0xCAFEBABE
BUILD_VERSION = 0x32
PLATFORM_IOS = 2
SECRET_NAMES = re.compile(r'(embedded\.mobileprovision|\.p12|\.p8|\.pfx|\.jks|\.keystore|\.mobileprovision|/\.env)$')


def arm64_slice(data):
    magic, count = struct.unpack_from('>2I', data)
    if magic != MAGIC_FAT:
        return data
    for index in range(count):
        cpu, _, offset, size, _ = struct.unpack_from('>5I', data, 8 + 20 * index)
        if cpu == ARM64:
            return data[offset:offset + size]
    raise ValueError('no arm64 part in the universal binary')


def platform(data):
    data = arm64_slice(data)
    magic, cpu, _, _, count, _, _, _ = struct.unpack_from('<8I', data)
    if magic != MAGIC_64:
        raise ValueError('not a 64-bit Mach-O file')
    if cpu != ARM64:
        raise ValueError(f'CPU type {cpu:#x} is not arm64')
    at = 32
    for _ in range(count):
        command, size = struct.unpack_from('<2I', data, at)
        if command == BUILD_VERSION:
            return struct.unpack_from('<I', data, at + 8)[0]
        at += size
    raise ValueError('no build version in the Mach-O file')


def check(path):
    errors = []
    with zipfile.ZipFile(path) as ipa:
        broken = ipa.testzip()
        if broken:
            return [f'damaged zip entry {broken}'], None
        names = set(ipa.namelist())
        apps = sorted({n.split('/')[1] for n in names if re.match(r'Payload/[^/]+\.app/', n)})
        if len(apps) != 1:
            return [f'expected one Payload/*.app, found {apps}'], None
        root = f'Payload/{apps[0]}/'
        if root + 'Info.plist' not in names:
            return ['Info.plist is missing'], None
        info = plistlib.loads(ipa.read(root + 'Info.plist'))
        for key in ('CFBundleIdentifier', 'CFBundleExecutable', 'CFBundleShortVersionString', 'CFBundleVersion', 'MinimumOSVersion'):
            if not info.get(key):
                errors.append(f'Info.plist has no {key}')
        if info.get('CFBundleSupportedPlatforms') != ['iPhoneOS']:
            errors.append(f"built for {info.get('CFBundleSupportedPlatforms')}, not for iPhoneOS")
        binaries = [root + info.get('CFBundleExecutable', '')]
        for plist in sorted(names):
            framework = re.fullmatch(re.escape(root) + r'Frameworks/[^/]+\.framework/Info\.plist', plist)
            if framework:
                folder = plist[:-len('Info.plist')]
                binaries.append(folder + plistlib.loads(ipa.read(plist)).get('CFBundleExecutable', ''))
        for name in binaries:
            if name not in names or name.endswith('/'):
                errors.append(f'binary {name} is missing')
                continue
            try:
                found = platform(ipa.read(name))
                if found != PLATFORM_IOS:
                    errors.append(f'{name}: platform {found} is not iOS')
            except (ValueError, struct.error) as problem:
                errors.append(f'{name}: {problem}')
        errors += [f'signing file or secret in the IPA: {n}' for n in sorted(names) if SECRET_NAMES.search(n)]
        summary = f"{apps[0]} {info.get('CFBundleIdentifier')} {info.get('CFBundleShortVersionString')} " \
                  f"iOS {info.get('MinimumOSVersion')}+ arm64, {len(binaries)} binaries checked"
    return errors, summary


if __name__ == '__main__':
    if len(sys.argv) != 2:
        sys.exit('usage: python3 tools/ipa_check.py <file.ipa>')
    try:
        problems, line = check(sys.argv[1])
    except (OSError, zipfile.BadZipFile) as problem:
        problems, line = [str(problem)], None
    for problem in problems:
        print(f'ipa_check: {problem}', file=sys.stderr)
    if problems:
        sys.exit(1)
    print(line)
