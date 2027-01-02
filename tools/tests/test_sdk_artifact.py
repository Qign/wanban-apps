"""Release pins protect implementation bytes, not just public signatures."""
import json
import os
from pathlib import Path
import shutil
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import sdk_artifact as artifact

ROOT = Path(__file__).resolve().parents[2]


class SdkArtifactTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix='sdk-artifact-test-')
        self.addCleanup(self.temp.cleanup)
        self.repo = Path(self.temp.name)
        shutil.copytree(ROOT / 'sdk/src', self.repo / 'sdk/src')
        for name in ('sdk/sdk.lock.json', 'sdk/api/public-v1.json', 'sdk/releases/1.0.0/sdk.lock.json',
                     'tools/sdk/SdkArrayValues.java'):
            target = self.repo / name
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(ROOT / name, target)
        self.lock = artifact.release_lock(self.repo)
        self.jar = artifact.android_jar(ROOT)

    def test_rebuild_is_reproducible_and_matches_pin(self):
        a = artifact.jar_bytes(self.repo, self.lock, jar=self.jar)
        b = artifact.jar_bytes(self.repo, self.lock, jar=self.jar)
        self.assertEqual(a, b)
        self.assertEqual(artifact.digest(a), self.lock['artifact_sha256'])

    def test_private_body_edit_is_rejected_even_with_unchanged_api(self):
        source = self.repo / 'sdk/src/main/java/tv/wanban/sdk/InputSpec.java'
        source.write_text(source.read_text(encoding='utf-8').replace('return gameId;', 'return gameId + 1;'), encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'sources differ'):
            artifact.validate_lock(self.repo)

    def test_consumer_must_pin_the_same_release(self):
        consumer = self.repo / 'host-lock.json'
        consumer.write_text(json.dumps(dict(self.lock, version='9.9.9')), encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'Host SDK pin differs'):
            artifact.validate_lock(self.repo, consumer)

    def test_active_release_metadata_cannot_change_alone(self):
        path = self.repo / 'sdk/sdk.lock.json'
        path.write_text(json.dumps(dict(self.lock, artifact_sha256='0' * 64)), encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'release metadata changed'):
            artifact.validate_lock(self.repo)

    def test_api_baseline_tampering_is_rejected(self):
        path = self.repo / 'sdk/api/public-v1.json'
        path.write_bytes(path.read_bytes() + b' ')
        with self.assertRaisesRegex(ValueError, 'API baseline differs'):
            artifact.validate_lock(self.repo)

    def test_existing_artifact_is_never_overwritten(self):
        output = self.repo / 'modified.jar'
        output.write_bytes(b'modified artifact')
        with self.assertRaisesRegex(ValueError, 'Existing SDK artifact differs'):
            artifact.build(self.repo, jar=self.jar, output=output)
        self.assertEqual(output.read_bytes(), b'modified artifact')

    def test_git_line_endings_do_not_change_the_release(self):
        for source in (self.repo / 'sdk/src').rglob('*.java'):
            source.write_bytes(source.read_text(encoding='utf-8').replace('\r\n', '\n').replace('\n', '\r\n').encode())
        self.assertEqual(artifact.source_digest(self.repo), self.lock['source_sha256'])
        self.assertEqual(artifact.digest(artifact.jar_bytes(self.repo, self.lock, jar=self.jar)),
                         self.lock['artifact_sha256'])


if __name__ == '__main__':
    unittest.main()
