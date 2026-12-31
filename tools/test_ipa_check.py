import os
import plistlib
import struct
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ipa_check


def macho(cpu=ipa_check.ARM64, platform=ipa_check.PLATFORM_IOS):
    return struct.pack('<8I', ipa_check.MAGIC_64, cpu, 0, 2, 1, 24, 0, 0) + struct.pack('<6I', ipa_check.BUILD_VERSION, 24, platform, 0, 0, 0)


def info(name):
    return plistlib.dumps({'CFBundleIdentifier': 'a.b', 'CFBundleExecutable': name, 'CFBundleShortVersionString': '1.0', 'CFBundleVersion': '1',
                           'MinimumOSVersion': '17.0', 'CFBundleSupportedPlatforms': ['iPhoneOS']})


def good():
    return {'Payload/A.app/Info.plist': info('A'), 'Payload/A.app/A': macho(),
            'Payload/A.app/Frameworks/B.framework/Info.plist': info('B'), 'Payload/A.app/Frameworks/B.framework/B': macho()}


class IpaCheck(unittest.TestCase):
    def errors(self, files):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, 'a.ipa')
            with zipfile.ZipFile(path, 'w') as ipa:
                for name, data in files.items():
                    ipa.writestr(name, data)
            return ipa_check.check(path)[0]

    def test_good(self):
        self.assertEqual(self.errors(good()), [])

    def test_no_payload(self):
        self.assertTrue(self.errors({'A.app/A': macho()}))

    def test_no_info_plist(self):
        files = good()
        del files['Payload/A.app/Info.plist']
        self.assertEqual(self.errors(files), ['Info.plist is missing'])

    def test_missing_binary(self):
        files = good()
        del files['Payload/A.app/A']
        self.assertEqual(len(self.errors(files)), 1)

    def test_wrong_cpu(self):
        self.assertEqual(len(self.errors(good() | {'Payload/A.app/A': macho(cpu=0x01000007)})), 1)

    def test_universal_binary(self):
        thin = macho()
        universal = struct.pack('>7I', ipa_check.MAGIC_FAT, 1, ipa_check.ARM64, 0, 28, len(thin), 0) + thin
        self.assertEqual(self.errors(good() | {'Payload/A.app/A': universal}), [])

    def test_simulator_framework(self):
        self.assertEqual(len(self.errors(good() | {'Payload/A.app/Frameworks/B.framework/B': macho(platform=7)})), 1)

    def test_provisioning_profile(self):
        self.assertEqual(len(self.errors(good() | {'Payload/A.app/embedded.mobileprovision': b'x'})), 1)


if __name__ == '__main__':
    unittest.main()
