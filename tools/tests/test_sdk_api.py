"""Compiler-backed negative tests: a changed SDK must not pass the drift guard."""
import os
import hashlib
import json
from pathlib import Path
import shutil
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import sdk_api as api


class SdkApiTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.javac, _ = api.java_tools()

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix='sdk-api-test-')
        self.root = Path(self.temp.name)
        self.counter = 0

    def tearDown(self):
        self.temp.cleanup()

    def compile(self, body, extra=None):
        self.counter += 1
        stage = self.root / str(self.counter)
        stage.mkdir()
        source = stage / 'Sample.java'
        source.write_text('package tv.wanban.sdk; public final class Sample {' + body + '}', encoding='utf-8')
        sources = [source]
        if extra:
            helper = stage / 'PrivateHost.java'
            helper.write_text(extra, encoding='utf-8')
            sources.append(helper)
        api.run([self.javac, '-encoding', 'UTF-8', '-d', stage, *sources])
        return api.surface(stage)

    def test_return_descriptor_and_nested_members(self):
        a, _ = self.compile('public int gameId(){return 0;} public static class Builder {public int size;}')
        b, _ = self.compile('public String gameId(){return null;} public static class Builder {public long size;}')
        delta = api.differences(a, b)
        self.assertIn('tv/wanban/sdk/Sample#method gameId()I', delta)
        self.assertIn('tv/wanban/sdk/Sample#method gameId()Ljava/lang/String;', delta)
        self.assertIn('tv/wanban/sdk/Sample$Builder#field sizeJ', delta)

    def test_constant_values_and_generic_signatures(self):
        a, _ = self.compile('public static final int N=7; public java.util.List<String> names(){return null;}')
        b, _ = self.compile('public static final int N=8; public java.util.List<Integer> names(){return null;}')
        delta = api.differences(a, b)
        self.assertEqual(len(delta), 2)
        self.assertEqual(a['tv/wanban/sdk/Sample']['field NI']['constant'], 7)

    def test_visibility_static_and_throws(self):
        a, _ = self.compile('public static void work() throws java.io.IOException {}')
        b, _ = self.compile('protected void work() {}')
        self.assertTrue(api.differences(a, b))

    def test_body_and_private_members_do_not_expand_public_api(self):
        a, _ = self.compile('public int count(){return 1;}')
        b, _ = self.compile('private int n; public int count(){return 2;}')
        self.assertEqual(api.differences(a, b), {})

    def test_missing_class_and_new_member_are_detected(self):
        a, _ = self.compile('public void first(){}')
        b, _ = self.compile('public void first(){} public void second(){}')
        self.assertTrue(api.differences(a, b))
        self.assertTrue(api.differences(a, {}))

    def test_nested_static_flag_is_part_of_contract(self):
        a, _ = self.compile('public static class Builder {}')
        b, _ = self.compile('public class Builder {}')
        self.assertTrue(api.differences(a, b))

    def test_private_implementation_cannot_depend_on_host(self):
        public, dependencies = self.compile('private tv.wanban.core.PrivateHost helper;',
                    'package tv.wanban.core; public class PrivateHost {}')
        with self.assertRaisesRegex(ValueError, 'host/private'):
            api.check_boundary(dependencies, public)

    def test_array_dependency_cannot_bypass_boundary(self):
        with self.assertRaisesRegex(ValueError, 'host/private'):
            api.check_boundary({'[[Ltv/wanban/core/PrivateHost;'}, {})

    def test_known_difference_must_match_on_both_sides(self):
        a, _ = self.compile('public int gameId(){return 0;}')
        b, _ = self.compile('public String gameId(){return null;}')
        known = api.differences(a, b)
        self.assertNotEqual(known, api.differences(a, a))
        c, _ = self.compile('public long gameId(){return 0;}')
        self.assertNotEqual(known, api.differences(a, c))


class ChannelAuditTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix='sdk-channel-test-')
        self.addCleanup(self.temp.cleanup)
        self.repo = Path(self.temp.name)
        package = self.repo / 'apps/test.game/0.1.0.wba'
        package.parent.mkdir(parents=True)
        package.write_bytes(b'retained package')
        self.item = {'id': 'test.game', 'version': '0.1.0', 'kind': 'DEX',
                     'file': 'test.game/0.1.0.wba', 'size': package.stat().st_size,
                     'sha256': hashlib.sha256(package.read_bytes()).hexdigest()}
        self.index = self.repo / api.APP_INDEX
        self.index.parent.mkdir(parents=True)
        self.write_index()

    def write_index(self):
        self.index.write_text(json.dumps({'base': 'apps/', 'items': [self.item]}), encoding='utf-8')

    def test_maintained_index_resolves_base_and_file(self):
        (self.repo / 'index.json').write_text('invalid legacy outlet', encoding='utf-8')
        current = api.channel_packages(self.repo)
        self.assertEqual(current, {(self.repo / 'apps/test.game/0.1.0.wba').resolve():
                                   {'id': 'test.game', 'version': '0.1.0'}})

    def test_missing_or_changed_channel_package_fails(self):
        self.item['size'] += 1
        self.write_index()
        with self.assertRaisesRegex(ValueError, 'size/hash mismatch'):
            api.channel_packages(self.repo)
        self.item['file'] = 'test.game/missing.wba'
        self.write_index()
        with self.assertRaisesRegex(ValueError, 'Missing channel'):
            api.channel_packages(self.repo)

    def test_channel_path_cannot_escape_repo(self):
        for name in ('../../outside.wba', 'C:/outside.wba', 'test.game/../0.1.0.wba',
                     'test.game' + chr(92) + '0.1.0.wba'):
            with self.subTest(name=name):
                self.item['file'] = name
                self.write_index()
                with self.assertRaisesRegex(ValueError, 'Unsafe channel'):
                    api.channel_packages(self.repo)


if __name__ == '__main__':
    unittest.main()
